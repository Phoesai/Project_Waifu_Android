package com.phoesai.waifuagent.data.sync

import android.util.Log
import com.phoesai.waifuagent.data.ai.AiHttpClient
import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

sealed interface TursoArg {
    data object Null : TursoArg
    data class Text(val value: String) : TursoArg
    data class IntVal(val value: Long) : TursoArg
    data class FloatVal(val value: Double) : TursoArg

    companion object {
        fun nullableText(value: String?): TursoArg = if (value == null) Null else Text(value)
        fun bool(value: Boolean): TursoArg = IntVal(if (value) 1L else 0L)
    }
}

data class TursoStatement(
    val sql: String,
    val args: List<TursoArg> = emptyList(),
)

data class TursoCell(
    val type: String,
    val textValue: String? = null,
    val doubleValue: Double? = null,
) {
    fun asNullableString(): String? = when (type) {
        "null" -> null
        "text", "integer" -> textValue
        "float" -> doubleValue?.toString()
        else -> textValue
    }

    fun asString(default: String = ""): String = asNullableString() ?: default

    fun asInt(default: Int = 0): Int = when (type) {
        "integer", "text" -> textValue?.toLongOrNull()?.toInt() ?: default
        "float" -> doubleValue?.toInt() ?: default
        else -> default
    }

    fun asDouble(default: Double = 0.0): Double = when (type) {
        "float" -> doubleValue ?: default
        "integer", "text" -> textValue?.toDoubleOrNull() ?: default
        else -> default
    }

    fun asBoolean(default: Boolean = false): Boolean = asInt(if (default) 1 else 0) != 0
}

data class TursoQueryResult(
    val columns: List<String>,
    val rows: List<Map<String, TursoCell>>,
    val affectedRowCount: Long,
)

sealed interface TursoResult<out T> {
    data class Success<T>(val value: T) : TursoResult<T>
    data class Failure(val message: String) : TursoResult<Nothing>
}

/**
 * Normalizes a user-supplied `libsql://` or `https://` Turso database URL into the HTTPS
 * Hrana v2 pipeline endpoint (`https://<host>.../v2/pipeline`).
 * Rejects plaintext `http://`, whitespace, missing hosts, and query/fragment strings.
 */
fun normalizeTursoEndpoint(rawUrl: String): TursoResult<String> {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return TursoResult.Failure("Turso DB URL is empty.")
    if (trimmed.any { it.isWhitespace() }) return TursoResult.Failure("Turso DB URL must not contain spaces.")
    if (trimmed.contains('?') || trimmed.contains('#')) {
        return TursoResult.Failure("Remove query parameters or fragments from the Turso DB URL.")
    }
    val withoutScheme = when {
        trimmed.startsWith("libsql://", ignoreCase = true) -> trimmed.substring("libsql://".length)
        trimmed.startsWith("https://", ignoreCase = true) -> trimmed.substring("https://".length)
        else -> return TursoResult.Failure("Turso DB URL must start with libsql:// or https://.")
    }.trimEnd('/')

    val host = withoutScheme.substringBefore('/')
    if (host.isBlank()) return TursoResult.Failure("Add a database hostname after the URL scheme.")

    val pipelinePath = if (withoutScheme.endsWith("/v2/pipeline", ignoreCase = true)) {
        withoutScheme
    } else {
        "$withoutScheme/v2/pipeline"
    }
    return TursoResult.Success("https://$pipelinePath")
}

/**
 * Minimal Turso (`libSQL`) HTTP Hrana v2 pipeline client reusing [AiHttpClient].
 *
 * Security invariants:
 * - Auth token is sent strictly via `Authorization: Bearer <token>` header (never in URL).
 * - Never logs tokens, full URLs, or SQL payloads that may contain user memories.
 * - Checks every per-statement `type` inside HTTP 200 pipeline responses (SQL errors still arrive
 *   under HTTP 200 with `type: "error"`).
 */
class TursoClient(
    private val httpClient: AiHttpClient = AiHttpClient(),
) {
    suspend fun ping(rawUrl: String, authToken: String): TursoResult<Unit> {
        return when (
            val res = executePipeline(
                rawUrl = rawUrl,
                authToken = authToken,
                statements = listOf(TursoStatement("SELECT 1 AS ok")),
                allowRetry = false,
            )
        ) {
            is TursoResult.Failure -> res
            is TursoResult.Success -> TursoResult.Success(Unit)
        }
    }

    suspend fun executePipeline(
        rawUrl: String,
        authToken: String,
        statements: List<TursoStatement>,
        allowRetry: Boolean = true,
    ): TursoResult<List<TursoQueryResult>> {
        if (statements.isEmpty()) return TursoResult.Success(emptyList())
        val token = authToken.trim()
        if (token.isEmpty()) return TursoResult.Failure("Turso Auth Token is empty.")

        val endpoint = when (val normalized = normalizeTursoEndpoint(rawUrl)) {
            is TursoResult.Failure -> return normalized
            is TursoResult.Success -> normalized.value
        }

        val payload = buildPipelinePayload(statements)
        val headers = mapOf("Authorization" to "Bearer $token")
        val maxAttempts = if (allowRetry) 2 else 1
        var lastError = "Turso sync failed."

        for (attempt in 1..maxAttempts) {
            try {
                val response = httpClient.postJson(
                    url = endpoint,
                    headers = headers,
                    jsonBody = payload,
                )
                if (response.statusCode in 200..299) {
                    return parsePipelineResponse(response.body, statements.size)
                }

                val detail = sanitizeHttpError(response.statusCode, response.body)
                val retryable = response.statusCode == 429 || response.statusCode in 500..599
                if (!retryable || attempt == maxAttempts) {
                    return TursoResult.Failure(detail)
                }
                lastError = detail
                val delayMs = (response.retryAfterSeconds?.times(1000L) ?: 800L).coerceAtMost(4_000L)
                delay(delayMs)
            } catch (e: CancellationException) {
                throw e
            } catch (e: SocketTimeoutException) {
                lastError = "Turso request timed out."
                Log.w(TAG, "Turso timeout on attempt $attempt")
                if (attempt == maxAttempts) return TursoResult.Failure(lastError)
                delay(800L)
            } catch (e: IOException) {
                lastError = "Network error (${e.javaClass.simpleName})."
                Log.w(TAG, "Turso IO error on attempt $attempt (${e.javaClass.simpleName})")
                if (attempt == maxAttempts) return TursoResult.Failure(lastError)
                delay(800L)
            } catch (e: Exception) {
                Log.e(TAG, "Unexpected Turso error (${e.javaClass.simpleName})")
                return TursoResult.Failure("Unexpected Turso error (${e.javaClass.simpleName}).")
            }
        }
        return TursoResult.Failure(lastError)
    }

    private fun buildPipelinePayload(statements: List<TursoStatement>): String {
        val requests = JSONArray()
        for (stmt in statements) {
            val argsArray = JSONArray()
            for (arg in stmt.args) {
                val argObj = when (arg) {
                    TursoArg.Null -> JSONObject().put("type", "null")
                    is TursoArg.Text -> JSONObject().put("type", "text").put("value", arg.value)
                    is TursoArg.IntVal -> JSONObject().put("type", "integer").put("value", arg.value.toString())
                    is TursoArg.FloatVal -> JSONObject()
                        .put("type", "float")
                        .put("value", if (arg.value.isFinite()) arg.value else 0.0)
                }
                argsArray.put(argObj)
            }
            val stmtObj = JSONObject().put("sql", stmt.sql)
            if (stmt.args.isNotEmpty()) stmtObj.put("args", argsArray)
            requests.put(JSONObject().put("type", "execute").put("stmt", stmtObj))
        }
        requests.put(JSONObject().put("type", "close"))
        return JSONObject().put("requests", requests).toString()
    }

    private fun parsePipelineResponse(body: String, expectedCount: Int): TursoResult<List<TursoQueryResult>> {
        return try {
            val root = JSONObject(body)
            val results = root.optJSONArray("results")
                ?: return TursoResult.Failure("Unexpected Turso response (missing results).")
            if (results.length() < expectedCount) {
                return TursoResult.Failure("Incomplete Turso pipeline response (${results.length()}/$expectedCount).")
            }

            val parsed = ArrayList<TursoQueryResult>(expectedCount)
            for (i in 0 until expectedCount) {
                val entry = results.optJSONObject(i)
                    ?: return TursoResult.Failure("Malformed Turso result entry at index $i.")
                val type = entry.optString("type", "")
                if (type != "ok") {
                    val errMsg = entry.optJSONObject("error")?.optString("message", "")
                        .orEmpty()
                        .replace(Regex("\\s+"), " ")
                        .trim()
                        .take(160)
                        .ifEmpty { "SQL execution error." }
                    return TursoResult.Failure("Turso SQL error: $errMsg")
                }

                val execResult = entry.optJSONObject("response")?.optJSONObject("result")
                if (execResult == null) {
                    parsed += TursoQueryResult(emptyList(), emptyList(), 0L)
                    continue
                }

                val colsJson = execResult.optJSONArray("cols")
                val columns = ArrayList<String>(colsJson?.length() ?: 0)
                if (colsJson != null) {
                    for (c in 0 until colsJson.length()) {
                        columns += colsJson.optJSONObject(c)?.optString("name", "").orEmpty()
                    }
                }

                val rowsJson = execResult.optJSONArray("rows")
                val rows = ArrayList<Map<String, TursoCell>>(rowsJson?.length() ?: 0)
                if (rowsJson != null) {
                    for (r in 0 until rowsJson.length()) {
                        val rowArr = rowsJson.optJSONArray(r) ?: continue
                        val rowMap = HashMap<String, TursoCell>(columns.size)
                        for (c in columns.indices) {
                            val colName = columns[c]
                            if (colName.isEmpty()) continue
                            val cellObj = rowArr.optJSONObject(c)
                            rowMap[colName] = parseCell(cellObj)
                        }
                        rows += rowMap
                    }
                }

                val affected = execResult.optLong("affected_row_count", 0L)
                parsed += TursoQueryResult(columns = columns, rows = rows, affectedRowCount = affected)
            }
            TursoResult.Success(parsed)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse Turso pipeline response (${e.javaClass.simpleName})")
            TursoResult.Failure("Could not parse Turso response (${e.javaClass.simpleName}).")
        }
    }

    private fun parseCell(cellObj: JSONObject?): TursoCell {
        if (cellObj == null) return TursoCell("null")
        val type = cellObj.optString("type", "null")
        if (type == "null" || cellObj.isNull("value")) {
            return TursoCell("null")
        }
        return when (type) {
            "text", "integer" -> TursoCell(type = type, textValue = cellObj.optString("value", ""))
            "float" -> TursoCell(
                type = "float",
                doubleValue = cellObj.optDouble("value", 0.0),
                textValue = cellObj.optString("value", ""),
            )
            else -> TursoCell(type = type, textValue = cellObj.optString("value", ""))
        }
    }

    private fun sanitizeHttpError(statusCode: Int, body: String): String {
        val apiMsg = try {
            val root = JSONObject(body)
            root.optJSONObject("error")?.optString("message", "").orEmpty()
                .ifBlank { root.optString("message", "") }
        } catch (e: Exception) {
            Log.d(TAG, "Non-JSON Turso HTTP error (${e.javaClass.simpleName})")
            ""
        }
        val clean = apiMsg.replace(Regex("\\s+"), " ").trim().take(140)
        return when {
            statusCode == 401 || statusCode == 403 ->
                if (clean.isNotEmpty()) "HTTP $statusCode (auth rejected): $clean" else "HTTP $statusCode (auth rejected)"
            clean.isNotEmpty() -> "HTTP $statusCode: $clean"
            else -> "HTTP $statusCode"
        }
    }

    private companion object {
        const val TAG = "TursoClient"
    }
}
