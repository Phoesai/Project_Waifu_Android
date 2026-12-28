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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Shield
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoesai.waifuagent.ui.theme.WaifuPersona

private val TeachOledBg = Color(0xFF05070D)
private val TeachSurfaceGlass = Color(0xCC0B1120)
private val TeachBorderLight = Color(0x33FFFFFF)
private val TeachInkPrimary = Color(0xFFF1F5F9)
private val TeachInkSecondary = Color(0xFF94A3B8)
private val TeachInkMuted = Color(0xFF64748B)

/**
 * `Teach me once` Demonstration Flow (Frontend Backlog — Task F2.1).
 *
 * Self-contained with zero dependencies on unmerged theme PRs so CI builds cleanly on `main`:
 * - Top bar (`Back`, `Teach <Persona>`).
 * - Hero icon & intro (`Teach me once`).
 * - 3-Step Guided Card:
 *   1. Write down what to learn
 *   2. Do it once as usual (`Learning` bar stays at the top; pause or end any time)
 *   3. Accept it (skill is only used after you accept)
 * - `What to learn` text input field.
 * - Clear privacy pledge (passwords, verification codes, and payment details are not recorded).
 * - Primary CTA: `Start demonstration`.
 */
@Composable
fun TeachMeOnceScreen(
    persona: WaifuPersona,
    initialPrompt: String = "",
    onBack: () -> Unit = {},
    onStartDemonstration: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var goalText by remember(initialPrompt) { mutableStateOf(initialPrompt) }
    val accent = persona.primaryAccent
    val canStart = goalText.isNotBlank()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(TeachOledBg)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        // Top bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = TeachInkPrimary,
                )
            }
            Text(
                text = "Teach ${persona.displayName}",
                color = TeachInkPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        // Scrollable content
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Spacer(Modifier.height(4.dp))

            // Hero badge
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f))
                    .border(1.dp, accent.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PanTool,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(26.dp),
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Teach me once",
                    color = TeachInkPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Do it once and ${persona.displayName} watches and learns, " +
                        "so next time you can hand it over.",
                    color = TeachInkSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            // 3-Step Guided Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(TeachSurfaceGlass)
                    .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GuideStepRow(
                    stepNumber = 1,
                    title = "Write down what to learn",
                    subtitle = "One sentence is enough.",
                    accent = accent,
                )
                HorizontalDivider(color = TeachBorderLight.copy(alpha = 0.25f))
                GuideStepRow(
                    stepNumber = 2,
                    title = "Do it once as usual",
                    subtitle = "A \"Learning\" bar stays at the top; pause or end any time.",
                    accent = accent,
                )
                HorizontalDivider(color = TeachBorderLight.copy(alpha = 0.25f))
                GuideStepRow(
                    stepNumber = 3,
                    title = "Accept it",
                    subtitle = "${persona.displayName} shows the skill it made; it is only used after you accept.",
                    accent = accent,
                )
            }

            Text(
                text = "Worth teaching: your own way of doing things, entries buried deep in an app, " +
                    "and tasks that take several taps every time.",
                color = TeachInkMuted,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp),
            )

            // "What to learn" input field
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "WHAT TO LEARN",
                    color = accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(TeachSurfaceGlass)
                        .border(1.dp, TeachBorderLight.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                ) {
                    if (goalText.isEmpty()) {
                        Text(
                            text = "e.g. clock in on the attendance app every morning",
                            color = TeachInkMuted,
                            fontSize = 14.sp,
                        )
                    }
                    BasicTextField(
                        value = goalText,
                        onValueChange = { goalText = it },
                        textStyle = TextStyle(color = TeachInkPrimary, fontSize = 14.sp),
                        cursorBrush = SolidColor(accent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // Clear privacy pledge
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = TeachInkSecondary,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(16.dp),
                )
                Text(
                    text = "Only what happens on this phone is read. Passwords, verification codes, " +
                        "and payment details are not recorded.",
                    color = TeachInkSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                )
            }

            Spacer(Modifier.height(8.dp))
        }

        // Sticky bottom CTA
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 6.dp)
                .height(50.dp)
                .clip(RoundedCornerShape(25.dp))
                .background(if (canStart) accent else TeachSurfaceGlass)
                .border(
                    1.dp,
                    if (canStart) accent else TeachBorderLight.copy(alpha = 0.5f),
                    RoundedCornerShape(25.dp),
                )
                .clickable(enabled = canStart) { onStartDemonstration(goalText.trim()) },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Start demonstration",
                color = if (canStart) Color.Black else TeachInkMuted,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun GuideStepRow(
    stepNumber: Int,
    title: String,
    subtitle: String,
    accent: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.2f))
                .border(1.dp, accent.copy(alpha = 0.6f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stepNumber.toString(),
                color = accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                color = TeachInkPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = subtitle,
                color = TeachInkSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
            )
        }
    }
}
