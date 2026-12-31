package com.phoesai.waifuagent.ui.theme

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** Smallest height for anything tappable. */
val MinTouchTarget = 48.dp

/**
 * 135° diagonal translucent glass panel matching Project_Waifu (03) `src/index.css` with
 * persona-tinted glowing borders. Colours are read while drawing, so fades only redraw.
 */
fun Modifier.glass(colors: WaifuColors, tint: GlassTint? = null): Modifier = drawWithCache {
    val radius = GlassTokens.Radius.toPx()
    val line = GlassTokens.BorderWidth.toPx()
    val fill = Brush.linearGradient(
        colors = listOf(colors.glassTop(tint), colors.glassBottom(tint)),
        start = Offset.Zero,
        end = Offset(size.width, size.height),
    )
    val borderColor = colors.glassBorder(tint)
    val borderBrush = Brush.linearGradient(
        colors = listOf(
            borderColor.copy(alpha = (borderColor.alpha * 0.55f).coerceAtMost(0.45f)),
            borderColor.copy(alpha = (borderColor.alpha * 0.25f).coerceAtLeast(0.08f)),
            borderColor.copy(alpha = (borderColor.alpha * 0.45f).coerceAtMost(0.35f)),
        ),
        start = Offset.Zero,
        end = Offset(size.width, size.height),
    )
    val outline = Stroke(line)
    onDrawBehind {
        drawRoundRect(fill, cornerRadius = CornerRadius(radius))
        drawRoundRect(
            brush = borderBrush,
            topLeft = Offset(line / 2, line / 2),
            size = Size(size.width - line, size.height - line),
            cornerRadius = CornerRadius(radius - line / 2),
            style = outline,
        )
    }
}

/** Standard cyberpunk card. [tint] null follows the active persona. */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    tint: GlassTint? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(8.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .glass(LocalWaifuColors.current, tint)
            .padding(contentPadding),
        verticalArrangement = verticalArrangement,
        content = content,
    )
}

/**
 * Full-bleed persona backdrop running the dual-scale 03 cyberpunk grid under the status and
 * gesture bars; content sitting on top keeps itself inside the safe area.
 */
@Composable
fun WaifuBackdrop(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    WaifuGridBackdrop(modifier = modifier, content = content)
}

enum class ChipTone { PERSONA, NEUTRAL, SUCCESS, WARNING, ERROR }

/** Small read-only status label framed in a chamfered HUD tech tag. Only show what the app has actually checked. */
@Composable
fun StatusChip(text: String, modifier: Modifier = Modifier, tone: ChipTone = ChipTone.NEUTRAL) {
    val colors = LocalWaifuColors.current
    val accent = when (tone) {
        ChipTone.PERSONA -> colors.primary
        ChipTone.NEUTRAL -> WaifuPalette.TextSecondary
        ChipTone.SUCCESS -> WaifuPalette.Success
        ChipTone.WARNING -> colors.emphasis
        ChipTone.ERROR -> WaifuPalette.Danger
    }
    val textColor = when (tone) {
        ChipTone.PERSONA -> colors.chipText
        ChipTone.ERROR -> WaifuPalette.DangerText
        else -> accent
    }
    val tagShape = WaifuShapes.techTag(6.dp)
    Text(
        text = text,
        style = WaifuType.HudLabel,
        color = textColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .background(accent.copy(alpha = 0.14f), tagShape)
            .border(1.dp, accent.copy(alpha = 0.50f), tagShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** Single-choice pill: compact to look at, but with a full [MinTouchTarget] tap area. */
@Composable
fun ChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    dot: Color? = null,
) {
    val colors = LocalWaifuColors.current
    val interaction = remember { MutableInteractionSource() }
    val content = if (selected) colors.chipText else colors.inkMuted
    Box(
        modifier = modifier
            .heightIn(min = MinTouchTarget)
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (selected) colors.chipBg else colors.panelBg.copy(alpha = 0.45f))
                .border(
                    width = 1.dp,
                    color = if (selected) colors.primary else colors.panelBorder.copy(alpha = 0.45f),
                    shape = CircleShape,
                )
                .indication(interaction, LocalIndication.current)
                .heightIn(min = 34.dp)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) Icon(icon, contentDescription = null, tint = if (selected) colors.primary else content, modifier = Modifier.size(16.dp))
            if (dot != null) Box(Modifier.size(8.dp).background(dot, CircleShape))
            Text(label, style = WaifuType.Caption, color = content, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Scrolling body of a tab. The app shell already keeps it clear of bars, cutouts and the keyboard. */
@Composable
fun ScreenColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

/** Heading above a group of cards. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = WaifuType.HudLabel,
        color = LocalWaifuColors.current.chipText,
        modifier = modifier.padding(start = 4.dp, top = 8.dp).semantics { heading() },
    )
}
