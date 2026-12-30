package com.phoesai.waifuagent.data.voice

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Recorded audio payload. Intentionally not a data class so generated `toString()` never leaks
 * raw audio bytes into logs or crash reports.
 */
class RecordedAudio(
    val bytes: ByteArray,
    val mimeType: String,
    val durationMs: Long,
) {
    override fun toString(): String =
        "RecordedAudio(redacted, mimeType=$mimeType, durationMs=$durationMs, bytes=${bytes.size})"
}

sealed interface RecordingResult {
    class Success(val audio: RecordedAudio) : RecordingResult {
        override fun toString(): String = "Success($audio)"
    }

    data class Failure(val message: String) : RecordingResult
}

/**
 * Foreground-only push-to-talk audio recorder writing to private app cache (`cacheDir/ptt_audio`).
 *
 * Security & hygiene invariants:
 * - No wake word and no background listening: caller invokes [start] on user tap and [cancel]
 *   whenever the screen leaves the foreground.
 * - Temp files are deleted on completion, cancellation, error, and stale-file sweep at [start].
 * - Never logs raw audio bytes, file contents, or secrets.
 */
class PushToTalkRecorder(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val lock = Any()

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startedAtMs: Long = 0L
    private var session: Long = 0L

    private var maxDurationRunnable: Runnable? = null

    val isRecording: Boolean
        get() = synchronized(lock) { recorder != null }

    /**
     * Starts recording mono AAC/M4A speech. The caller must already hold `RECORD_AUDIO`.
     * [onMaxDurationReached] runs on the main thread if recording hits [MAX_DURATION_MS].
     */
    fun start(onMaxDurationReached: () -> Unit): RecordingResult {
        synchronized(lock) {
            cancelLocked()
            val dir = audioCacheDir()
            purgeStaleFiles(dir)

            val file = try {
                File.createTempFile(TEMP_PREFIX, TEMP_SUFFIX, dir)
            } catch (e: IOException) {
                Log.e(TAG, "Failed to create temp audio file (${e.javaClass.simpleName})")
                return RecordingResult.Failure("Could not prepare temporary audio storage.")
            }

            val mediaRecorder = createMediaRecorder()
            try {
                mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
                mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                mediaRecorder.setAudioChannels(1)
                mediaRecorder.setAudioSamplingRate(SAMPLE_RATE_HZ)
                mediaRecorder.setAudioEncodingBitRate(BIT_RATE_BPS)
                mediaRecorder.setMaxDuration(MAX_DURATION_MS.toInt())
                mediaRecorder.setOutputFile(file.absolutePath)
                mediaRecorder.prepare()
                mediaRecorder.start()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start MediaRecorder (${e.javaClass.simpleName})")
                releaseRecorderQuietly(mediaRecorder)
                deleteQuietly(file)
                return RecordingResult.Failure(
                    "Could not start microphone recording (${e.javaClass.simpleName}). Another app may be using it.",
                )
            }

            val activeSession = ++session
            recorder = mediaRecorder
            outputFile = file
            startedAtMs = System.currentTimeMillis()

            val timeout = Runnable {
                val shouldNotify = synchronized(lock) {
                    session == activeSession && recorder != null
                }
                if (shouldNotify) {
                    onMaxDurationReached()
                }
            }
            maxDurationRunnable = timeout
            mainHandler.postDelayed(timeout, MAX_DURATION_MS)

            return RecordingResult.Success(
                RecordedAudio(bytes = ByteArray(0), mimeType = MIME_TYPE, durationMs = 0L),
            )
        }
    }

    /**
     * Stops recording, reads the audio bytes on [Dispatchers.IO], and always deletes the temp file.
     */
    suspend fun stopAndRead(): RecordingResult {
        val snapshot = synchronized(lock) {
            val activeRecorder = recorder
                ?: return RecordingResult.Failure("No active recording to finish.")
            val file = outputFile
            val durationMs = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(0L)
            clearTimeoutLocked()
            recorder = null
            outputFile = null
            startedAtMs = 0L
            session++
            StopSnapshot(activeRecorder, file, durationMs)
        }

        val stopFailure = try {
            snapshot.recorder.stop()
            null
        } catch (e: RuntimeException) {
            // MediaRecorder.stop() throws RuntimeException when stopped too quickly or without audio data.
            Log.w(TAG, "MediaRecorder.stop failed (${e.javaClass.simpleName})")
            "Recording was too short or contained no audio. Hold/speak a moment longer and try again."
        } finally {
            releaseRecorderQuietly(snapshot.recorder)
        }

        val file = snapshot.file
        if (stopFailure != null || file == null) {
            deleteQuietly(file)
            return RecordingResult.Failure(stopFailure ?: "Temporary audio file was missing.")
        }

        return withContext(Dispatchers.IO) {
            try {
                if (snapshot.durationMs < MIN_DURATION_MS) {
                    return@withContext RecordingResult.Failure("Recording was too short. Please speak and try again.")
                }
                if (!file.exists()) {
                    return@withContext RecordingResult.Failure("Temporary audio file was removed before reading.")
                }
                val size = file.length()
                if (size <= 0L) {
                    return@withContext RecordingResult.Failure("No audio was captured. Please try again.")
                }
                if (size > MAX_AUDIO_BYTES) {
                    return@withContext RecordingResult.Failure(
                        "Recording exceeded size limit (${size / 1024} KB; max ${MAX_AUDIO_BYTES / 1024} KB).",
                    )
                }
                val bytes = file.readBytes()
                RecordingResult.Success(
                    RecordedAudio(
                        bytes = bytes,
                        mimeType = MIME_TYPE,
                        durationMs = snapshot.durationMs,
                    ),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to read recorded audio (${e.javaClass.simpleName})")
                RecordingResult.Failure("Could not read recorded audio (${e.javaClass.simpleName}).")
            } finally {
                deleteQuietly(file)
            }
        }
    }

    /** Stops and discards any active recording, immediately deleting its temp file. */
    fun cancel() {
        synchronized(lock) {
            cancelLocked()
        }
    }

    private fun cancelLocked() {
        clearTimeoutLocked()
        session++
        val activeRecorder = recorder
        val file = outputFile
        recorder = null
        outputFile = null
        startedAtMs = 0L
        if (activeRecorder != null) {
            try {
                activeRecorder.stop()
            } catch (e: RuntimeException) {
                Log.d(TAG, "Ignored stop error during cancel (${e.javaClass.simpleName})")
            } finally {
                releaseRecorderQuietly(activeRecorder)
            }
        }
        deleteQuietly(file)
    }

    private fun clearTimeoutLocked() {
        maxDurationRunnable?.let { mainHandler.removeCallbacks(it) }
        maxDurationRunnable = null
    }

    @Suppress("DEPRECATION")
    private fun createMediaRecorder(): MediaRecorder =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(appContext)
        } else {
            MediaRecorder()
        }

    private fun audioCacheDir(): File = File(appContext.cacheDir, CACHE_SUBDIR).apply {
        if (!exists()) mkdirs()
    }

    private fun purgeStaleFiles(dir: File) {
        val entries = dir.listFiles() ?: return
        for (entry in entries) {
            if (entry.isFile && entry.name.startsWith(TEMP_PREFIX)) {
                deleteQuietly(entry)
            }
        }
    }

    private fun releaseRecorderQuietly(target: MediaRecorder) {
        try {
            target.reset()
        } catch (e: RuntimeException) {
            Log.d(TAG, "MediaRecorder.reset failed (${e.javaClass.simpleName})")
        }
        try {
            target.release()
        } catch (e: RuntimeException) {
            Log.d(TAG, "MediaRecorder.release failed (${e.javaClass.simpleName})")
        }
    }

    private fun deleteQuietly(file: File?) {
        if (file == null) return
        try {
            if (file.exists() && !file.delete()) {
                Log.w(TAG, "Could not delete temp audio file")
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "SecurityException deleting temp audio file (${e.javaClass.simpleName})")
        }
    }

    private class StopSnapshot(
        val recorder: MediaRecorder,
        val file: File?,
        val durationMs: Long,
    )

    companion object {
        private const val TAG = "PushToTalkRecorder"
        private const val CACHE_SUBDIR = "ptt_audio"
        private const val TEMP_PREFIX = "ptt_"
        private const val TEMP_SUFFIX = ".m4a"
        const val MIME_TYPE = "audio/mp4"
        private const val SAMPLE_RATE_HZ = 16_000
        private const val BIT_RATE_BPS = 32_000
        const val MIN_DURATION_MS = 400L
        const val MAX_DURATION_MS = 60_000L
        const val MAX_AUDIO_BYTES = 2_000_000
    }
}
