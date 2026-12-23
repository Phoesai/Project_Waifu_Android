package com.phoesai.waifuagent.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.phoesai.waifuagent.data.db.ActionProposalEntity
import com.phoesai.waifuagent.data.proposals.effectiveRisk
import com.phoesai.waifuagent.data.proposals.timeLeft
import com.phoesai.waifuagent.data.safety.RiskLevel
import com.phoesai.waifuagent.data.tools.ToolPayload
import com.phoesai.waifuagent.ui.theme.ChipTone
import com.phoesai.waifuagent.ui.theme.GlassPanel
import com.phoesai.waifuagent.ui.theme.GlassTint
import com.phoesai.waifuagent.ui.theme.GlassTokens
import com.phoesai.waifuagent.ui.theme.LocalWaifuColors
import com.phoesai.waifuagent.ui.theme.MinTouchTarget
import com.phoesai.waifuagent.ui.theme.StatusChip
import com.phoesai.waifuagent.ui.theme.WaifuPalette
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import com.phoesai.waifuagent.ui.theme.WaifuType
import com.phoesai.waifuagent.ui.theme.withBurmeseLineHeight
import kotlinx.coroutines.delay

/** Long enough that a double tap on step 1 cannot also confirm step 2. */
private const val STEP_TWO_DELAY_MS = 1_000L

val RiskLevel.label: String get() = name.replace('_', ' ')

@Composable
fun RiskChip(risk: RiskLevel, modifier: Modifier = Modifier) {
    val tone = when (risk) {
        RiskLevel.P0_READ, RiskLevel.P1_SAFE_WRITE -> ChipTone.SUCCESS
        RiskLevel.P2_USER_SESSION, RiskLevel.P3_DATA_MUTATION -> ChipTone.PERSONA
        RiskLevel.P4_EXTERNAL_ACTION -> ChipTone.WARNING
        RiskLevel.P5_SYSTEM_OPS, RiskLevel.P6_SOVEREIGN -> ChipTone.ERROR
    }
    StatusChip(risk.label, modifier, tone)
}

/**
 * Asks Master to approve one action, shown over every tab. Cancel rejects it for good. Back only closes
 * the overlay: the request stays pending in TOOLS > Action Audit until it expires.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ApprovalOverlay(
    proposal: ActionProposalEntity,
    onApprove: (confirmedStepTwo: Boolean) -> Unit,
    onCancel: () -> Unit,
    onClose: () -> Unit,
    onExpired: () -> Unit,
) {
    val risk = proposal.effectiveRisk
    val persona = WaifuPersona.fromId(proposal.personaId)
    var secondsLeft by remember(proposal.id) { mutableStateOf(proposal.timeLeft().seconds) }
    var isStepTwo by remember(proposal.id) { mutableStateOf(false) }
    var isStepTwoReady by remember(proposal.id) { mutableStateOf(false) }

    LaunchedEffect(proposal.id) {
        while (!proposal.timeLeft().isZero) {
            secondsLeft = proposal.timeLeft().seconds
            delay(500)
        }
        secondsLeft = 0
        onExpired()
    }
    LaunchedEffect(isStepTwo) {
        if (isStepTwo) {
            delay(STEP_TWO_DELAY_MS)
            isStepTwoReady = true
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier
                .padding(16.dp)
                .widthIn(max = 520.dp)
                .background(LocalWaifuColors.current.surface, RoundedCornerShape(GlassTokens.Radius)),
        ) {
            GlassPanel(
                tint = if (risk.needsTwoSteps) GlassTint.CRIMSON else GlassTint.GOLD,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("APPROVAL NEEDED", style = WaifuType.HudLabel, color = WaifuPalette.Warning)
                    Text(
                        text = proposal.title,
                        style = WaifuType.CardTitle.withBurmeseLineHeight(proposal.title),
                        modifier = Modifier.semantics { heading() },
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        RiskChip(risk)
                        StatusChip(persona.displayName, tone = ChipTone.PERSONA)
                        StatusChip(
                            text = if (secondsLeft > 0) "EXPIRES IN %d:%02d".format(secondsLeft / 60, secondsLeft % 60) else "EXPIRED",
                            tone = if (secondsLeft > 60) ChipTone.NEUTRAL else ChipTone.WARNING,
                        )
                    }
                    Text(
                        text = proposal.description,
                        style = WaifuType.Body.withBurmeseLineHeight(proposal.description),
                        color = WaifuPalette.TextSecondary,
                    )
                    if (risk.name > persona.permissionCeiling.name) { // both start with P0..P6
                        Text(
                            text = "This is above ${persona.displayName}'s normal limit " +
                                "(${persona.permissionCeiling.name.replace('_', ' ')}). It only runs because you approve it.",
                            style = WaifuType.Caption,
                            color = WaifuPalette.Warning,
                        )
                    }
                    ToolPayload.describe(proposal.payload).forEach { (name, value) ->
                        Column {
                            Text(name.uppercase(), style = WaifuType.HudLabel, color = WaifuPalette.TextSecondary)
                            Text(value, style = WaifuType.Body.withBurmeseLineHeight(value))
                        }
                    }
                    if (isStepTwo) {
                        Text(
                            text = "Last check: this deletes the data on this phone and, if you use sync, in the cloud too.",
                            style = WaifuType.Body,
                            color = WaifuPalette.DangerText,
                        )
                    }
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val buttonSize = Modifier.heightIn(min = MinTouchTarget)
                    when {
                        !risk.needsTwoSteps -> Button(
                            onClick = { onApprove(false) },
                            enabled = secondsLeft > 0,
                            modifier = buttonSize,
                        ) { Text("Approve & Execute") }
                        !isStepTwo -> Button(
                            onClick = { isStepTwo = true },
                            enabled = secondsLeft > 0,
                            modifier = buttonSize,
                        ) { Text("I understand this action cannot be undone") }
                        else -> Button(
                            onClick = { onApprove(true) },
                            enabled = secondsLeft > 0 && isStepTwoReady,
                            colors = ButtonDefaults.buttonColors(containerColor = WaifuPalette.DangerText),
                            modifier = buttonSize,
                        ) { Text("Confirm Irreversible Action") }
                    }
                    TextButton(
                        onClick = onCancel,
                        colors = ButtonDefaults.textButtonColors(contentColor = WaifuPalette.DangerText),
                        modifier = buttonSize,
                    ) { Text("Cancel") }
                }
            }
        }
    }
}
