package com.phoesai.waifuagent.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Schedule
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoesai.waifuagent.ui.theme.WaifuGridBackdrop
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import com.phoesai.waifuagent.ui.theme.LocalWaifuColors
import com.phoesai.waifuagent.ui.theme.WaifuThemeTokens
import com.phoesai.waifuagent.ui.theme.liquidGlass

enum class ScheduledTaskMode(val label: String) {
    RUN_TASK("Run a task"),
    REMINDER_ONLY("Reminder only"),
}

enum class TaskRecurrence(val label: String) {
    ONCE("Once"),
    INTERVAL("Interval"),
    EVERY_DAY("Every day"),
    WEEKLY("Weekly"),
}

data class ScheduledTaskDraft(
    val mode: ScheduledTaskMode = ScheduledTaskMode.RUN_TASK,
    val prompt: String = "",
    val recurrence: TaskRecurrence = TaskRecurrence.ONCE,
    val dateLabel: String = "Today",
    val timeLabel: String = "2:14 PM",
    val condition: String = "",
    val timeWindow: String = "",
    val timeZone: String = "Local",
    val waitUntilIdle: Boolean = false,
    val allowCall: Boolean = false,
)

private val QUICK_TIME_PRESETS = listOf(
    "In 15 min",
    "In 1 hr",
    "Tonight 9:00 PM",
    "Tomorrow 9:00 AM",
)

/**
 * Smart Scheduled Task Composer (Frontend Backlog — Task F1.5).
 *
 * Uses shared [WaifuGridBackdrop], [WaifuThemeTokens], and [Modifier.liquidGlass].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScheduledTaskComposerScreen(
    persona: WaifuPersona,
    initialDraft: ScheduledTaskDraft = ScheduledTaskDraft(),
    onClose: () -> Unit = {},
    onSave: (ScheduledTaskDraft) -> Unit = {},
    onPickDate: () -> Unit = {},
    onPickTime: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var draft by remember(initialDraft) { mutableStateOf(initialDraft) }
    var moreExpanded by remember { mutableStateOf(false) }
    val accent = persona.primaryAccent
    val canSave = draft.prompt.isNotBlank()

    WaifuGridBackdrop(modifier = modifier, primaryGlow = accent) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Top bar: Close, Title, Save
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = WaifuThemeTokens.InkPrimary,
                    )
                }
                Text(
                    text = "New scheduled task",
                    color = WaifuThemeTokens.InkPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (canSave) accent else LocalWaifuColors.current.panelBg)
                        .border(
                            1.dp,
                            if (canSave) accent else WaifuThemeTokens.GlassBorderLight,
                            RoundedCornerShape(18.dp),
                        )
                        .clickable(enabled = canSave) { onSave(draft) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = "Save",
                        color = if (canSave) Color.Black else WaifuThemeTokens.InkMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            // Mode Toggle: Run a task vs Reminder only
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(accentColor = accent, cornerRadius = 22.dp)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                ScheduledTaskMode.entries.forEach { mode ->
                    val active = draft.mode == mode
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
                            .clickable { draft = draft.copy(mode = mode) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = mode.label,
                            color = if (active) WaifuThemeTokens.InkPrimary else WaifuThemeTokens.InkSecondary,
                            fontSize = 13.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    }
                }
            }

            // Prompt / Reminder text card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(accentColor = accent, cornerRadius = 16.dp)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = if (draft.mode == ScheduledTaskMode.RUN_TASK) {
                        "What should ${persona.displayName} do?"
                    } else {
                        "What should ${persona.displayName} remind you about?"
                    },
                    color = WaifuThemeTokens.InkSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = 0.04f))
                        .padding(12.dp),
                ) {
                    if (draft.prompt.isEmpty()) {
                        Text(
                            text = if (draft.mode == ScheduledTaskMode.RUN_TASK) {
                                "e.g. Check my schedule and summarize today's priorities"
                            } else {
                                "e.g. Drink water and take a short break"
                            },
                            color = WaifuThemeTokens.InkMuted,
                            fontSize = 14.sp,
                        )
                    }
                    BasicTextField(
                        value = draft.prompt,
                        onValueChange = { draft = draft.copy(prompt = it) },
                        textStyle = TextStyle(color = WaifuThemeTokens.InkPrimary, fontSize = 14.sp),
                        cursorBrush = SolidColor(accent),
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            // Time section label
            Text(
                text = "TIME",
                color = accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            // Recurrence + Date/Time + Quick Time Chips Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(accentColor = accent, cornerRadius = 16.dp)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Recurrence segmented bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TaskRecurrence.entries.forEach { rec ->
                        val active = draft.recurrence == rec
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (active) accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.04f))
                                .border(
                                    1.dp,
                                    if (active) accent else WaifuThemeTokens.GlassBorderLight.copy(alpha = 0.4f),
                                    RoundedCornerShape(14.dp),
                                )
                                .clickable { draft = draft.copy(recurrence = rec) }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = rec.label,
                                color = if (active) WaifuThemeTokens.InkPrimary else WaifuThemeTokens.InkSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }

                // Date & Time pickers row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    DateTimePickerTile(
                        icon = Icons.Rounded.CalendarToday,
                        label = "Date",
                        value = draft.dateLabel,
                        accent = accent,
                        onClick = onPickDate,
                        modifier = Modifier.weight(1f),
                    )
                    DateTimePickerTile(
                        icon = Icons.Rounded.Schedule,
                        label = "Time",
                        value = draft.timeLabel,
                        accent = accent,
                        onClick = onPickTime,
                        modifier = Modifier.weight(1f),
                    )
                }

                // Quick time preset chips
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    QUICK_TIME_PRESETS.forEach { preset ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.05f))
                                .border(1.dp, WaifuThemeTokens.GlassBorderLight.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                                .clickable {
                                    draft = draft.copy(
                                        recurrence = TaskRecurrence.ONCE,
                                        dateLabel = if (preset.startsWith("Tomorrow")) "Tomorrow" else "Today",
                                        timeLabel = preset,
                                    )
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = preset,
                                color = WaifuThemeTokens.InkPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            // Expandable More options card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(accentColor = accent, cornerRadius = 16.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { moreExpanded = !moreExpanded }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "More options",
                            color = WaifuThemeTokens.InkPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "Condition, time window, time zone, wait until idle, allow a call",
                            color = WaifuThemeTokens.InkSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                        )
                    }
                    Icon(
                        imageVector = if (moreExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (moreExpanded) "Collapse options" else "Expand options",
                        tint = WaifuThemeTokens.InkSecondary,
                    )
                }

                AnimatedVisibility(
                    visible = moreExpanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Column(modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) {
                        HorizontalDivider(
                            color = WaifuThemeTokens.GlassBorderLight.copy(alpha = 0.25f),
                            modifier = Modifier.padding(bottom = 12.dp),
                        )
                        OptionTextField(
                            label = "Condition",
                            placeholder = "e.g. Only when connected to Wi-Fi",
                            value = draft.condition,
                            onValueChange = { draft = draft.copy(condition = it) },
                            accent = accent,
                        )
                        Spacer(Modifier.height(10.dp))
                        OptionTextField(
                            label = "Time window",
                            placeholder = "e.g. 9:00 AM – 6:00 PM",
                            value = draft.timeWindow,
                            onValueChange = { draft = draft.copy(timeWindow = it) },
                            accent = accent,
                        )
                        Spacer(Modifier.height(10.dp))
                        OptionTextField(
                            label = "Time zone",
                            placeholder = "Local",
                            value = draft.timeZone,
                            onValueChange = { draft = draft.copy(timeZone = it) },
                            accent = accent,
                        )
                        Spacer(Modifier.height(10.dp))
                        OptionToggleRow(
                            label = "Wait until idle",
                            checked = draft.waitUntilIdle,
                            onCheckedChange = { draft = draft.copy(waitUntilIdle = it) },
                            accent = accent,
                        )
                        OptionToggleRow(
                            label = "Allow a call",
                            checked = draft.allowCall,
                            onCheckedChange = { draft = draft.copy(allowCall = it) },
                            accent = accent,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DateTimePickerTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.04f))
            .border(1.dp, WaifuThemeTokens.GlassBorderLight.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(18.dp),
        )
        Column {
            Text(text = label, color = WaifuThemeTokens.InkMuted, fontSize = 11.sp)
            Text(
                text = value,
                color = WaifuThemeTokens.InkPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun OptionTextField(
    label: String,
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    accent: Color,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = label, color = WaifuThemeTokens.InkSecondary, fontSize = 12.sp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color.White.copy(alpha = 0.04f))
                .border(1.dp, WaifuThemeTokens.GlassBorderLight.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            if (value.isEmpty()) {
                Text(text = placeholder, color = WaifuThemeTokens.InkMuted, fontSize = 13.sp)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(color = WaifuThemeTokens.InkPrimary, fontSize = 13.sp),
                cursorBrush = SolidColor(accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun OptionToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    accent: Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, color = WaifuThemeTokens.InkPrimary, fontSize = 13.sp)
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = accent,
            ),
        )
    }
}
