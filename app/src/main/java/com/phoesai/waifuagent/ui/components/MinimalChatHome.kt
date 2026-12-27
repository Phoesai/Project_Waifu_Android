package com.phoesai.waifuagent.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import java.util.Calendar

private val OledBg = Color(0xFF05070D)
private val GlassSurface = Color(0xCC0B1120)
private val GlassBorder = Color(0x33FFFFFF)
private val InkPrimary = Color(0xFFF1F5F9)
private val InkSecondary = Color(0xFF94A3B8)

/**
 * Returns an honest time-of-day greeting based on the device's local clock.
 */
fun timeOfDayGreeting(hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): String = when (hourOfDay) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    in 17..21 -> "Good evening"
    else -> "Good night"
}

/**
 * Minimal Chat Home & Dual-Mode Input Bar (Frontend Backlog — Task F1.1).
 *
 * Self-contained with zero dependency on unmerged theme PRs so CI builds cleanly right away:
 * 1. **Top Bar Pills:** Left (`Menu` + `New Chat`), Center (`Persona` pill), Right (`Voice Wave` + `More`).
 * 2. **Greeting & Quick Action Pills:** Time-of-day greeting + one-tap suggestion chips.
 * 3. **Dual-Mode Input Bar:** `"Type, or hold to talk"` text input + right-side `Mic` / `Send` button.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MinimalChatHome(
    persona: WaifuPersona,
    inputText: String,
    onInputTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onMicClick: () -> Unit,
    onMenuClick: () -> Unit = {},
    onNewChatClick: () -> Unit = {},
    onPersonaClick: () -> Unit = {},
    onVoiceWaveClick: () -> Unit = {},
    onMoreClick: () -> Unit = {},
    onQuickActionClick: (String) -> Unit = {},
    quickActions: List<String> = listOf(
        "Summarize my day",
        "Check reminders",
        "Draft a quick note",
    ),
    modifier: Modifier = Modifier,
) {
    val greeting = remember { timeOfDayGreeting() }
    val accent = persona.primaryAccent

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(OledBg)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // 1. Top Bar Pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left pill: Menu + New Chat
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .background(GlassSurface)
                    .border(1.dp, GlassBorder, RoundedCornerShape(22.dp))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onMenuClick, modifier = Modifier.size(38.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Menu,
                        contentDescription = "Menu",
                        tint = InkPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(onClick = onNewChatClick, modifier = Modifier.size(38.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.EditNote,
                        contentDescription = "New Chat",
                        tint = InkPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Center pill: Persona Name
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .background(GlassSurface)
                    .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
                    .clickable(onClick = onPersonaClick)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = persona.displayName,
                    color = InkPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            // Right pill: Voice Wave + More (...)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .background(GlassSurface)
                    .border(1.dp, GlassBorder, RoundedCornerShape(22.dp))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onVoiceWaveClick, modifier = Modifier.size(38.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Voice Mode",
                        tint = accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(onClick = onMoreClick, modifier = Modifier.size(38.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = "More Options",
                        tint = InkPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // 2. Center Greeting & Quick Action Pills
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = greeting,
                color = InkPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "What should ${persona.displayName} do?",
                color = InkSecondary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                quickActions.forEach { action ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(GlassSurface)
                            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                            .clickable { onQuickActionClick(action) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = action,
                            color = InkPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }

        // 3. Dual-Mode Input Bar ("Type, or hold to talk" + Mic / Send)
        DualModeInputBar(
            value = inputText,
            onValueChange = onInputTextChange,
            onSend = onSend,
            onMicClick = onMicClick,
            accentColor = accent,
        )
    }
}

@Composable
fun DualModeInputBar(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    onMicClick: () -> Unit,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val hasText = value.isNotBlank()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(GlassSurface)
            .border(1.dp, accentColor.copy(alpha = 0.45f), RoundedCornerShape(28.dp))
            .padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (value.isEmpty()) {
                Text(
                    text = "Type, or hold to talk",
                    color = InkSecondary,
                    fontSize = 15.sp,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                textStyle = TextStyle(color = InkPrimary, fontSize = 15.sp),
                cursorBrush = SolidColor(accentColor),
                singleLine = false,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.width(8.dp))
        IconButton(
            onClick = if (hasText) onSend else onMicClick,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (hasText) accentColor else Color.White.copy(alpha = 0.08f)),
        ) {
            Icon(
                imageVector = if (hasText) Icons.Rounded.ArrowUpward else Icons.Rounded.Mic,
                contentDescription = if (hasText) "Send" else "Hold to talk",
                tint = if (hasText) Color.Black else InkPrimary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
