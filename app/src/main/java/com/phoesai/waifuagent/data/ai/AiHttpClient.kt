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
    val retryAfterHeader: String? = null,
    val contentType: String? = null,
    val finalUrl: String? = null,
)

/**
 * Minimal HTTPS client built on Android SDK [HttpsURLConnection].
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
    ): HttpResponse = executeOnce(
        url = url,
        method = "POST",
        headers = mapOf(
            "Content-Type" to "application/json; charset=utf-8",
            "Accept" to "application/json",
        ) + headers,
        jsonBody = jsonBody,
        maxBytes = MAX_RESPONSE_BYTES,
        followRedirects = true,
        rejectBinaryContent = false,
    )

    /**
     * Bounded HTTPS GET for text/HTML pages. Disables automatic redirects so every hop can be
     * verified by [urlValidator] (e.g., to reject redirects to private/local addresses or HTTP).
     */
    suspend fun getText(
        url: String,
        headers: Map<String, String> = emptyMap(),
        maxBytes: Int = MAX_GET_BYTES,
        maxRedirects: Int = MAX_REDIRECTS,
        urlValidator: ((String) -> String?)? = null,
    ): HttpResponse = withContext(Dispatchers.IO) {
        var currentUrl = url
        for (hop in 0..maxRedirects) {
            coroutineContext.ensureActive()
            urlValidator?.invoke(currentUrl)?.let { reason ->
                throw IOException(reason)
            }
            val response = executeOnceInternal(
                url = currentUrl,
                method = "GET",
                headers = mapOf(
                    "Accept" to "text/html,text/plain;q=0.9,*/*;q=0.1",
                    "User-Agent" to "ProjectWaifuAndroid/1.0",
                ) + headers,
                jsonBody = null,
                maxBytes = maxBytes,
                followRedirects = false,
                rejectBinaryContent = true,
            )
            if (response.statusCode in REDIRECT_CODES) {
                if (hop >= maxRedirects) {
                    throw IOException("Too many redirects (limit $maxRedirects).")
                }
                val location = response.finalUrl?.takeIf { it.isNotBlank() }
                    ?: throw IOException("Redirect response was missing a Location header.")
                currentUrl = URL(URL(currentUrl), location).toString()
                continue
            }
            return@withContext response.copy(finalUrl = currentUrl)
        }
        throw IOException("Too many redirects (limit $maxRedirects).")
    }

    private suspend fun executeOnce(
        url: String,
        method: String,
        headers: Map<String, String>,
        jsonBody: String?,
        maxBytes: Int,
        followRedirects: Boolean,
        rejectBinaryContent: Boolean,
    ): HttpResponse = withContext(Dispatchers.IO) {
        executeOnceInternal(
            url = url,
            method = method,
            headers = headers,
            jsonBody = jsonBody,
            maxBytes = maxBytes,
            followRedirects = followRedirects,
            rejectBinaryContent = rejectBinaryContent,
        )
    }

    private suspend fun executeOnceInternal(
        url: String,
        method: String,
        headers: Map<String, String>,
        jsonBody: String?,
        maxBytes: Int,
        followRedirects: Boolean,
        rejectBinaryContent: Boolean,
    ): HttpResponse {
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
                requestMethod = method
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = followRedirects
                useCaches = false
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
                if (jsonBody != null) {
                    doOutput = true
                }
            }

            if (jsonBody != null) {
                val payload = jsonBody.toByteArray(StandardCharsets.UTF_8)
                opened.setFixedLengthStreamingMode(payload.size)
                opened.outputStream.use { out ->
                    out.write(payload)
                    out.flush()
                }
            }

            coroutineContext.ensureActive()
            val code = opened.responseCode
            val contentType = opened.contentType
            val rawRetryAfter = opened.getHeaderField("Retry-After")
            val retryAfter = parseRetryAfterSeconds(rawRetryAfter)
            if (!followRedirects && code in REDIRECT_CODES) {
                return HttpResponse(
                    statusCode = code,
                    body = "",
                    retryAfterSeconds = retryAfter,
                    retryAfterHeader = rawRetryAfter,
                    contentType = contentType,
                    finalUrl = opened.getHeaderField("Location"),
                )
            }
            if (rejectBinaryContent && code in 200..299 && isDisallowedContentType(contentType)) {
                throw IOException("Unsupported content type (${contentType?.substringBefore(';')?.trim().orEmpty()}).")
            }
            val stream: InputStream? = if (code in 200..299) opened.inputStream else opened.errorStream
            val limit = if (code in 200..299) maxBytes else minOf(maxBytes, MAX_ERROR_BYTES)
            val body = stream?.let { readUtf8Bounded(it, limit, cancelled) }.orEmpty()
            coroutineContext.ensureActive()
            return HttpResponse(
                statusCode = code,
                body = body,
                retryAfterSeconds = retryAfter,
                retryAfterHeader = rawRetryAfter,
                contentType = contentType,
                finalUrl = url,
            )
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

    private fun isDisallowedContentType(contentType: String?): Boolean {
        val mediaType = contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
        if (mediaType.isEmpty()) return false
        return mediaType.startsWith("image/") ||
            mediaType.startsWith("video/") ||
            mediaType.startsWith("audio/") ||
            mediaType.startsWith("font/") ||
            mediaType == "application/pdf" ||
            mediaType == "application/zip" ||
            mediaType == "application/gzip" ||
            mediaType == "application/octet-stream"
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
        const val MAX_GET_BYTES = 512 * 1024
        const val MAX_ERROR_BYTES = 16 * 1024
        const val MAX_REDIRECTS = 3
        const val MAX_RETRY_AFTER_SECONDS = 8L
        val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
    }
}
