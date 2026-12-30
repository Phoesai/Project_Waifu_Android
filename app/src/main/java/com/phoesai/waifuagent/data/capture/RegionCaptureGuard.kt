package com.phoesai.waifuagent.data.capture

import com.phoesai.waifuagent.core.safety.BlockDecision
import com.phoesai.waifuagent.core.safety.SafetyPolicy

/**
 * Pure Kotlin contract for an explicit, single-shot user-triggered region capture.
 * Ported from `Phoesai/My_AI_Waifu`'s `RegionCapture.kt` design while keeping
 * `Project_Waifu_Android`'s strict fail-closed `SafetyPolicy` (`SYSTEM_PACKAGES`,
 * banking/wallet blocklist, and `FLAG_SECURE` / mostly-black frame guard).
 */
data class CaptureRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val isValid: Boolean get() = width >= MIN_DIMENSION_PX && height >= MIN_DIMENSION_PX

    companion object {
        const val MIN_DIMENSION_PX = 24
    }
}

sealed interface RegionCaptureDecision {
    /** Safe to proceed with the single-shot region capture UI. */
    data object Allowed : RegionCaptureDecision

    /** Blocked by `SafetyPolicy` (protected app, banking/wallet, own package, or unknown package). */
    data class BlockedByPolicy(val reason: String) : RegionCaptureDecision

    /** Target window is secure (`FLAG_SECURE`) or frame came back mostly black. */
    data object BlockedSecureContent : RegionCaptureDecision

    /** Selected region is smaller than [CaptureRect.MIN_DIMENSION_PX]. */
    data object InvalidRegion : RegionCaptureDecision
}

/**
 * Evaluates whether a single-shot region capture is permitted before saving or attaching
 * any image/text output. Always fails closed.
 */
object RegionCaptureGuard {
    fun evaluate(
        policy: SafetyPolicy,
        foregroundPackage: String?,
        appLabel: String? = null,
        isSecureWindow: Boolean = false,
        isMostlyBlackFrame: Boolean = false,
        region: CaptureRect? = null,
    ): RegionCaptureDecision {
        if (isSecureWindow || isMostlyBlackFrame) {
            return RegionCaptureDecision.BlockedSecureContent
        }

        when (val decision = policy.isPackageBlocked(foregroundPackage, appLabel)) {
            is BlockDecision.Blocked -> return RegionCaptureDecision.BlockedByPolicy(decision.reason)
            BlockDecision.Allowed -> Unit
        }

        if (region != null && !region.isValid) {
            return RegionCaptureDecision.InvalidRegion
        }

        return RegionCaptureDecision.Allowed
    }
}
