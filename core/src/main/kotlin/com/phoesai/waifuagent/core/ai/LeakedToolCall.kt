package com.phoesai.waifuagent.core.ai

/**
 * Result returned by [detectLeakedToolCall] when unparsed tool-call markup is found in plain
 * assistant text alongside a known tool name.
 */
data class LeakedToolCallMatch(
    val marker: String,
    val toolName: String?,
)

private val LEAKED_TOOL_CALL_MARKERS: List<String> = listOf(
    "<tool_call>",
    "<tool_calls>",
    "[TOOL_CALLS]",
    "<function=",
    "<|python_tag|>",
    "<invoke name=",
    "<function_call>",
    "<|tool_call|>",
)

/**
 * Detects unparsed tool-call markup leaked into plain assistant [text] when paired with one of
 * [knownToolNames] using whole-word / identifier boundary matching (pure Kotlin, zero Android
 * dependencies).
 *
 * Returns `null` when [text] is blank, [knownToolNames] is empty, no known marker is present, or
 * no known tool name appears as a whole identifier at or after the marker.
 */
fun detectLeakedToolCall(
    text: String,
    knownToolNames: Collection<String>,
): LeakedToolCallMatch? {
    if (text.isBlank() || knownToolNames.isEmpty()) return null

    val normalizedTools = knownToolNames
        .mapNotNull { raw -> raw.trim().takeIf { it.isNotEmpty() } }
        .distinct()
    if (normalizedTools.isEmpty()) return null

    var earliestMarkerIndex = Int.MAX_VALUE
    var matchedMarker: String? = null
    for (marker in LEAKED_TOOL_CALL_MARKERS) {
        val index = text.indexOf(marker, ignoreCase = true)
        if (index >= 0 && index < earliestMarkerIndex) {
            earliestMarkerIndex = index
            matchedMarker = marker
        }
    }

    val marker = matchedMarker ?: return null
    val candidateSlice = text.substring(earliestMarkerIndex)

    for (toolName in normalizedTools) {
        val pattern = Regex(
            "(?<![A-Za-z0-9_])${Regex.escape(toolName)}(?![A-Za-z0-9_])",
            RegexOption.IGNORE_CASE,
        )
        if (pattern.containsMatchIn(candidateSlice)) {
            return LeakedToolCallMatch(marker = marker, toolName = toolName)
        }
    }

    return null
}
