package com.phoesai.waifuagent.data.diag

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi
import java.time.Instant
import java.util.concurrent.Executors

/**
 * Pure-Kotlin crash-loop detection and formatting helpers for JVM unit testing.
 */
object CrashGuardPolicy {
    const val DEFAULT_WINDOW_MS = 120_000L
    const val DEFAULT_THRESHOLD = 3
    const val MAX_STORED_TIMESTAMPS = 10

    // Mirrors ApplicationExitInfo reason constants so tests do not require Android framework stubs.
    const val EXIT_REASON_LOW_MEMORY = 3
    const val EXIT_REASON_CRASH = 4
    const val EXIT_REASON_CRASH_NATIVE = 5
    const val EXIT_REASON_ANR = 6

    private val TrackedExitReasons = setOf(
        EXIT_REASON_LOW_MEMORY,
        EXIT_REASON_CRASH,
        EXIT_REASON_CRASH_NATIVE,
        EXIT_REASON_ANR,
    )

    /**
     * Returns true if at least [threshold] crash timestamps fall within `[nowMs - windowMs, nowMs]`.
     */
    fun isCrashLoop(
        timestamps: List<Long>,
        nowMs: Long,
        windowMs: Long = DEFAULT_WINDOW_MS,
        threshold: Int = DEFAULT_THRESHOLD,
    ): Boolean {
        if (threshold <= 0) return true
        if (windowMs < 0L || timestamps.isEmpty()) return false
        val cutoff = nowMs - windowMs
        val count = timestamps.count { ts -> ts in cutoff..nowMs }
        return count >= threshold
    }

    /**
     * Keeps recent timestamps within `[nowMs - windowMs, nowMs]`, sorted ascending and capped.
     */
    fun pruneTimestamps(
        timestamps: List<Long>,
        nowMs: Long,
        windowMs: Long = DEFAULT_WINDOW_MS,
        maxEntries: Int = MAX_STORED_TIMESTAMPS,
    ): List<Long> {
        if (windowMs < 0L || maxEntries <= 0) return emptyList()
        val cutoff = nowMs - windowMs
        return timestamps
            .filter { ts -> ts in cutoff..nowMs }
            .sorted()
            .takeLast(maxEntries)
    }

    fun parseTimestamps(raw: String?): List<Long> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(",")
            .mapNotNull { part -> part.trim().toLongOrNull() }
    }

    fun serializeTimestamps(timestamps: List<Long>): String =
        timestamps.joinToString(",")

    fun isTrackedExitReason(reasonCode: Int): Boolean = reasonCode in TrackedExitReasons

    fun formatExitReason(reasonCode: Int, description: String?, timestampMs: Long): String {
        val label = when (reasonCode) {
            EXIT_REASON_ANR -> "ANR"
            EXIT_REASON_CRASH -> "CRASH"
            EXIT_REASON_CRASH_NATIVE -> "CRASH_NATIVE"
            EXIT_REASON_LOW_MEMORY -> "LOW_MEMORY"
            else -> "EXIT_$reasonCode"
        }
        val ts = Instant.ofEpochMilli(timestampMs).toString()
        val cleanDesc = description?.let { RingLog.sanitizeLine(it) }.orEmpty()
        return if (cleanDesc.isEmpty()) "$label at $ts" else "$label at $ts: $cleanDesc"
    }
}

/**
 * Installs a non-swallowing uncaught-exception recorder and inspects prior abnormal exits safely.
 * Disk I/O (`SharedPreferences` load and historical exit inspection) runs off the Main Thread.
 */
object CrashGuard {
    private const val PREFS_NAME = "waifu_crash_guard"
    private const val KEY_CRASH_TIMESTAMPS = "crash_timestamps"
    private const val KEY_LAST_CRASH_SUMMARY = "last_crash_summary"
    private const val MAX_HISTORICAL_EXITS = 5

    private val bgExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "waifu-crashguard").apply { isDaemon = true }
    }

    @Volatile
    var crashLoop: Boolean = false
        private set

    @Volatile
    var lastExitSummary: String? = null
        private set

    @Volatile
    private var installed: Boolean = false

    private var previousHandler: Thread.UncaughtExceptionHandler? = null

    /**
     * Pure-testable delegation wrapper around [CrashGuardPolicy.isCrashLoop].
     */
    fun isCrashLoop(
        timestamps: List<Long>,
        nowMs: Long,
        windowMs: Long = CrashGuardPolicy.DEFAULT_WINDOW_MS,
        threshold: Int = CrashGuardPolicy.DEFAULT_THRESHOLD,
    ): Boolean = CrashGuardPolicy.isCrashLoop(timestamps, nowMs, windowMs, threshold)

    /**
     * Installs the uncaught-exception handler immediately and checks crash history off the Main Thread.
     * Safe to call multiple times; subsequent calls are no-ops.
     */
    fun install(
        context: Context,
        nowProvider: () -> Long = { System.currentTimeMillis() },
    ) {
        val appContext = context.applicationContext
        synchronized(this) {
            if (installed) return
            installed = true
            previousHandler = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                try {
                    recordUncaughtException(appContext, thread, throwable, nowProvider())
                } catch (_: Throwable) {
                    // Never block propagation to the default crash handler.
                } finally {
                    previousHandler?.uncaughtException(thread, throwable)
                }
            }
        }

        runCatching {
            bgExecutor.execute {
                inspectHistory(appContext, nowProvider())
            }
        }
    }

    private fun inspectHistory(appContext: Context, nowMs: Long) {
        val prefs = runCatching {
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }.getOrNull()

        val storedTimestamps = prefs?.let {
            runCatching { CrashGuardPolicy.parseTimestamps(it.getString(KEY_CRASH_TIMESTAMPS, null)) }
                .getOrDefault(emptyList())
        }.orEmpty()

        val recentTimestamps = CrashGuardPolicy.pruneTimestamps(storedTimestamps, nowMs)
        crashLoop = isCrashLoop(recentTimestamps, nowMs)

        val savedCrashSummary = prefs?.let {
            runCatching { it.getString(KEY_LAST_CRASH_SUMMARY, null)?.takeIf { s -> s.isNotBlank() } }
                .getOrNull()
        }

        val exitInfoSummary = readHistoricalExitSummary(appContext)
        lastExitSummary = exitInfoSummary ?: savedCrashSummary

        if (crashLoop) {
            RingLog.warn(
                "CrashGuard",
                "Crash loop detected (${recentTimestamps.size} crashes in ${CrashGuardPolicy.DEFAULT_WINDOW_MS / 1000}s)",
            )
        }
        lastExitSummary?.let { summary ->
            RingLog.info("CrashGuard", "Last abnormal exit: $summary")
        }
    }

    private fun readHistoricalExitSummary(appContext: Context): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return runCatching {
            val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                ?: return null
            val exits = am.getHistoricalProcessExitReasons(appContext.packageName, 0, MAX_HISTORICAL_EXITS)
                ?: return null
            val matched = exits.firstOrNull { info -> isTrackedApplicationExit(info) }
                ?: return null
            CrashGuardPolicy.formatExitReason(
                reasonCode = matched.reason,
                description = matched.description,
                timestampMs = matched.timestamp,
            )
        }.getOrNull()
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun isTrackedApplicationExit(info: ApplicationExitInfo?): Boolean {
        if (info == null) return false
        return when (info.reason) {
            ApplicationExitInfo.REASON_ANR,
            ApplicationExitInfo.REASON_CRASH,
            ApplicationExitInfo.REASON_CRASH_NATIVE,
            ApplicationExitInfo.REASON_LOW_MEMORY,
            -> true
            else -> false
        }
    }

    private fun recordUncaughtException(
        appContext: Context,
        thread: Thread,
        throwable: Throwable,
        nowMs: Long,
    ) {
        val summary = RingLog.sanitizeLine(
            "UNCAUGHT on ${thread.name}: ${throwable.javaClass.simpleName}: ${throwable.message.orEmpty()}",
        )
        RingLog.error("CrashGuard", summary)
        RingLog.flushBlockingForCrash()

        runCatching {
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val existing = CrashGuardPolicy.parseTimestamps(prefs.getString(KEY_CRASH_TIMESTAMPS, null))
            val updated = CrashGuardPolicy.pruneTimestamps(existing + nowMs, nowMs)
            prefs.edit()
                .putString(KEY_CRASH_TIMESTAMPS, CrashGuardPolicy.serializeTimestamps(updated))
                .putString(KEY_LAST_CRASH_SUMMARY, summary)
                .commit()
        }
    }
}
