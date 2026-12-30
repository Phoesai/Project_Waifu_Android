package com.phoesai.waifuagent.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoesai.waifuagent.ui.ToolLabels
import com.phoesai.waifuagent.ui.theme.withWaifuBurmeseTypography
import java.util.concurrent.atomic.AtomicBoolean

/** Stepper stages for action proposals. */
enum class ActionProposalStage(val stepIndex: Int, val label: String) {
    READ(0, "READ"),
    SUGGEST(1, "SUGGEST"),
    ASK(2, "ASK"),
    EXECUTE(3, "EXECUTE"),
}

/**
 * Thread-safe single-flight state guard for [ActionProposalCard].
 *
 * - Cancel guard: once cancelled, [tryExecute] always returns false.
 * - Double-execution guard: [executionLock] uses [AtomicBoolean.compareAndSet] so rapid taps
 *   or concurrent coroutine calls cannot execute the same action twice.
 */
@Stable
class ActionProposalController(
    initialStage: ActionProposalStage = ActionProposalStage.ASK,
) {
    private val executionLock = AtomicBoolean(false)

    var stage by mutableStateOf(initialStage)
        private set
    var isExecuting by mutableStateOf(false)
        private set
    var isCancelled by mutableStateOf(false)
        private set
    var isCompleted by mutableStateOf(false)
        private set
    var errorMessage by mutableStateOf<String?>(null)
        private set

    fun canExecute(): Boolean =
        stage == ActionProposalStage.ASK &&
            !executionLock.get() &&
            !isExecuting &&
            !isCancelled &&
            !isCompleted

    fun canCancel(): Boolean =
        !executionLock.get() &&
            !isExecuting &&
            !isCancelled &&
            !isCompleted

    /**
     * Attempts to enter the EXECUTE stage strictly once.
     * Returns `true` only for the winning caller; subsequent or post-cancel calls return `false`.
     */
    fun tryExecute(block: () -> Unit): Boolean {
        if (stage != ActionProposalStage.ASK || isCancelled || isCompleted) return false
        if (!executionLock.compareAndSet(false, true)) return false

        isExecuting = true
        stage = ActionProposalStage.EXECUTE
        errorMessage = null
        return try {
            block()
            isCompleted = true
            true
        } catch (e: Exception) {
            errorMessage = e.message ?: "Execution failed"
            stage = ActionProposalStage.ASK
            executionLock.set(false)
            false
        } finally {
            isExecuting = false
        }
    }

    /** Cancels the proposal cleanly without triggering execution. */
    fun cancel() {
        if (!executionLock.compareAndSet(false, true)) return
        if (isCompleted || isCancelled) return
        isCancelled = true
        errorMessage = null
    }
}

/**
 * Clean Compose Action Proposal stepper card (`READ -> SUGGEST -> ASK -> EXECUTE`).
 * Uses [MaterialTheme.colorScheme] by default with optional custom color overrides.
 */
@Composable
fun ActionProposalCard(
    title: String,
    summary: String,
    controller: ActionProposalController,
    onExecute: () -> Unit,
    onCancel: () -> Unit = {},
    modifier: Modifier = Modifier,
    toolId: String? = null,
    preferBurmese: Boolean = false,
    executeLabel: String = "EXECUTE",
    cancelLabel: String = "CANCEL",
    reduceMotion: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    highlightColor: Color = MaterialTheme.colorScheme.tertiary,
    dangerColor: Color = MaterialTheme.colorScheme.error,
    successColor: Color = Color(0xFF10B981),
    surfaceColor: Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
) {
    val cardShape = RoundedCornerShape(16.dp)
    val borderColor = when {
        controller.isCancelled -> dangerColor.copy(alpha = 0.55f)
        controller.isCompleted -> successColor.copy(alpha = 0.65f)
        else -> accentColor.copy(alpha = 0.45f)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(surfaceColor)
            .border(1.dp, borderColor, cardShape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Stepper header: READ -> SUGGEST -> ASK -> EXECUTE
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            ActionProposalStage.entries.forEachIndexed { idx, step ->
                val isReached = !controller.isCancelled && step.stepIndex <= controller.stage.stepIndex
                val isCurrent = !controller.isCancelled && step == controller.stage
                val chipColor by animateColorAsState(
                    targetValue = when {
                        controller.isCancelled -> MaterialTheme.colorScheme.outline
                        controller.isCompleted && step == ActionProposalStage.EXECUTE -> successColor
                        isCurrent -> highlightColor
                        isReached -> accentColor
                        else -> MaterialTheme.colorScheme.outlineVariant
                    },
                    animationSpec = if (reduceMotion) snap() else tween(180),
                    label = "proposal_step_color",
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(chipColor),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = step.label,
                        color = if (isReached) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        fontSize = 10.sp,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                        fontFamily = FontFamily.Monospace,
                    )
                }

                if (idx < ActionProposalStage.entries.lastIndex) {
                    Text(
                        text = "→",
                        color = MaterialTheme.colorScheme.outline,
                        fontSize = 10.sp,
                    )
                }
            }
        }

        // Proposal content
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            toolId?.takeIf { it.isNotBlank() }?.let { id ->
                val toolLabel = ToolLabels.labelFor(id, preferBurmese)
                val isBurmeseToolLabel = BurmeseTypography.containsBurmese(toolLabel)
                Text(
                    text = toolLabel,
                    color = accentColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    fontFamily = if (isBurmeseToolLabel) {
                        BurmeseTypography.preferredMyanmarFontFamily
                    } else {
                        FontFamily.Monospace
                    },
                    lineHeight = if (isBurmeseToolLabel) 20.sp else 16.sp,
                )
            }
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = if (BurmeseTypography.containsBurmese(title)) 24.sp else 20.sp,
            )
            Text(
                text = summary,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                lineHeight = if (BurmeseTypography.containsBurmese(summary)) 22.sp else 18.sp,
            )
        }

        controller.errorMessage?.let { err ->
            Text(
                text = err,
                color = dangerColor,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
            )
        }

        // Status / Single-flight action buttons
        when {
            controller.isCancelled -> {
                ProposalStatusPill(label = "CANCELLED", color = dangerColor)
            }
            controller.isCompleted -> {
                ProposalStatusPill(label = "COMPLETED", color = successColor)
            }
            controller.isExecuting -> {
                ProposalStatusPill(label = "EXECUTING...", color = highlightColor)
            }
            else -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                            .clickable(enabled = controller.canCancel()) {
                                controller.cancel()
                                onCancel()
                            }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = cancelLabel,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (controller.canExecute()) accentColor
                                else MaterialTheme.colorScheme.surfaceVariant,
                            )
                            .clickable(enabled = controller.canExecute()) {
                                controller.tryExecute(onExecute)
                            }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = executeLabel,
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProposalStatusPill(label: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.65f), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
        )
    }
}
