package com.phoesai.waifuagent.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoesai.waifuagent.ui.theme.WaifuPersona

private val CallsOledBg = Color(0xFF05070D)
private val CallsSurfaceGlass = Color(0xCC0B1120)
private val CallsBorderLight = Color(0x33FFFFFF)
private val CallsInkPrimary = Color(0xFFF1F5F9)
private val CallsInkSecondary = Color(0xFF94A3B8)
private val CallsInkMuted = Color(0xFF64748B)
private val CallsGoldWarning = Color(0xFFF59E0B)

enum class AiCallsTab(val label: String) {
    ANSWER("Answer"),
    DIAL("Dial"),
    HISTORY("History"),
}

/**
 * AI Calls Setup Banner & Answer Controls (Frontend Backlog — Task F1.7).
 *
 * Self-contained with zero dependencies on unmerged theme PRs so CI builds cleanly on `main`:
 * - Top bar (`Back`, `AI calls`, `Settings`).
 * - Segmented Tabs (`Answer` / `Dial` / `History`).
 * - Actionable Setup Banner showing remaining setup steps (`Finish` button).
 * - Honest `Answer` rules: Auto-answer toggle, `Who AI answers` (`Answer delay`),
 *   `Always answer personally`, `Greeting`, `Instructions for the AI`, and `Call persona`.
 */
@Composable
fun AiCallsAnswerScreen(
    persona: WaifuPersona,
    remainingSetupSteps: Int = 2,
    setupDetail: String = "Choose an online listen model and a speak model for calls · Phone permission and notifications",
    autoAnswerEnabled: Boolean = false,
    onAutoAnswerChange: (Boolean) -> Unit = {},
    whoAiAnswersLabel: String = "Unknown numbers",
    answerDelaySeconds: Int = 3,
    alwaysAnswerPersonallyLabel: String = "None",
    greetingPreview: String = "Hello, I'm ${persona.displayName}, an AI phone assistant. Is there anything you'd like me to pass along?",
    callPersonaLabel: String = "No persona",
    onBack: () -> Unit = {},
    onSettingsClick: () -> Unit = {},
    onFinishSetupClick: () -> Unit = {},
    onWhoAiAnswersClick: () -> Unit = {},
    onAlwaysAnswerPersonallyClick: () -> Unit = {},
    onGreetingClick: () -> Unit = {},
    onInstructionsClick: () -> Unit = {},
    onCallPersonaClick: () -> Unit = {},
    onTabSelected: (AiCallsTab) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var selectedTab by remember { mutableStateOf(AiCallsTab.ANSWER) }
    val accent = persona.primaryAccent

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(CallsOledBg)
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
                    tint = CallsInkPrimary,
                )
            }
            Text(
                text = "AI calls",
                color = CallsInkPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            IconButton(onClick = onSettingsClick) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Phone settings",
                    tint = CallsInkPrimary,
                )
            }
        }

        // Segmented Tabs: Answer / Dial / History
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(CallsSurfaceGlass)
                .border(1.dp, CallsBorderLight.copy(alpha = 0.6f), RoundedCornerShape(22.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            AiCallsTab.entries.forEach { tab ->
                val active = selectedTab == tab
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
                        .clickable {
                            selectedTab = tab
                            onTabSelected(tab)
                        }
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = tab.label,
                        color = if (active) CallsInkPrimary else CallsInkSecondary,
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
                    .background(CallsGoldWarning.copy(alpha = 0.14f))
                    .border(1.dp, CallsGoldWarning.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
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
                        color = CallsGoldWarning,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = setupDetail,
                        color = CallsInkSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(CallsGoldWarning)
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

        // Answer Rules Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(CallsSurfaceGlass)
                .border(1.dp, CallsBorderLight.copy(alpha = 0.6f), RoundedCornerShape(16.dp)),
        ) {
            // Auto-answer toggle row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsNone,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Answer incoming calls automatically",
                        color = CallsInkPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "The system phone handles calls as usual.",
                        color = CallsInkSecondary,
                        fontSize = 12.sp,
                    )
                }
                Switch(
                    checked = autoAnswerEnabled,
                    onCheckedChange = onAutoAnswerChange,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.Black,
                        checkedTrackColor = accent,
                    ),
                )
            }
            HorizontalDivider(color = CallsBorderLight.copy(alpha = 0.25f))
            CallsNavRow(
                icon = Icons.Rounded.PersonOutline,
                title = "Who AI answers",
                subtitle = "Answer delay: ${answerDelaySeconds}s",
                trailingValue = whoAiAnswersLabel,
                accent = accent,
                onClick = onWhoAiAnswersClick,
            )
            HorizontalDivider(color = CallsBorderLight.copy(alpha = 0.25f))
            CallsNavRow(
                icon = Icons.Rounded.FavoriteBorder,
                title = "Always answer personally",
                trailingValue = alwaysAnswerPersonallyLabel,
                accent = accent,
                onClick = onAlwaysAnswerPersonallyClick,
            )
        }

        Text(
            text = "After the first AI call, ${persona.displayName} asks once whether both sides " +
                "could hear each other. If not, auto-answer turns off.",
            color = CallsInkMuted,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )

        Spacer(Modifier.height(2.dp))

        // Section: When it answers
        Text(
            text = "WHEN IT ANSWERS",
            color = accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(CallsSurfaceGlass)
                .border(1.dp, CallsBorderLight.copy(alpha = 0.6f), RoundedCornerShape(16.dp)),
        ) {
            CallsNavRow(
                icon = Icons.Rounded.RecordVoiceOver,
                title = "Greeting",
                subtitle = greetingPreview,
                accent = accent,
                onClick = onGreetingClick,
            )
            HorizontalDivider(color = CallsBorderLight.copy(alpha = 0.25f))
            CallsNavRow(
                icon = Icons.Rounded.Description,
                title = "Instructions for the AI",
                accent = accent,
                onClick = onInstructionsClick,
            )
            HorizontalDivider(color = CallsBorderLight.copy(alpha = 0.25f))
            CallsNavRow(
                icon = Icons.Rounded.PersonOutline,
                title = "Call persona",
                trailingValue = callPersonaLabel,
                accent = accent,
                onClick = onCallPersonaClick,
            )
        }

        Text(
            text = "Call audio goes to the voice service only while the AI is handling the call. " +
                "Nothing is recorded by default.",
            color = CallsInkMuted,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun CallsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    trailingValue: String? = null,
    accent: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = CallsInkPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = CallsInkSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
            }
        }
        if (!trailingValue.isNullOrBlank()) {
            Text(
                text = trailingValue,
                color = CallsInkSecondary,
                fontSize = 12.sp,
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = CallsInkMuted,
            modifier = Modifier.size(18.dp),
        )
    }
}
