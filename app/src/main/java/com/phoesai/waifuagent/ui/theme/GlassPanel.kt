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

/** Dark glass fill with a translucent border; colours are read while drawing, so fades only redraw. */
fun Modifier.glass(colors: WaifuColors, tint: GlassTint? = null): Modifier = drawWithCache {
    val radius = GlassTokens.Radius.toPx()
    val line = GlassTokens.BorderWidth.toPx()
    val fill = Brush.verticalGradient(listOf(colors.glassTop(tint), colors.glassBottom(tint)))
    val border = colors.glassBorder(tint)
    val outline = Stroke(line)
    onDrawBehind {
        drawRoundRect(fill, cornerRadius = CornerRadius(radius))
        drawRoundRect(
            color = border,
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
 * Full-bleed persona background. It deliberately ignores insets so colour runs under the status and
 * gesture bars; whatever sits on top must keep itself inside the safe area.
 */
@Composable
fun WaifuBackdrop(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val colors = LocalWaifuColors.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val fill = Brush.verticalGradient(listOf(colors.surface, colors.background))
                onDrawBehind { drawRect(fill) }
            },
        content = content,
    )
}

enum class ChipTone { PERSONA, NEUTRAL, SUCCESS, WARNING, ERROR }

/** Small read-only status label. Only show what the app has actually checked. */
@Composable
fun StatusChip(text: String, modifier: Modifier = Modifier, tone: ChipTone = ChipTone.NEUTRAL) {
    val colors = LocalWaifuColors.current
    val accent = when (tone) {
        ChipTone.PERSONA -> colors.chipBorder
        ChipTone.NEUTRAL -> WaifuPalette.TextSecondary
        ChipTone.SUCCESS -> WaifuPalette.Success
        ChipTone.WARNING -> WaifuPalette.Warning
        ChipTone.ERROR -> WaifuPalette.Danger
    }
    val textColor = when (tone) {
        ChipTone.PERSONA -> colors.chipText
        ChipTone.ERROR -> WaifuPalette.DangerText
        else -> accent
    }
    Text(
        text = text,
        style = WaifuType.HudLabel,
        color = textColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .background(accent.copy(alpha = 0.12f), CircleShape)
            .border(1.dp, accent.copy(alpha = 0.45f), CircleShape)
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
    val content = if (selected) colors.chipText else WaifuPalette.TextSecondary
    Box(
        modifier = modifier
            .heightIn(min = MinTouchTarget)
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null, // drawn on the pill below instead of the larger tap area
                role = Role.RadioButton,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (selected) colors.chipBg else Color.White.copy(alpha = 0.04f))
                .border(
                    width = 1.dp,
                    color = if (selected) colors.chipBorder else WaifuPalette.TextSecondary.copy(alpha = 0.35f),
                    shape = CircleShape,
                )
                .indication(interaction, LocalIndication.current)
                .heightIn(min = 34.dp)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(16.dp))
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

/** Says plainly what a tab will do and which task delivers it. */
@Composable
fun ComingSoonPanel(title: String, body: String, arrival: String) {
    GlassPanel {
        Text(title, style = WaifuType.CardTitle)
        Text(body, style = WaifuType.Body, color = WaifuPalette.TextSecondary)
        StatusChip(arrival, tone = ChipTone.WARNING)
    }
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
