package com.phoesai.waifuagent.data.diag

import android.content.Context
import java.io.File
import java.time.Instant
import java.util.ArrayDeque
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pure-Kotlin, thread-safe bounded FIFO ring buffer for diagnostic log lines.
 * Automatically redacts secrets before storing lines so tests can run on JVM without Android.
 */
class RingLogBuffer(
    val maxLines: Int = DEFAULT_MAX_LINES,
) {
    init {
        require(maxLines > 0) { "maxLines must be positive" }
    }

    private val lock = Any()
    private val deque = ArrayDeque<String>(maxLines)

    fun append(rawLine: String) {
        val sanitized = RingLog.sanitizeLine(rawLine)
        if (sanitized.isEmpty()) return
        synchronized(lock) {
            while (deque.size >= maxLines) {
                deque.removeFirst()
            }
            deque.addLast(sanitized)
        }
    }

    fun snapshot(): List<String> = synchronized(lock) {
        deque.toList()
    }

    fun clear() = synchronized(lock) {
        deque.clear()
    }

    val size: Int
        get() = synchronized(lock) { deque.size }

    companion object {
        const val DEFAULT_MAX_LINES = 300
    }
}

/**
 * Local-only ring-buffer logger with automatic secret redaction and off-main-thread file persistence.
 * Writes strictly to app-private `files/logs/recent.log` (rotating prior run to `previous.log`).
 * Never syncs logs to Turso or any cloud service.
 */
object RingLog {
    const val DEFAULT_MAX_LINES = RingLogBuffer.DEFAULT_MAX_LINES
    const val LOG_DIR_NAME = "logs"
    const val RECENT_LOG_FILE = "recent.log"
    const val PREVIOUS_LOG_FILE = "previous.log"

    // Matches DiagnosticsSheet.RedactionPatterns so log files never leak API keys or tokens.
    private val RedactionPatterns = listOf(
        Regex("AIza[0-9A-Za-z_\\-]{8,}"),
        Regex("gsk_[0-9A-Za-z_\\-]{8,}"),
        Regex("sk-or-[0-9A-Za-z_\\-]{8,}"),
        Regex("sk-[0-9A-Za-z_\\-]{12,}"),
        Regex("(?i)Bearer\\s+[0-9A-Za-z._\\-]{8,}"),
        Regex("(?i)([?&](?:key|token|auth)=)[^&\\s]+"),
    )

    private val buffer = RingLogBuffer(DEFAULT_MAX_LINES)
    private val flushScheduled = AtomicBoolean(false)

    private val ioExecutor: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "waifu-ringlog").apply { isDaemon = true }
    }

    @Volatile
    private var logsDir: File? = null

    /**
     * Redacts API keys, bearer tokens, and sensitive query parameters while preserving Unicode text.
     */
    fun redactSecrets(raw: String): String {
        if (raw.isEmpty()) return ""
        var redacted = raw
        RedactionPatterns.forEachIndexed { index, regex ->
            redacted = if (index == RedactionPatterns.lastIndex) {
                regex.replace(redacted) { match -> "${match.groupValues[1]}[redacted]" }
            } else {
                regex.replace(redacted, "[redacted]")
            }
        }
        return redacted
    }

    /**
     * Collapses line breaks/tabs into spaces and redacts secrets so each ring entry occupies one line.
     */
    fun sanitizeLine(raw: String): String {
        val singleLine = raw.replace(Regex("[\\r\\n\\t]+"), " ").trim()
        if (singleLine.isEmpty()) return ""
        return redactSecrets(singleLine)
    }

    /**
     * Formats a single diagnostic log line in UTC ISO-8601 format with redaction applied.
     */
    fun formatEntry(
        level: String,
        tag: String,
        message: String,
        timestampMs: Long = System.currentTimeMillis(),
    ): String {
        val ts = Instant.ofEpochMilli(timestampMs).toString()
        val safeTag = tag.replace(Regex("[\\r\\n\\t]+"), " ").trim().ifEmpty { "App" }
        val safeLevel = level.trim().uppercase().ifEmpty { "I" }
        val safeMsg = sanitizeLine(message)
        return "$ts $safeLevel/$safeTag: $safeMsg"
    }

    /**
     * Initializes local log storage and schedules `recent.log` -> `previous.log` rotation off the Main Thread.
     */
    fun init(context: Context) {
        val targetDir = File(context.applicationContext.filesDir, LOG_DIR_NAME)
        logsDir = targetDir
        info("RingLog", "Initialized local ring log (maxLines=$DEFAULT_MAX_LINES)")
        runCatching {
            ioExecutor.execute {
                rotateLogsOnDisk(targetDir)
                writeSnapshotToDisk(targetDir)
            }
        }
    }

    fun debug(tag: String, message: String) = log("D", tag, message)

    fun info(tag: String, message: String) = log("I", tag, message)

    fun warn(tag: String, message: String) = log("W", tag, message)

    fun error(tag: String, message: String, throwable: Throwable? = null) {
        val fullMessage = if (throwable == null) {
            message
        } else {
            val detail = throwable.message?.let { ": $it" }.orEmpty()
            "$message (${throwable.javaClass.simpleName}$detail)"
        }
        log("E", tag, fullMessage)
    }

    fun log(
        level: String,
        tag: String,
        message: String,
        timestampMs: Long = System.currentTimeMillis(),
    ) {
        val formatted = formatEntry(level, tag, message, timestampMs)
        buffer.append(formatted)
        flushAsync()
    }

    /**
     * Schedules a coalesced background write of the current ring buffer to `files/logs/recent.log`.
     */
    fun flushAsync() {
        val targetDir = logsDir ?: return
        if (!flushScheduled.compareAndSet(false, true)) return
        runCatching {
            ioExecutor.execute {
                try {
                    writeSnapshotToDisk(targetDir)
                } finally {
                    flushScheduled.set(false)
                }
            }
        }.onFailure {
            flushScheduled.set(false)
        }
    }

    /**
     * Best-effort synchronous flush intended strictly for the uncaught-exception crash path
     * right before the process terminates.
     */
    internal fun flushBlockingForCrash() {
        val targetDir = logsDir ?: return
        writeSnapshotToDisk(targetDir)
    }

    fun snapshot(): List<String> = buffer.snapshot()

    fun clear() {
        buffer.clear()
        flushAsync()
    }

    private fun rotateLogsOnDisk(dir: File) {
        runCatching {
            if (!dir.exists()) {
                dir.mkdirs()
                return
            }
            val recent = File(dir, RECENT_LOG_FILE)
            if (!recent.exists()) return
            val previous = File(dir, PREVIOUS_LOG_FILE)
            if (previous.exists()) {
                previous.delete()
            }
            if (!recent.renameTo(previous)) {
                recent.copyTo(previous, overwrite = true)
                recent.delete()
            }
        }
    }

    private fun writeSnapshotToDisk(dir: File) {
        runCatching {
            if (!dir.exists()) {
                dir.mkdirs()
            }
            val recent = File(dir, RECENT_LOG_FILE)
            val content = buffer.snapshot().joinToString(separator = "\n")
            recent.writeText(if (content.isEmpty()) "" else "$content\n", Charsets.UTF_8)
        }
    }
}
