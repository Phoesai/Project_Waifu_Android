package com.phoesai.waifuagent.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.phoesai.waifuagent.ui.theme.WaifuPalette

/**
 * Pure Kotlin helper that stabilizes incomplete Markdown while tokens are still streaming in,
 * preventing broken formatting or unclosed code blocks without stripping or altering valid content.
 *
 * Rules applied when [isStreaming] is `true`:
 * - Tracks fenced code blocks opened by 3+ backticks (`` ``` ``) or 3+ tildes (`~~~`), including
 *   optional language info strings (e.g., `` ```kotlin ``).
 * - If a code fence remains unclosed at the end of [raw], appends a matching closing fence on a
 *   new line (avoiding duplicate newlines when [raw] already ends with `\n`).
 * - Outside code fences, if the trailing line contains an unclosed inline backtick span with
 *   content after the opening delimiter, appends the matching closing backticks. Lone trailing
 *   backticks with no following content are left untouched.
 * - Leaves complete Markdown, already-closed fences, and all Burmese Unicode characters untouched.
 *
 * When [isStreaming] is `false`, returns [raw] verbatim.
 */
fun stabilizeStreamingMarkdown(raw: String, isStreaming: Boolean = true): String {
    if (!isStreaming || raw.isEmpty()) return raw

    val lines = raw.split('\n')
    var activeFenceChar: Char? = null
    var activeFenceLen = 0
    var lastLineWasFence = false

    for (rawLine in lines) {
        val line = rawLine.removeSuffix("\r")
        val trimmed = line.trimStart()
        if (activeFenceChar == null) {
            val marker = parseFenceMarker(trimmed)
            if (marker != null) {
                val info = trimmed.substring(marker.second)
                // Backtick fence info strings cannot contain backticks (CommonMark §4.5).
                if (marker.first != '`' || !info.contains('`')) {
                    activeFenceChar = marker.first
                    activeFenceLen = marker.second
                    lastLineWasFence = true
                    continue
                }
            }
            lastLineWasFence = false
        } else {
            if (isClosingFence(trimmed, activeFenceChar, activeFenceLen)) {
                activeFenceChar = null
                activeFenceLen = 0
                lastLineWasFence = true
            } else {
                lastLineWasFence = false
            }
        }
    }

    if (activeFenceChar != null) {
        val closingFence = activeFenceChar.toString().repeat(activeFenceLen)
        return if (raw.endsWith('\n')) {
            raw + closingFence
        } else {
            "$raw\n$closingFence"
        }
    }

    if (!lastLineWasFence) {
        val trailingLine = lines.last().removeSuffix("\r")
        val unclosedBacktickLen = findUnclosedInlineBacktickLen(trailingLine)
        if (unclosedBacktickLen > 0) {
            return raw + "`".repeat(unclosedBacktickLen)
        }
    }

    return raw
}

private fun parseFenceMarker(trimmed: String): Pair<Char, Int>? {
    if (trimmed.isEmpty()) return null
    val ch = trimmed[0]
    if (ch != '`' && ch != '~') return null
    var count = 0
    while (count < trimmed.length && trimmed[count] == ch) count++
    return if (count >= 3) ch to count else null
}

private fun isClosingFence(trimmed: String, fenceChar: Char, minLen: Int): Boolean {
    var count = 0
    while (count < trimmed.length && trimmed[count] == fenceChar) count++
    return count >= minLen && trimmed.substring(count).isBlank()
}

private fun findUnclosedInlineBacktickLen(line: String): Int {
    var i = 0
    while (i < line.length) {
        if (line[i] == '`') {
            val runStart = i
            while (i < line.length && line[i] == '`') i++
            val runLen = i - runStart
            var closed = false
            var j = i
            while (j < line.length) {
                if (line[j] == '`') {
                    val matchStart = j
                    while (j < line.length && line[j] == '`') j++
                    if (j - matchStart == runLen) {
                        i = j
                        closed = true
                        break
                    }
                } else {
                    j++
                }
            }
            if (!closed) {
                return if (runStart + runLen < line.length) runLen else 0
            }
        } else {
            i++
        }
    }
    return 0
}

/**
 * Streaming-safe wrapper around [MarkdownText].
 *
 * When [isStreaming] is `true`, stabilizes incomplete fenced code blocks and trailing inline code
 * spans via [stabilizeStreamingMarkdown] before delegating to [MarkdownText]. When `false`,
 * renders [markdown] verbatim.
 *
 * Burmese Unicode characters and automatic Myanmar line-height expansion are preserved through
 * [MarkdownText].
 */
@Composable
fun StreamingMarkdown(
    markdown: String,
    isStreaming: Boolean = true,
    modifier: Modifier = Modifier,
    baseColor: Color = WaifuPalette.TextPrimary,
) {
    val displayMarkdown = remember(markdown, isStreaming) {
        if (isStreaming) stabilizeStreamingMarkdown(markdown, isStreaming = true) else markdown
    }
    MarkdownText(
        markdown = displayMarkdown,
        modifier = modifier,
        baseColor = baseColor,
    )
}
