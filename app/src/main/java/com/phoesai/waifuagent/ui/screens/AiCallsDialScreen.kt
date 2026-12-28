package com.phoesai.waifuagent.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoesai.waifuagent.ui.theme.WaifuPersona

private val DialOledBg = Color(0xFF05070D)
private val DialSurfaceGlass = Color(0xCC0B1120)
private val DialBorderLight = Color(0x33FFFFFF)
private val DialInkPrimary = Color(0xFFF1F5F9)
private val DialInkSecondary = Color(0xFF94A3B8)
private val DialInkMuted = Color(0xFF64748B)
private val DialGoldWarning = Color(0xFFF59E0B)

/**
 * Draft payload captured on the AI Calls `Dial` task builder before the P4+ review gate.
 */
data class DialCallTaskDraft(
    val phoneNumber: String = "",
    val brief: String = "",
    val templateLabel: String = "Create",
    val questions: String = "",
    val background: String = "",
    val limits: String = "",
)

/**
 * AI Calls `Dial` Task Builder & Pre-Call Review Gate (Frontend Backlog — Task F1.8).
 *
 * Self-contained with zero dependencies on unmerged theme PRs so CI builds cleanly on `main`:
 * - Top bar (`Back`, `AI calls`, `Settings`).
 * - Segmented Tabs (`Answer` / `Dial` / `History`).
 * - Actionable Setup Banner when `remainingSetupSteps > 0`.
 * - Phone number field with contact picker and keypad buttons.
 * - Call brief text box and `Template` selector row.
 * - Expandable `+ Questions, background, limits` card.
 * - `Device and permissions` shortcut row.
 * - Safety Review Gate CTA (`Review call task`) + voice mic button — never dials directly.
 */
@Composable
fun AiCallsDialScreen(
    persona: WaifuPersona,
    remainingSetupSteps: Int = 2,
    setupDetail: String = "Choose an online listen model and a speak model for calls · Phone permission and notifications",
    initialDraft: DialCallTaskDraft = DialCallTaskDraft(),
    onBack: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onFinishSetupClick: () -> Unit = {},
    onPickContactClick: () -> Unit = {},
    onKeypadClick: () -> Unit = {},
    onTemplateClick: () -> Unit = {},
    onDevicePermissionsClick: () -> Unit = {},
    onReviewCallTask: (DialCallTaskDraft) -> Unit = {},
    onVoiceBriefClick: () -> Unit = {},
    onTabSelected: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var draft by remember(initialDraft) { mutableStateOf(initialDraft) }
    var detailsExpanded by remember { mutableStateOf(false) }
    val accent = persona.primaryAccent
    val tabs = listOf("Answer", "Dial", "History")
    val canReview = draft.phoneNumber.isNotBlank() && draft.brief.isNotBlank()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DialOledBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Top bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = DialInkPrimary,
                )
            }
            Text(
                text = "AI calls",
                color = DialInkPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            IconButton(onClick = onSettingsClick) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Phone settings",
                    tint = DialInkPrimary,
                )
            }
        }

        // Segmented Tabs: Answer / Dial / History
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(DialSurfaceGlass)
                .border(1.dp, DialBorderLight.copy(alpha = 0.6f), RoundedCornerShape(22.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            tabs.forEach { tab ->
                val active = tab == "Dial"
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (active) accent.copy(alpha = 0.22f) else Color.Transparent)
                        .border(
                            1.dp,
                            if (active) accent else Color.Transparent,
                            RoundedCornerShape(18.dp),
                        )
                        .clickable { onTabSelected(tab) }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = tab,
                        color = if (active) DialInkPrimary else DialInkSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    )
                }
            }
        }

        // Actionable Setup Banner
        if (remainingSetupSteps > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(DialGoldWarning.copy(alpha = 0.14f))
                    .border(1.dp, DialGoldWarning.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "$remainingSetupSteps steps left before it works",
                        color = DialGoldWarning,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = setupDetail,
                        color = DialInkSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(DialGoldWarning)
                        .clickable(onClick = onFinishSetupClick)
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = "Finish",
                        color = Color.Black,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        // Main Dial Task Card: Phone number, Brief, Template
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(DialSurfaceGlass)
                .border(1.dp, DialBorderLight.copy(alpha = 0.6f), RoundedCornerShape(16.dp)),
        ) {
            // Phone number row with contact picker & keypad
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PhoneAndroid,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp),
                )
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (draft.phoneNumber.isEmpty()) {
                        Text(
                            text = "Phone number",
                            color = DialInkMuted,
                            fontSize = 15.sp,
                        )
                    }
                    BasicTextField(
                        value = draft.phoneNumber,
                        onValueChange = { draft = draft.copy(phoneNumber = it) },
                        singleLine = true,
                        textStyle = TextStyle(color = DialInkPrimary, fontSize = 15.sp),
                        cursorBrush = SolidColor(accent),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                IconButton(onClick = onPickContactClick, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.PersonOutline,
                        contentDescription = "Pick contact",
                        tint = DialInkSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(onClick = onKeypadClick, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Dialpad,
                        contentDescription = "Open keypad",
                        tint = DialInkSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            HorizontalDivider(color = DialBorderLight.copy(alpha = 0.25f))

            // Brief field
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Description,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(20.dp),
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(64.dp),
                ) {
                    if (draft.brief.isEmpty()) {
                        Text(
                            text = "For example, confirm Friday availability and note the price.",
                            color = DialInkMuted,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                        )
                    }
                    BasicTextField(
                        value = draft.brief,
                        onValueChange = { draft = draft.copy(brief = it) },
                        textStyle = TextStyle(color = DialInkPrimary, fontSize = 14.sp, lineHeight = 20.sp),
                        cursorBrush = SolidColor(accent),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            HorizontalDivider(color = DialBorderLight.copy(alpha = 0.25f))

            // Template row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onTemplateClick)
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.FormatListBulleted,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Template",
                        color = DialInkPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = draft.templateLabel,
                        color = DialInkSecondary,
                        fontSize = 12.sp,
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = DialInkMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        // Expandable "+ Questions, background, limits" card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(DialSurfaceGlass)
                .border(1.dp, DialBorderLight.copy(alpha = 0.6f), RoundedCornerShape(16.dp)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { detailsExpanded = !detailsExpanded }
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Questions, background, limits",
                    color = DialInkPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (detailsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = DialInkSecondary,
                )
            }

            AnimatedVisibility(
                visible = detailsExpanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HorizontalDivider(color = DialBorderLight.copy(alpha = 0.25f))
                    DialDetailInput(
                        label = "Questions to ask",
                        placeholder = "e.g. Confirm date, total price, cancellation policy",
                        value = draft.questions,
                        onValueChange = { draft = draft.copy(questions = it) },
                        accent = accent,
                    )
                    DialDetailInput(
                        label = "Background context",
                        placeholder = "e.g. Reservation under Min Thway",
                        value = draft.background,
                        onValueChange = { draft = draft.copy(background = it) },
                        accent = accent,
                    )
                    DialDetailInput(
                        label = "Limits",
                        placeholder = "e.g. Do not confirm payment or share personal details",
                        value = draft.limits,
                        onValueChange = { draft = draft.copy(limits = it) },
                        accent = accent,
                    )
                }
            }
        }

        // Device and permissions button
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .border(1.dp, DialBorderLight.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                .clickable(onClick = onDevicePermissionsClick)
                .padding(vertical = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Device and permissions",
                color = DialInkPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        // Safety Review Gate CTA + Voice button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .clip(RoundedCornerShape(25.dp))
                    .background(if (canReview) accent else DialSurfaceGlass)
                    .border(
                        1.dp,
                        if (canReview) accent else DialBorderLight.copy(alpha = 0.5f),
                        RoundedCornerShape(25.dp),
                    )
                    .clickable(enabled = canReview) { onReviewCallTask(draft) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Review call task",
                    color = if (canReview) Color.Black else DialInkMuted,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            IconButton(
                onClick = onVoiceBriefClick,
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(DialSurfaceGlass)
                    .border(1.dp, DialBorderLight.copy(alpha = 0.5f), CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = "Dictate call brief",
                    tint = accent,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        Text(
            text = "The brief applies to this call only. Find the call and its brief in History.",
            color = DialInkMuted,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )

        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun DialDetailInput(
    label: String,
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    accent: Color,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = label, color = DialInkSecondary, fontSize = 12.sp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.04f))
                .border(1.dp, DialBorderLight.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            if (value.isEmpty()) {
                Text(text = placeholder, color = DialInkMuted, fontSize = 13.sp)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                textStyle = TextStyle(color = DialInkPrimary, fontSize = 13.sp),
                cursorBrush = SolidColor(accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
