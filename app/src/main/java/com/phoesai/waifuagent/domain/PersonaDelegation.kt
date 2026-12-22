package com.phoesai.waifuagent.domain

import com.phoesai.waifuagent.ui.theme.WaifuPersona

data class DelegationSuggestion(
    val target: WaifuPersona,
    val reason: String,
)

/**
 * Pure Kotlin persona delegation rules from docs/UNIFIED_WAIFU_SPEC.md §1.
 * Returns null if no specialist switch is warranted or if the active persona already matches.
 */
object PersonaDelegation {
    private val codingKeywords = listOf(
        "code", "coding", "github", "deploy", "debug", "bug", "kotlin", "typescript", "javascript",
        "sql", "database", "room", "gradle", "stacktrace", "stack trace", "exception", "crash",
        "compile", "refactor", "pull request", "pr ", "api endpoint", "regex", "algorithm",
        "ci/cd", "workflow", "compose", "android studio",
    )

    private val strategyKeywords = listOf(
        "security audit", "audit", "planning", "plan", "roadmap", "executive summary",
        "strategy", "strategic", "milestone", "deadline", "project hierarchy", "subtask",
        "risk analysis", "decision log", "architecture review", "prioritize", "brief",
    )

    private val dailyKeywords = listOf(
        "gmail", "email", "inbox", "calendar", "reminder", "alarm", "timer",
        "daily coordination", "schedule", "screenshot", "what's on my screen", "read this image",
    )

    fun suggest(
        prompt: String,
        hasImage: Boolean,
        activePersona: WaifuPersona,
    ): DelegationSuggestion? {
        val normalized = prompt.lowercase()

        val suggested = when {
            hasImage -> DelegationSuggestion(
                target = WaifuPersona.ALICE,
                reason = "Image attached — Alice handles multimodal visual & daily tasks.",
            )
            codingKeywords.any { normalized.contains(it) } -> DelegationSuggestion(
                target = WaifuPersona.ZERO_TWO,
                reason = "Technical/coding topic — Zero Two specializes in code & debugging.",
            )
            strategyKeywords.any { normalized.contains(it) } -> DelegationSuggestion(
                target = WaifuPersona.MIKASA,
                reason = "Planning/strategy topic — Mikasa handles roadmaps & structured briefs.",
            )
            dailyKeywords.any { normalized.contains(it) } -> DelegationSuggestion(
                target = WaifuPersona.ALICE,
                reason = "Daily coordination topic — Alice manages reminders, email & schedules.",
            )
            else -> null
        } ?: return null

        return if (suggested.target == activePersona) null else suggested
    }
}
