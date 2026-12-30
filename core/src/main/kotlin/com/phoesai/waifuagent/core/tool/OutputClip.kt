package com.phoesai.waifuagent.core.tool

/**
 * Truncates [text] to at most [maxChars] UTF-16 code units by preserving the head and tail around
 * a formatted omission marker (pure Kotlin, zero Android dependencies).
 *
 * Guarantees:
 * - Strings with `length <= maxChars` are returned unchanged.
 * - UTF-16 surrogate pairs (emoji and non-BMP characters) are never split across head or tail
 *   boundaries, so no lone high/low surrogate is introduced.
 * - Burmese (Myanmar BMP) code units remain intact.
 */
fun clipHeadTail(
    text: String,
    maxChars: Int,
    headRatio: Double = 0.65,
    markerFormat: (omitted: Int) -> String = { omitted -> "\n...[truncated $omitted chars]...\n" },
): String {
    if (maxChars <= 0) return ""
    if (text.length <= maxChars) return text

    val safeRatio = if (headRatio.isFinite()) headRatio.coerceIn(0.0, 1.0) else 0.65
    val estimatedMarker = markerFormat(text.length - maxChars)
    if (estimatedMarker.length >= maxChars) {
        return text.substring(0, adjustHeadEnd(text, maxChars))
    }

    var available = maxChars - estimatedMarker.length
    var headEnd = adjustHeadEnd(text, (available * safeRatio).toInt().coerceIn(0, available))
    var tailLen = (available - headEnd).coerceIn(0, available)
    var tailStart = adjustTailStart(text, text.length - tailLen)

    if (headEnd >= tailStart) {
        return text
    }

    var omitted = tailStart - headEnd
    var marker = markerFormat(omitted)

    // Guard against the formatted omission count growing by a digit relative to the estimate.
    var overflow = headEnd + marker.length + (text.length - tailStart) - maxChars
    while (overflow > 0 && (headEnd > 0 || tailStart < text.length)) {
        if (headEnd >= text.length - tailStart && headEnd > 0) {
            headEnd = adjustHeadEnd(text, headEnd - 1)
        } else if (tailStart < text.length) {
            tailStart = adjustTailStart(text, tailStart + 1)
        } else {
            break
        }
        omitted = (tailStart - headEnd).coerceAtLeast(0)
        marker = markerFormat(omitted)
        overflow = headEnd + marker.length + (text.length - tailStart) - maxChars
    }

    if (marker.length >= maxChars) {
        return text.substring(0, adjustHeadEnd(text, maxChars))
    }

    return buildString(headEnd + marker.length + (text.length - tailStart)) {
        append(text, 0, headEnd)
        append(marker)
        append(text, tailStart, text.length)
    }
}

private fun adjustHeadEnd(text: String, proposedEnd: Int): Int {
    val end = proposedEnd.coerceIn(0, text.length)
    return if (end in 1 until text.length &&
        text[end - 1].isHighSurrogate() &&
        text[end].isLowSurrogate()
    ) {
        end - 1
    } else {
        end
    }
}

private fun adjustTailStart(text: String, proposedStart: Int): Int {
    val start = proposedStart.coerceIn(0, text.length)
    return if (start in 1 until text.length &&
        text[start - 1].isHighSurrogate() &&
        text[start].isLowSurrogate()
    ) {
        start + 1
    } else {
        start
    }
}
