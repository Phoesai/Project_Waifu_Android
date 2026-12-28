package com.phoesai.waifuagent.data.safety

/**
 * Compile-time safety gate token inspired by `My_AI_Waifu`'s `ActionPass`.
 *
 * Its constructor is `internal`, so callers outside this module/package cannot forge an
 * [ActionPass]. Tool executors should accept an [ActionPass] parameter instead of raw booleans
 * to guarantee that every mutation passes through [ActionGate.checkAndIssue].
 */
class ActionPass internal constructor(
    val riskLevel: RiskLevel,
    val targetPackage: String?,
    val approvedByUser: Boolean,
    val grantedAtEpochMs: Long,
)

/** Result of evaluating an action against [SafetyPolicy] via [ActionGate]. */
sealed interface ActionPassResult {
    data class Granted(val pass: ActionPass) : ActionPassResult
    data class NeedsApproval(val riskLevel: RiskLevel, val reason: String) : ActionPassResult
    data class Denied(val reason: String) : ActionPassResult
}

/**
 * Single policy enforcement entry point for issuing an [ActionPass].
 * Pure Kotlin — zero Android dependencies (ready to move into `:core`).
 */
object ActionGate {
    fun checkAndIssue(
        policy: SafetyPolicy,
        risk: RiskLevel,
        targetPackage: String? = null,
        appLabel: String? = null,
        userApproved: Boolean = false,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): ActionPassResult {
        // 1. Package blocklist check (fails closed on empty/unknown packages when provided).
        if (targetPackage != null) {
            when (val block = policy.isPackageBlocked(targetPackage, appLabel)) {
                is BlockDecision.Blocked -> return ActionPassResult.Denied(block.reason)
                BlockDecision.Allowed -> Unit
            }
        }

        // 2. Risk-level mode check.
        val mode = policy.modeFor(risk)
        if (mode == PermissionMode.DISABLED) {
            return ActionPassResult.Denied("${risk.name} is disabled in Safety Policy.")
        }

        // 3. P4+ always requires explicit user confirmation; ASK mode requires it too.
        val requiresApproval = risk.alwaysAsks || mode == PermissionMode.ASK
        if (requiresApproval && !userApproved) {
            return ActionPassResult.NeedsApproval(
                riskLevel = risk,
                reason = if (risk.needsTwoSteps) {
                    "${risk.name} requires two-step sovereign confirmation."
                } else {
                    "${risk.name} requires explicit user approval before running."
                },
            )
        }

        return ActionPassResult.Granted(
            ActionPass(
                riskLevel = risk,
                targetPackage = targetPackage,
                approvedByUser = userApproved,
                grantedAtEpochMs = nowEpochMs,
            ),
        )
    }
}
