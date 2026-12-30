package com.phoesai.waifuagent.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.phoesai.waifuagent.data.db.ActionProposalEntity
import com.phoesai.waifuagent.data.proposals.ProposalStatus
import com.phoesai.waifuagent.data.proposals.effectiveRisk
import com.phoesai.waifuagent.data.proposals.timeLeft
import com.phoesai.waifuagent.data.reminders.ReminderTimes
import com.phoesai.waifuagent.ui.ToolLabels
import com.phoesai.waifuagent.ui.components.ActionProposalCard
import com.phoesai.waifuagent.ui.components.ActionProposalController
import com.phoesai.waifuagent.ui.components.ActionProposalStage
import com.phoesai.waifuagent.ui.components.RiskChip
import com.phoesai.waifuagent.ui.theme.ChipTone
import com.phoesai.waifuagent.ui.theme.GlassPanel
import com.phoesai.waifuagent.ui.theme.GlassTint
import com.phoesai.waifuagent.ui.theme.StatusChip
import com.phoesai.waifuagent.ui.theme.WaifuPalette
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import com.phoesai.waifuagent.ui.theme.WaifuType
import com.phoesai.waifuagent.ui.theme.withBurmeseLineHeight
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

private const val AUDIT_SHORT = 5
private const val AUDIT_LONG = 30
private val AuditTime = DateTimeFormatter.ofPattern("d MMM HH:mm")

/** The stored requests and their real results, newest first. */
@Composable
fun ActionAuditSection(
    proposals: List<ActionProposalEntity>?,
    timezone: String,
    onReview: (ActionProposalEntity) -> Unit,
    onApprove: (ActionProposalEntity) -> Unit,
    onReject: (ActionProposalEntity) -> Unit,
) {
    var showMore by rememberSaveable { mutableStateOf(false) }
    GlassPanel(tint = GlassTint.STEEL, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when {
            proposals == null -> Caption("Loading…")
            proposals.isEmpty() -> {
                Text("No actions yet", style = WaifuType.CardTitle)
                Caption("Everything you run from TOOLS, and every bulk delete, is listed here with its real result.")
            }
            else -> {
                val limit = if (showMore) AUDIT_LONG else AUDIT_SHORT
                proposals.take(limit).forEachIndexed { index, proposal ->
                    if (index > 0) HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                    AuditRow(
                        proposal = proposal,
                        timezone = timezone,
                        onReview = { onReview(proposal) },
                        onApprove = { onApprove(proposal) },
                        onReject = { onReject(proposal) },
                    )
                }
                if (proposals.size > AUDIT_SHORT) {
                    ToolButton(if (showMore) "Show less" else "Show more") { showMore = !showMore }
                }
                if (showMore && proposals.size > AUDIT_LONG) {
                    Caption("Showing the latest $AUDIT_LONG of ${proposals.size}.")
                }
            }
        }
    }
}

@Composable
private fun AuditRow(
    proposal: ActionProposalEntity,
    timezone: String,
    onReview: () -> Unit,
    onApprove: () -> Unit,
    onReject: () -> Unit,
) {
    val risk = proposal.effectiveRisk
    val isLive = proposal.status == ProposalStatus.PENDING.name && !proposal.timeLeft().isZero
    val toolLabel = ToolLabels.labelFor(proposal.toolId)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (isLive && !risk.needsTwoSteps) {
            val controller = remember(proposal.id) {
                ActionProposalController(initialStage = ActionProposalStage.ASK)
            }
            ChipRow {
                StatusChip(text = proposal.status, tone = ChipTone.WARNING)
                RiskChip(risk)
            }
            Text(
                text = "${WaifuPersona.fromId(proposal.personaId).displayName} · ${localTime(proposal.createdAt, timezone)}",
                style = WaifuType.Caption,
                color = WaifuPalette.TextSecondary,
            )
            ActionProposalCard(
                title = proposal.title,
                summary = proposal.description,
                controller = controller,
                toolId = proposal.toolId,
                executeLabel = "APPROVE & EXECUTE",
                cancelLabel = "REJECT",
                onExecute = onApprove,
                onCancel = onReject,
            )
            ButtonRow {
                ToolButton("Review details", onClick = onReview)
            }
        } else {
            Text(
                text = proposal.title,
                style = WaifuType.Body.withBurmeseLineHeight(proposal.title),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            ChipRow {
                StatusChip(
                    text = proposal.status,
                    tone = when (proposal.status) {
                        ProposalStatus.SUCCESS.name -> ChipTone.SUCCESS
                        ProposalStatus.FAILED.name -> ChipTone.ERROR
                        ProposalStatus.REJECTED.name -> ChipTone.NEUTRAL
                        else -> ChipTone.WARNING
                    },
                )
                RiskChip(risk)
            }
            Text(
                text = "$toolLabel · ${WaifuPersona.fromId(proposal.personaId).displayName} · ${localTime(proposal.createdAt, timezone)}",
                style = WaifuType.Caption.withBurmeseLineHeight(toolLabel),
                color = WaifuPalette.TextSecondary,
            )
            proposal.resultMessage?.takeIf { it.isNotBlank() }?.let { result ->
                Text(
                    text = result,
                    style = WaifuType.Caption.withBurmeseLineHeight(result),
                    color = if (proposal.status == ProposalStatus.FAILED.name) WaifuPalette.DangerText else WaifuPalette.TextSecondary,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isLive) {
                ButtonRow {
                    ToolButton("Review", isPrimary = true, onClick = onReview)
                    ToolButton("Reject", onClick = onReject)
                }
            }
        }
    }
}

private fun localTime(isoUtc: String, timezone: String): String {
    return try {
        AuditTime.format(Instant.parse(isoUtc).atZone(ReminderTimes.zoneOf(timezone)))
    } catch (e: DateTimeParseException) {
        isoUtc
    }
}
