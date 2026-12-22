package com.phoesai.waifuagent.data.ai

import android.util.Log
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.HttpsURLConnection
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

data class HttpResponse(
    val statusCode: Int,
    val body: String,
    val retryAfterSeconds: Long? = null,
)

/**
 * Minimal HTTPS JSON POST client built on Android SDK [HttpsURLConnection].
 *
 * Security & cancellation invariants:
 * - Never logs headers, API keys, URLs with secrets, or raw bodies.
 * - Bounds response reading so large payloads cannot exhaust 8 GB device memory.
 * - On coroutine cancellation, disconnects the socket on a daemon thread so blocking reads
 *   abort promptly without risking NetworkOnMainThreadException, and rethrows [CancellationException].
 */
class AiHttpClient(
    private val connectTimeoutMs: Int = CONNECT_TIMEOUT_MS,
    private val readTimeoutMs: Int = READ_TIMEOUT_MS,
) {
    suspend fun postJson(
        url: String,
        headers: Map<String, String>,
        jsonBody: String,
    ): HttpResponse = withContext(Dispatchers.IO) {
        val connectionRef = AtomicReference<HttpsURLConnection?>(null)
        val cancelled = AtomicBoolean(false)

        fun disconnectQuietly(conn: HttpsURLConnection?) {
            if (conn == null) return
            try {
                conn.disconnect()
            } catch (e: Exception) {
                Log.d(TAG, "Socket disconnect error (${e.javaClass.simpleName})")
            }
        }

        val cancelHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
            if (cause != null) {
                cancelled.set(true)
                val activeConn = connectionRef.getAndSet(null)
                if (activeConn != null) {
                    // invokeOnCompletion may run on the main thread when the user taps Stop;
                    // disconnect off-thread to avoid NetworkOnMainThreadException.
                    Thread({ disconnectQuietly(activeConn) }, "ai-http-cancel")
                        .apply { isDaemon = true }
                        .start()
                }
            }
        }

        try {
            coroutineContext.ensureActive()
            val opened = URL(url).openConnection()
            if (opened !is HttpsURLConnection) {
                throw IOException("Only HTTPS endpoints are allowed.")
            }
            connectionRef.set(opened)
            if (cancelled.get() || !coroutineContext.isActive) {
                disconnectQuietly(connectionRef.getAndSet(null))
                throw CancellationException("HTTP request cancelled before connecting.")
            }

            opened.apply {
                requestMethod = "POST"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                doOutput = true
                useCaches = false
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }

            val payload = jsonBody.toByteArray(StandardCharsets.UTF_8)
            opened.setFixedLengthStreamingMode(payload.size)
            opened.outputStream.use { out ->
                out.write(payload)
                out.flush()
            }

            coroutineContext.ensureActive()
            val code = opened.responseCode
            val stream: InputStream? = if (code in 200..299) opened.inputStream else opened.errorStream
            val body = stream?.let { readUtf8Bounded(it, MAX_RESPONSE_BYTES, cancelled) }.orEmpty()
            coroutineContext.ensureActive()
            val retryAfter = parseRetryAfterSeconds(opened.getHeaderField("Retry-After"))
            HttpResponse(statusCode = code, body = body, retryAfterSeconds = retryAfter)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            if (cancelled.get() || !coroutineContext.isActive) {
                throw CancellationException("HTTP request cancelled.").apply { initCause(e) }
            }
            throw e
        } finally {
            cancelHandle?.dispose()
            disconnectQuietly(connectionRef.getAndSet(null))
        }
    }

    private suspend fun readUtf8Bounded(
        raw: InputStream,
        maxBytes: Int,
        cancelled: AtomicBoolean,
    ): String {
        BufferedInputStream(raw).use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            var total = 0
            while (total < maxBytes) {
                if (cancelled.get()) {
                    throw CancellationException("HTTP response read cancelled.")
                }
                coroutineContext.ensureActive()
                val read = input.read(buffer, 0, minOf(buffer.size, maxBytes - total))
                if (read == -1) break
                out.write(buffer, 0, read)
                total += read
            }
            return out.toString(StandardCharsets.UTF_8.name())
        }
    }

    private fun parseRetryAfterSeconds(header: String?): Long? {
        val raw = header?.trim()?.toLongOrNull() ?: return null
        return raw.coerceIn(0L, MAX_RETRY_AFTER_SECONDS)
    }

    private companion object {
        const val TAG = "AiHttpClient"
        const val CONNECT_TIMEOUT_MS = 15_000
        const val READ_TIMEOUT_MS = 45_000
        const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024
        const val MAX_RETRY_AFTER_SECONDS = 8L
    }
}
