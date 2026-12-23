package com.phoesai.waifuagent.data.tools

import android.util.Log
import com.phoesai.waifuagent.data.ai.wrapUntrustedExternalData
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL
import java.net.UnknownHostException
import java.nio.charset.Charset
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

data class WebPageContent(
    val url: String,
    val host: String,
    val title: String,
    val text: String,
    val isTruncated: Boolean,
) {
    /** The only form in which fetched web content may be passed to an AI model. */
    fun forAi(): String = wrapUntrustedExternalData("web_page", text)
}

sealed interface LinkFetchResult {
    data class Success(val page: WebPageContent) : LinkFetchResult
    data class Failure(val message: String) : LinkFetchResult
}

/**
 * Fetches readable text from a public `https://` web page with strict safety bounds:
 * - HTTPS only (default port 443), no embedded credentials, no spaces/control chars.
 * - Rejects loopback, link-local, RFC1918 private, CGNAT, ULA, multicast, and local hostnames
 *   both on the initial URL and on every redirect hop (up to [MAX_REDIRECTS]).
 * - Bounds download size to [MAX_RESPONSE_BYTES] and extracted text to [MAX_TEXT_CHARS].
 * - Disconnects the active socket off-thread on coroutine cancellation.
 */
object LinkFetcher {
    private const val TAG = "LinkFetcher"
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val MAX_RESPONSE_BYTES = 512 * 1024
    private const val MAX_TEXT_CHARS = 4_000
    private const val MAX_REDIRECTS = 3

    private val BLOCK_BREAK_TAGS = Regex("</?(?:p|div|li|ul|ol|h[1-6]|br|tr|blockquote|section|article|header|footer|pre)(?:\\s[^>]*)?>", RegexOption.IGNORE_CASE)
    private val STRIP_TAGS = Regex("<[^>]*>")
    private val HORIZONTAL_SPACES = Regex("[ \\t\\r\\f]+")
    private val MULTI_NEWLINES = Regex("\\n{3,}")
    private val CHARSET_REGEX = Regex("charset\\s*=\\s*\"?([A-Za-z0-9._-]+)\"?", RegexOption.IGNORE_CASE)
    private val NUMERIC_HEX_ENTITY = Regex("&#[xX]([0-9a-fA-F]{1,6});")
    private val NUMERIC_DEC_ENTITY = Regex("&#([0-9]{1,7});")

    suspend fun fetch(rawUrl: String): LinkFetchResult = withContext(Dispatchers.IO) {
        var currentUrl = rawUrl.trim()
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
                    Thread({ disconnectQuietly(activeConn) }, "link-fetch-cancel")
                        .apply { isDaemon = true }
                        .start()
                }
            }
        }

        try {
            for (hop in 0..MAX_REDIRECTS) {
                coroutineContext.ensureActive()
                val target = when (val validated = validatePublicHttpsUrl(currentUrl)) {
                    is UrlValidation.Invalid -> return@withContext LinkFetchResult.Failure(validated.message)
                    is UrlValidation.Valid -> validated
                }

                val opened = URL(target.url).openConnection()
                if (opened !is HttpsURLConnection) {
                    return@withContext LinkFetchResult.Failure("Only HTTPS links are supported.")
                }
                connectionRef.set(opened)
                if (cancelled.get() || !coroutineContext.isActive) {
                    disconnectQuietly(connectionRef.getAndSet(null))
                    throw CancellationException("Link fetch cancelled before connecting.")
                }

                opened.apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    useCaches = false
                    setRequestProperty("Accept", "text/html, text/plain;q=0.9, application/xhtml+xml;q=0.8")
                    setRequestProperty("Accept-Language", "en,my;q=0.8")
                    setRequestProperty("User-Agent", "ProjectWaifuAndroid/1.0")
                }

                val code = opened.responseCode
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    val location = opened.getHeaderField("Location")?.trim().orEmpty()
                    disconnectQuietly(connectionRef.getAndSet(null))
                    if (location.isEmpty()) {
                        return@withContext LinkFetchResult.Failure("Redirect response (HTTP $code) had no Location header.")
                    }
                    if (hop == MAX_REDIRECTS) {
                        return@withContext LinkFetchResult.Failure("Too many redirects (max $MAX_REDIRECTS).")
                    }
                    currentUrl = try {
                        URI(target.url).resolve(location).toString()
                    } catch (e: Exception) {
                        Log.w(TAG, "Malformed redirect URI (${e.javaClass.simpleName})")
                        return@withContext LinkFetchResult.Failure("Invalid redirect address.")
                    }
                    continue
                }

                if (code !in 200..299) {
                    return@withContext LinkFetchResult.Failure("Page returned HTTP $code.")
                }

                val contentType = opened.contentType?.trim().orEmpty()
                val lowerType = contentType.lowercase()
                val isSupportedType = lowerType.isEmpty() ||
                    lowerType.contains("text/html") ||
                    lowerType.contains("text/plain") ||
                    lowerType.contains("application/xhtml+xml")
                if (!isSupportedType) {
                    val shown = contentType.substringBefore(';').ifBlank { "unknown" }
                    return@withContext LinkFetchResult.Failure(
                        "Unsupported content type ($shown). Only web pages and plain text can be summarized.",
                    )
                }

                val charset = extractCharset(contentType)
                val (bytes, byteTruncated) = readBytesBounded(opened.inputStream, MAX_RESPONSE_BYTES, cancelled)
                coroutineContext.ensureActive()
                val rawBody = String(bytes, charset)

                val isPlainText = lowerType.contains("text/plain") && !lowerType.contains("text/html")
                val title = if (isPlainText) "" else extractTitle(rawBody)
                val extractedFull = if (isPlainText) {
                    rawBody.replace("\r\n", "\n").replace('\r', '\n').trim()
                } else {
                    extractHtmlText(rawBody)
                }

                if (extractedFull.isBlank()) {
                    return@withContext LinkFetchResult.Failure(
                        "No readable text found on this page (it may require JavaScript or login).",
                    )
                }

                val isTruncated = byteTruncated || extractedFull.length > MAX_TEXT_CHARS
                val boundedText = extractedFull.take(MAX_TEXT_CHARS).trim()
                return@withContext LinkFetchResult.Success(
                    WebPageContent(
                        url = target.url,
                        host = target.host,
                        title = title,
                        text = boundedText,
                        isTruncated = isTruncated,
                    ),
                )
            }
            LinkFetchResult.Failure("Too many redirects (max $MAX_REDIRECTS).")
        } catch (e: CancellationException) {
            throw e
        } catch (e: SocketTimeoutException) {
            Log.w(TAG, "Link fetch timed out")
            LinkFetchResult.Failure("Timed out waiting for the web page.")
        } catch (e: UnknownHostException) {
            Log.w(TAG, "Link fetch host lookup failed")
            LinkFetchResult.Failure("Could not resolve that website address.")
        } catch (e: IOException) {
            if (cancelled.get() || !coroutineContext.isActive) {
                throw CancellationException("Link fetch cancelled.").apply { initCause(e) }
            }
            Log.w(TAG, "Link fetch IO error (${e.javaClass.simpleName})")
            LinkFetchResult.Failure("Could not load page (${e.javaClass.simpleName}).")
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected link fetch error (${e.javaClass.simpleName})")
            LinkFetchResult.Failure("Could not load page (${e.javaClass.simpleName}).")
        } finally {
            cancelHandle?.dispose()
            disconnectQuietly(connectionRef.getAndSet(null))
        }
    }

    private sealed interface UrlValidation {
        data class Valid(val url: String, val host: String) : UrlValidation
        data class Invalid(val message: String) : UrlValidation
    }

    private fun validatePublicHttpsUrl(raw: String): UrlValidation {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return UrlValidation.Invalid("Enter an https:// URL.")
        if (trimmed.any { it.isWhitespace() || it.isISOControl() }) {
            return UrlValidation.Invalid("Remove spaces or line breaks from the URL.")
        }
        val uri = try {
            URI(trimmed)
        } catch (e: Exception) {
            return UrlValidation.Invalid("Enter a valid https:// URL.")
        }
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            return UrlValidation.Invalid("Start the URL with https:// (only HTTPS links are supported).")
        }
        if (uri.userInfo != null) {
            return UrlValidation.Invalid("URLs with embedded usernames or passwords are not allowed.")
        }
        if (uri.port != -1 && uri.port != 443) {
            return UrlValidation.Invalid("Only standard HTTPS port 443 is supported.")
        }
        val rawHost = uri.host?.trim()?.lowercase().orEmpty()
        val host = if (rawHost.startsWith("[") && rawHost.endsWith("]")) {
            rawHost.substring(1, rawHost.length - 1)
        } else {
            rawHost
        }
        if (host.isEmpty()) return UrlValidation.Invalid("The URL is missing a website address.")
        if (isBlockedHostName(host)) {
            return UrlValidation.Invalid("Local or private network addresses are blocked.")
        }

        val addresses = try {
            InetAddress.getAllByName(host)
        } catch (e: UnknownHostException) {
            return UrlValidation.Invalid("Could not resolve $host.")
        } catch (e: Exception) {
            return UrlValidation.Invalid("Could not check website address (${e.javaClass.simpleName}).")
        }
        if (addresses.isEmpty()) return UrlValidation.Invalid("Could not resolve $host.")
        if (addresses.any(::isPrivateOrLocalAddress)) {
            return UrlValidation.Invalid("Local or private network addresses are blocked.")
        }
        return UrlValidation.Valid(url = uri.toString(), host = host)
    }

    private fun isBlockedHostName(host: String): Boolean =
        host == "localhost" ||
            host.endsWith(".localhost") ||
            host.endsWith(".local") ||
            host.endsWith(".internal") ||
            host.endsWith(".home.arpa")

    private fun isPrivateOrLocalAddress(address: InetAddress): Boolean {
        if (address.isAnyLocalAddress ||
            address.isLoopbackAddress ||
            address.isLinkLocalAddress ||
            address.isSiteLocalAddress ||
            address.isMulticastAddress
        ) {
            return true
        }
        val bytes = address.address
        if (bytes.size == 4) {
            return isSpecialIpv4(bytes)
        }
        if (bytes.size == 16) {
            val b0 = bytes[0].toInt() and 0xFF
            if ((b0 and 0xFE) == 0xFC) return true // IPv6 ULA fc00::/7
            val isIpv4Mapped = (0..9).all { bytes[it] == 0.toByte() } &&
                bytes[10] == 0xFF.toByte() && bytes[11] == 0xFF.toByte()
            if (isIpv4Mapped) {
                val v4 = bytes.copyOfRange(12, 16)
                val v4Addr = InetAddress.getByAddress(v4)
                return v4Addr.isAnyLocalAddress ||
                    v4Addr.isLoopbackAddress ||
                    v4Addr.isLinkLocalAddress ||
                    v4Addr.isSiteLocalAddress ||
                    isSpecialIpv4(v4)
            }
        }
        return false
    }

    private fun isSpecialIpv4(bytes: ByteArray): Boolean {
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        return b0 == 0 ||
            (b0 == 100 && b1 in 64..127) || // CGNAT 100.64.0.0/10
            (b0 == 192 && b1 == 0) ||
            (b0 == 198 && b1 in 18..19)
    }

    private fun extractCharset(contentType: String): Charset {
        val match = CHARSET_REGEX.find(contentType) ?: return StandardCharsets.UTF_8
        return try {
            Charset.forName(match.groupValues[1])
        } catch (e: Exception) {
            Log.d(TAG, "Unsupported charset in Content-Type; defaulting to UTF-8")
            StandardCharsets.UTF_8
        }
    }

    private suspend fun readBytesBounded(
        raw: InputStream,
        maxBytes: Int,
        cancelled: AtomicBoolean,
    ): Pair<ByteArray, Boolean> {
        BufferedInputStream(raw).use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            var total = 0
            var truncated = false
            while (true) {
                if (cancelled.get()) throw CancellationException("Link fetch cancelled.")
                coroutineContext.ensureActive()
                val remaining = maxBytes - total
                if (remaining <= 0) {
                    truncated = input.read() != -1
                    break
                }
                val read = input.read(buffer, 0, minOf(buffer.size, remaining))
                if (read == -1) break
                out.write(buffer, 0, read)
                total += read
            }
            return out.toByteArray() to truncated
        }
    }

    private fun extractTitle(html: String): String {
        val start = html.indexOf("<title", ignoreCase = true)
        if (start == -1) return ""
        val openEnd = html.indexOf('>', start)
        if (openEnd == -1) return ""
        val close = html.indexOf("</title>", openEnd + 1, ignoreCase = true)
        if (close == -1) return ""
        val raw = html.substring(openEnd + 1, close)
        return decodeHtmlEntities(STRIP_TAGS.replace(raw, " "))
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(160)
    }

    private fun extractHtmlText(html: String): String {
        var cleaned = stripComments(html)
        cleaned = stripTagBlock(cleaned, "script")
        cleaned = stripTagBlock(cleaned, "style")
        cleaned = stripTagBlock(cleaned, "noscript")
        cleaned = stripTagBlock(cleaned, "svg")
        cleaned = stripTagBlock(cleaned, "title")
        cleaned = BLOCK_BREAK_TAGS.replace(cleaned, "\n")
        cleaned = STRIP_TAGS.replace(cleaned, " ")
        cleaned = decodeHtmlEntities(cleaned)
        cleaned = cleaned.replace('\u00A0', ' ')
        val normalizedLines = cleaned.split('\n').map { line ->
            HORIZONTAL_SPACES.replace(line, " ").trim()
        }.filter { it.isNotEmpty() }
        return MULTI_NEWLINES.replace(normalizedLines.joinToString("\n"), "\n\n").trim()
    }

    private fun stripComments(input: String): String {
        val out = StringBuilder(input.length)
        var index = 0
        while (index < input.length) {
            val start = input.indexOf("<!--", index)
            if (start == -1) {
                out.append(input, index, input.length)
                break
            }
            out.append(input, index, start)
            val end = input.indexOf("-->", start + 4)
            index = if (end == -1) input.length else end + 3
        }
        return out.toString()
    }

    private fun stripTagBlock(input: String, tagName: String): String {
        val openPrefix = "<$tagName"
        val closeTag = "</$tagName>"
        val out = StringBuilder(input.length)
        var index = 0
        while (index < input.length) {
            val start = input.indexOf(openPrefix, index, ignoreCase = true)
            if (start == -1) {
                out.append(input, index, input.length)
                break
            }
            val nextIdx = start + openPrefix.length
            val isTagBoundary = nextIdx < input.length &&
                (input[nextIdx].isWhitespace() || input[nextIdx] == '>' || input[nextIdx] == '/')
            if (!isTagBoundary) {
                out.append(input, index, nextIdx)
                index = nextIdx
                continue
            }
            out.append(input, index, start)
            val openEnd = input.indexOf('>', nextIdx)
            if (openEnd == -1) break
            if (input[openEnd - 1] == '/') {
                index = openEnd + 1
                continue
            }
            val closeStart = input.indexOf(closeTag, openEnd + 1, ignoreCase = true)
            index = if (closeStart == -1) input.length else closeStart + closeTag.length
        }
        return out.toString()
    }

    private fun decodeHtmlEntities(input: String): String {
        var text = input
            .replace("&nbsp;", " ", ignoreCase = true)
            .replace("&quot;", "\"", ignoreCase = true)
            .replace("&apos;", "'", ignoreCase = true)
            .replace("&#39;", "'")
            .replace("&lt;", "<", ignoreCase = true)
            .replace("&gt;", ">", ignoreCase = true)
        text = NUMERIC_HEX_ENTITY.replace(text) { match ->
            val code = match.groupValues[1].toIntOrNull(16)
            if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else match.value
        }
        text = NUMERIC_DEC_ENTITY.replace(text) { match ->
            val code = match.groupValues[1].toIntOrNull()
            if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else match.value
        }
        return text.replace("&amp;", "&", ignoreCase = true)
    }
}
