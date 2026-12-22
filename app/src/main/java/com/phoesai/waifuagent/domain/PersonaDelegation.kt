package com.phoesai.waifuagent.domain

import com.phoesai.waifuagent.ui.theme.WaifuPersona

data class DelegationSuggestion(
    val target: WaifuPersona,
    val reason: String,
)

/**
 * Pure Kotlin persona delegation rules from docs/UNIFIED_WAIFU_SPEC.md §1.
 * Uses ASCII word-boundary matching so ordinary words like "explain", "unicode", "decode",
 * "audition", "briefly", or "apr" do not falsely trigger a specialist switch.
 * Returns null if no specialist switch is warranted or if the active persona already matches.
 */
object PersonaDelegation {
    private val codingPatterns = compileBoundaryPatterns(
        "code", "codes", "coding", "github", "deploy", "deploying", "deployment",
        "debug", "debugging", "bug", "bugs", "kotlin", "typescript", "javascript",
        "sql", "database", "room", "gradle", "stacktrace", "stack trace", "exception",
        "crash", "crashes", "compile", "compiling", "refactor", "refactoring",
        "pull request", "pr", "api endpoint", "regex", "algorithm", "algorithms",
        "ci/cd", "workflow", "compose", "android studio",
    )

    private val strategyPatterns = compileBoundaryPatterns(
        "security audit", "audit", "audits", "planning", "plan", "plans",
        "roadmap", "roadmaps", "executive summary", "strategy", "strategic",
        "milestone", "milestones", "deadline", "deadlines", "project hierarchy",
        "subtask", "subtasks", "risk analysis", "decision log", "architecture review",
        "prioritize", "prioritise", "brief", "briefs",
    )

    private val dailyPatterns = compileBoundaryPatterns(
        "gmail", "email", "emails", "inbox", "calendar", "reminder", "reminders",
        "alarm", "alarms", "timer", "timers", "daily coordination", "schedule",
        "schedules", "screenshot", "screenshots", "what's on my screen", "read this image",
    )

    fun suggest(
        prompt: String,
        hasImage: Boolean,
        activePersona: WaifuPersona,
    ): DelegationSuggestion? {
        val suggested = when {
            hasImage -> DelegationSuggestion(
                target = WaifuPersona.ALICE,
                reason = "Image attached — Alice handles multimodal visual & daily tasks.",
            )
            codingPatterns.any { it.containsMatchIn(prompt) } -> DelegationSuggestion(
                target = WaifuPersona.ZERO_TWO,
                reason = "Technical/coding topic — Zero Two specializes in code & debugging.",
            )
            strategyPatterns.any { it.containsMatchIn(prompt) } -> DelegationSuggestion(
                target = WaifuPersona.MIKASA,
                reason = "Planning/strategy topic — Mikasa handles roadmaps & structured briefs.",
            )
            dailyPatterns.any { it.containsMatchIn(prompt) } -> DelegationSuggestion(
                target = WaifuPersona.ALICE,
                reason = "Daily coordination topic — Alice manages reminders, email & schedules.",
            )
            else -> null
        } ?: return null

        return if (suggested.target == activePersona) null else suggested
    }

    private fun compileBoundaryPatterns(vararg terms: String): List<Regex> =
        terms.map { term ->
            val escaped = Regex.escape(term.trim())
            Regex("(?<![A-Za-z0-9_])$escaped(?![A-Za-z0-9_])", RegexOption.IGNORE_CASE)
        }
}
