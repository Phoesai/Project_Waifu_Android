package com.phoesai.waifuagent.data.memory

data class ExtractedMemoryCandidate(
    val level: Int,
    val title: String,
    val content: String,
    val tags: List<String> = listOf("auto"),
    val importance: Int = 6,
)

/**
 * Deterministic, local-only memory cue extractor (zero extra LLM API calls).
 * Never emits level 0 invariants.
 */
object MemoryExtractor {
    private val RULES: List<Pair<Regex, (MatchResult) -> ExtractedMemoryCandidate?>> = listOf(
        // Preference cues -> L4
        Regex("""(?i)\b(?:i prefer|my favorite|my favourite)\s+(.{3,200})""") to { m ->
            val value = m.groupValues[1].trim().trimEnd('.', '!', '?')
            if (value.isBlank()) null
            else ExtractedMemoryCandidate(
                level = 4,
                title = "Preference: ${value.take(40)}",
                content = m.value.trim(),
                importance = 7,
            )
        },
        Regex("""(?i)\bcall me\s+(.{2,60})""") to { m ->
            val value = m.groupValues[1].trim().trimEnd('.', '!', '?')
            if (value.isBlank()) null
            else ExtractedMemoryCandidate(
                level = 4,
                title = "Preferred Name: ${value.take(40)}",
                content = "User asked to be called: $value",
                importance = 8,
            )
        },
        // Explicit English remember cues -> L3 Semantic
        Regex("""(?i)\bremember(?:\s+that)?\s*[:\-]?\s+(.{4,240})""") to { m ->
            val value = m.groupValues[1].trim().trimEnd('.', '!', '?')
            if (value.isBlank()) null
            else ExtractedMemoryCandidate(
                level = 3,
                title = value.take(48),
                content = value,
                importance = 7,
            )
        },
        // Burmese cues -> L3 Semantic
        Regex("""(.{2,200})\s*(?:မှတ်ထား|မှတ်ပေး|မမေ့နဲ့)""") to { m ->
            val value = m.groupValues[1].trim()
            if (value.isBlank()) null
            else ExtractedMemoryCandidate(
                level = 3,
                title = value.take(48),
                content = value,
                importance = 7,
            )
        },
        Regex("""(?:မှတ်ထား|မှတ်ပေး|မမေ့နဲ့)\s*[:\-]?\s*(.{2,200})""") to { m ->
            val value = m.groupValues[1].trim()
            if (value.isBlank()) null
            else ExtractedMemoryCandidate(
                level = 3,
                title = value.take(48),
                content = value,
                importance = 7,
            )
        },
    )

    fun extract(userText: String): ExtractedMemoryCandidate? {
        val clean = userText.trim()
        if (clean.length < 4) return null
        for ((regex, builder) in RULES) {
            val match = regex.find(clean) ?: continue
            val candidate = builder(match) ?: continue
            // Hard safety invariant: extractor can never emit L0.
            if (candidate.level in 1..7) return candidate
        }
        return null
    }
}
