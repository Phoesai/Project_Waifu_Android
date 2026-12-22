package com.phoesai.waifuagent.data.ai

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class HttpResponse(
    val statusCode: Int,
    val body: String,
    val retryAfterSeconds: Long? = null,
)

/**
 * Minimal HTTPS JSON POST client built on Android SDK [HttpsURLConnection].
 *
 * Security invariants:
 * - Never logs headers, API keys, URLs with secrets, or raw bodies.
 * - Bounds response reading so large payloads cannot exhaust 8 GB device memory.
 * - Always disconnects cleanly and rethrows [CancellationException].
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
        var connection: HttpsURLConnection? = null
        try {
            val opened = URL(url).openConnection()
            if (opened !is HttpsURLConnection) {
                throw IOException("Only HTTPS endpoints are allowed.")
            }
            connection = opened.apply {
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
            connection.setFixedLengthStreamingMode(payload.size)
            connection.outputStream.use { out ->
                out.write(payload)
                out.flush()
            }

            val code = connection.responseCode
            val stream: InputStream? = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.let { readUtf8Bounded(it, MAX_RESPONSE_BYTES) }.orEmpty()
            val retryAfter = parseRetryAfterSeconds(connection.getHeaderField("Retry-After"))
            HttpResponse(statusCode = code, body = body, retryAfterSeconds = retryAfter)
        } catch (e: CancellationException) {
            throw e
        } finally {
            connection?.disconnect()
        }
    }

    private fun readUtf8Bounded(raw: InputStream, maxBytes: Int): String {
        BufferedInputStream(raw).use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            var total = 0
            while (total < maxBytes) {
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
        const val CONNECT_TIMEOUT_MS = 15_000
        const val READ_TIMEOUT_MS = 45_000
        const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024
        const val MAX_RETRY_AFTER_SECONDS = 8L
    }
}
