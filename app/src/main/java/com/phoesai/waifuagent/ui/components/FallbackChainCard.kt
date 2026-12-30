package com.phoesai.waifuagent.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.phoesai.waifuagent.data.ai.AiProvider
import com.phoesai.waifuagent.data.ai.AttemptSummary
import com.phoesai.waifuagent.ui.sanitizeDiagnosticDetail
import com.phoesai.waifuagent.ui.theme.ChipTone
import com.phoesai.waifuagent.ui.theme.GlassPanel
import com.phoesai.waifuagent.ui.theme.GlassTint
import com.phoesai.waifuagent.ui.theme.LocalWaifuColors
import com.phoesai.waifuagent.ui.theme.StatusChip
import com.phoesai.waifuagent.ui.theme.WaifuPalette
import com.phoesai.waifuagent.ui.theme.WaifuThemeTokens
import com.phoesai.waifuagent.ui.theme.WaifuType
import com.phoesai.waifuagent.ui.theme.withWaifuBurmeseTypography
import java.util.Locale

/** Honest status for one step in the `GEMINI -> GROQ -> OPENROUTER :free` fallback chain. */
enum class FallbackAttemptStatus {
    SUCCEEDED,
    FAILED,
    SKIPPED,
    NOT_ATTEMPTED,
}

/**
 * Pure-Kotlin display row for a single provider in [FallbackChainCard].
 *
 * [latencyMs] stays `null` unless the caller supplies real measured latency; it is never
 * estimated or simulated. [reason] is always sanitized through [sanitizeFallbackReason].
 */
data class FallbackAttemptRow(
    val provider: AiProvider,
    val providerName: String,
    val model: String,
    val status: FallbackAttemptStatus,
    val latencyMs: Long? = null,
    val reason: String? = null,
)

/** Pure-Kotlin summary model mapped from real [AttemptSummary] entries emitted by `AiRouter`. */
data class FallbackChainSummary(
    val rows: List<FallbackAttemptRow>,
    val activeProvider: AiProvider? = null,
    val usedFallback: Boolean = false,
    val allFailed: Boolean = false,
    val hasAnyAttempt: Boolean = false,
)

/**
 * Redacts token/API-key-like substrings and truncates error/skip reasons for safe UI display.
 * Reuses [sanitizeDiagnosticDetail] so redaction rules stay consistent across diagnostics UI.
 */
fun sanitizeFallbackReason(raw: String?, maxLength: Int = 140): String? {
    if (raw.isNullOrBlank()) return null
    return sanitizeDiagnosticDetail(raw, maxLength = maxLength).takeIf { it.isNotEmpty() }
}

/**
 * Formats real measured latency in milliseconds, or returns `null` when absent or negative.
 * Never invents placeholder durations such as `"0 ms"` or `"—"`.
 */
fun formatFallbackLatency(latencyMs: Long?): String? {
    if (latencyMs == null || latencyMs < 0L) return null
    return if (latencyMs < 1_000L) {
        "$latencyMs ms"
    } else {
        "${String.format(Locale.US, "%.1f", latencyMs / 1000.0)} s"
    }
}

fun formatFallbackStatusLabel(status: FallbackAttemptStatus): String = when (status) {
    FallbackAttemptStatus.SUCCEEDED -> "SUCCEEDED"
    FallbackAttemptStatus.FAILED -> "FAILED"
    FallbackAttemptStatus.SKIPPED -> "SKIPPED"
    FallbackAttemptStatus.NOT_ATTEMPTED -> "NOT ATTEMPTED"
}

/**
 * Maps real [AttemptSummary] entries from `AiRouter` onto the strict
 * [AiProvider.FALLBACK_ORDER] chain (`GEMINI -> GROQ -> OPENROUTER :free`).
 *
 * Note: `AttemptSummary` currently carries `provider`, `model`, and `detail` (no latency field),
 * so [FallbackAttemptRow.latencyMs] remains `null` unless the caller explicitly passes real
 * measurements via [latencyMsByProvider].
 */
fun resolveFallbackChain(
    attempts: List<AttemptSummary>,
    succeededProvider: AiProvider? = null,
    succeededModel: String? = null,
    latencyMsByProvider: Map<AiProvider, Long> = emptyMap(),
): FallbackChainSummary {
    val attemptsByProvider = attempts.associateBy { it.provider }

    val rows = AiProvider.FALLBACK_ORDER.map { provider ->
        val attempt = attemptsByProvider[provider]
        val realLatency = latencyMsByProvider[provider]?.takeIf { it >= 0L }

        when {
            provider == succeededProvider -> FallbackAttemptRow(
                provider = provider,
                providerName = provider.displayName,
                model = succeededModel?.trim().takeUnless { it.isNullOrEmpty() }
                    ?: attempt?.model
                    ?: provider.defaultModel,
                status = FallbackAttemptStatus.SUCCEEDED,
                latencyMs = realLatency,
                reason = null,
            )
            attempt != null -> {
                val isSkipped = attempt.detail.trimStart().startsWith("Skipped", ignoreCase = true)
                FallbackAttemptRow(
                    provider = provider,
                    providerName = provider.displayName,
                    model = attempt.model,
                    status = if (isSkipped) FallbackAttemptStatus.SKIPPED else FallbackAttemptStatus.FAILED,
                    latencyMs = realLatency,
                    reason = sanitizeFallbackReason(attempt.detail),
                )
            }
            else -> FallbackAttemptRow(
                provider = provider,
                providerName = provider.displayName,
                model = provider.defaultModel,
                status = FallbackAttemptStatus.NOT_ATTEMPTED,
                latencyMs = null,
                reason = null,
            )
        }
    }

    val usedFallback = succeededProvider != null &&
        rows.any { it.status == FallbackAttemptStatus.FAILED || it.status == FallbackAttemptStatus.SKIPPED }
    val allFailed = succeededProvider == null &&
        attempts.isNotEmpty() &&
        rows.none { it.status == FallbackAttemptStatus.SUCCEEDED } &&
        rows.any { it.status == FallbackAttemptStatus.FAILED }
    val hasAnyAttempt = attempts.isNotEmpty() || succeededProvider != null

    return FallbackChainSummary(
        rows = rows,
        activeProvider = succeededProvider,
        usedFallback = usedFallback,
        allFailed = allFailed,
        hasAnyAttempt = hasAnyAttempt,
    )
}

/**
 * Convenience overload that maps raw [AttemptSummary] entries from `AiRouter` before rendering.
 */
@Composable
fun FallbackChainCard(
    attempts: List<AttemptSummary>,
    succeededProvider: AiProvider? = null,
    succeededModel: String? = null,
    latencyMsByProvider: Map<AiProvider, Long> = emptyMap(),
    modifier: Modifier = Modifier,
    title: String = "Fallback Chain",
) {
    val chain = remember(attempts, succeededProvider, succeededModel, latencyMsByProvider) {
        resolveFallbackChain(
            attempts = attempts,
            succeededProvider = succeededProvider,
            succeededModel = succeededModel,
            latencyMsByProvider = latencyMsByProvider,
        )
    }
    FallbackChainCard(
        chain = chain,
        modifier = modifier,
        title = title,
    )
}

/**
 * Honest visual card for the `GEMINI -> GROQ -> OPENROUTER :free` provider fallback chain.
 * Displays actual provider/model, status, optional measured latency (omitted when absent),
 * and sanitized short error/skip reasons.
 */
@Composable
fun FallbackChainCard(
    chain: FallbackChainSummary,
    modifier: Modifier = Modifier,
    title: String = "Fallback Chain",
) {
    val colors = LocalWaifuColors.current
    val cardTint = when {
        chain.allFailed -> GlassTint.CRIMSON
        chain.usedFallback -> GlassTint.GOLD
        chain.activeProvider != null -> null
        else -> GlassTint.STEEL
    }
    val (badgeLabel, badgeTone) = when {
        chain.allFailed -> "ALL FAILED" to ChipTone.ERROR
        chain.usedFallback -> "FALLBACK USED" to ChipTone.WARNING
        chain.activeProvider != null -> "PRIMARY OK" to ChipTone.SUCCESS
        chain.hasAnyAttempt -> "NO REPLY" to ChipTone.WARNING
        else -> "NO ATTEMPTS" to ChipTone.NEUTRAL
    }

    GlassPanel(
        modifier = modifier,
        tint = cardTint,
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = WaifuType.CardTitle,
                color = colors.chipText,
                modifier = Modifier.weight(1f),
            )
            StatusChip(text = badgeLabel, tone = badgeTone)
        }

        Text(
            text = "GEMINI → GROQ → OPENROUTER :free",
            style = WaifuType.HudLabel,
            color = WaifuThemeTokens.InkMuted,
        )

        if (!chain.hasAnyAttempt) {
            Text(
                text = "No provider attempts recorded for this request.",
                style = WaifuType.Caption,
                color = WaifuPalette.TextSecondary,
            )
        }

        chain.rows.forEachIndexed { index, row ->
            if (index > 0) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            }
            FallbackAttemptRowItem(row = row)
        }
    }
}

@Composable
private fun FallbackAttemptRowItem(row: FallbackAttemptRow) {
    val (dotColor, chipTone) = when (row.status) {
        FallbackAttemptStatus.SUCCEEDED -> WaifuThemeTokens.Success to ChipTone.SUCCESS
        FallbackAttemptStatus.FAILED -> WaifuThemeTokens.Danger to ChipTone.ERROR
        FallbackAttemptStatus.SKIPPED -> WaifuThemeTokens.Warning to ChipTone.WARNING
        FallbackAttemptStatus.NOT_ATTEMPTED -> WaifuThemeTokens.InkMuted to ChipTone.NEUTRAL
    }
    val latencyLabel = formatFallbackLatency(row.latencyMs)

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.providerName,
                    style = WaifuType.Body,
                    color = if (row.status == FallbackAttemptStatus.NOT_ATTEMPTED) {
                        WaifuPalette.TextSecondary
                    } else {
                        WaifuPalette.TextPrimary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = row.model,
                    style = WaifuType.Caption.copy(fontFamily = FontFamily.Monospace),
                    color = WaifuThemeTokens.InkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (latencyLabel != null) {
                Text(
                    text = latencyLabel,
                    style = WaifuType.HudLabel,
                    color = WaifuThemeTokens.InkSecondary,
                )
            }
            StatusChip(
                text = formatFallbackStatusLabel(row.status),
                tone = chipTone,
            )
        }

        row.reason?.let { reason ->
            Text(
                text = reason,
                style = WaifuType.Caption.withWaifuBurmeseTypography(reason),
                color = if (row.status == FallbackAttemptStatus.FAILED) {
                    WaifuPalette.DangerText
                } else {
                    WaifuThemeTokens.Warning
                },
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
