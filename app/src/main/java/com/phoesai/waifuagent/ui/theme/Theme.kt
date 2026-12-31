package com.phoesai.waifuagent.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val PERSONA_FADE_MS = 450

/** Dark translucent glass gradients aligned with Project_Waifu (03) `src/index.css`. */
enum class GlassTint(val top: Color, val bottom: Color, val border: Color) {
    CYAN(Color(0xD905111D), Color(0xD9050B14), WaifuThemeTokens.AliceBorder),
    GOLD(Color(0xD9261C06), Color(0xD9120D02), WaifuThemeTokens.AliceGoldGlow),
    CRIMSON(Color(0xE022080F), Color(0xE0140508), WaifuThemeTokens.ZeroTwoBorder),
    STEEL(Color(0xE6161B22), Color(0xE60D1117), WaifuThemeTokens.MikasaBorder),
}

object GlassTokens {
    val Radius = 18.dp
    val BorderWidth = 1.dp
    val Shape = RoundedCornerShape(Radius)
    const val BORDER_ALPHA = 0.35f
}

/** Colours that stay the same for every persona. */
object WaifuPalette {
    val TextPrimary = Color(0xFFE8F1FA)
    val TextSecondary = Color(0xFFA8B8CA)
    val Success = Color(0xFF10B981)
    val Warning = Color(0xFFE5B842)
    val Danger = Color(0xFFEF4444)
    val DangerText = Color(0xFFFCA5A5)
}

/**
 * Single font-family slot for UI and Myanmar copy.
 * Preserved untouched for Burmese typography compatibility.
 */
val WaifuFontFamily: FontFamily = FontFamily.Default

private val UntrimmedLineHeightStyle = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None,
)

object WaifuType {
    val ScreenTitle = TextStyle(
        fontFamily = WaifuFontFamily,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.4.sp,
    )
    val CardTitle = TextStyle(
        fontFamily = WaifuFontFamily,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeightStyle = UntrimmedLineHeightStyle,
    )
    val Body = TextStyle(
        fontFamily = WaifuFontFamily,
        fontSize = 14.sp,
        lineHeight = 22.sp,
        lineHeightStyle = UntrimmedLineHeightStyle,
    )
    val Caption = TextStyle(
        fontFamily = WaifuFontFamily,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        lineHeightStyle = UntrimmedLineHeightStyle,
    )
    val HudLabel = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.8.sp,
    )

    /** Extra line height, untrimmed, so stacked Myanmar marks (ေ ျ ြ ု ူ) are never clipped. */
    val Burmese = TextStyle(
        fontFamily = WaifuFontFamily,
        fontSize = 17.sp,
        lineHeight = 32.sp,
        lineHeightStyle = UntrimmedLineHeightStyle,
    )
}

/** Material 3 typography using [WaifuFontFamily] and untrimmed line heights for Myanmar-safe dialogs and inputs. */
val WaifuTypography = Typography(
    titleLarge = WaifuType.ScreenTitle.copy(lineHeight = 30.sp, lineHeightStyle = UntrimmedLineHeightStyle),
    titleMedium = WaifuType.CardTitle,
    bodyLarge = WaifuType.Body.copy(fontSize = 15.sp, lineHeight = 24.sp),
    bodyMedium = WaifuType.Body,
    bodySmall = WaifuType.Caption,
    labelLarge = TextStyle(
        fontFamily = WaifuFontFamily,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium,
        lineHeightStyle = UntrimmedLineHeightStyle,
    ),
    labelMedium = WaifuType.Caption.copy(fontWeight = FontWeight.Medium),
    labelSmall = WaifuType.HudLabel,
)

/**
 * Widens line-height without vertical trimming when [text] contains standard Myanmar Unicode
 * (`\u1000`–`\u109F`) so stacked ascenders/descenders are not clipped on compact cards or dialogs.
 */
fun TextStyle.withBurmeseLineHeight(text: String): TextStyle =
    if (text.any { it in '\u1000'..'\u109F' }) {
        val targetLineHeight = when {
            fontSize.value >= 16f -> 32.sp
            fontSize.value >= 13f -> 30.sp
            else -> 24.sp
        }
        copy(
            lineHeight = targetLineHeight,
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        )
    } else {
        this
    }

/**
 * Persona palette, animated on persona change. Every property has its own backing [State], so
 * a fade only invalidates the scopes that read it (ideally while drawing), not the whole tree.
 */
@Stable
class WaifuColors internal constructor(
    primary: State<Color>,
    secondary: State<Color>,
    emphasis: State<Color>,
    glow: State<Color>,
    glowSoft: State<Color>,
    emphasisGlow: State<Color>,
    background: State<Color>,
    surface: State<Color>,
    panelBg: State<Color>,
    panelBorder: State<Color>,
    inkPrimary: State<Color>,
    inkMuted: State<Color>,
    gridMajor: State<Color>,
    gridFine: State<Color>,
    chipBg: State<Color>,
    chipText: State<Color>,
    chipBorder: State<Color>,
    private val personaGlassTop: State<Color>,
    private val personaGlassBottom: State<Color>,
) {
    val primary by primary
    val secondary by secondary
    val emphasis by emphasis
    val glow by glow
    val glowSoft by glowSoft
    val emphasisGlow by emphasisGlow
    val background by background
    val surface by surface
    val panelBg by panelBg
    val panelBorder by panelBorder
    val inkPrimary by inkPrimary
    val inkMuted by inkMuted
    val gridMajor by gridMajor
    val gridFine by gridFine
    val chipBg by chipBg
    val chipText by chipText
    val chipBorder by chipBorder

    /** Glass colours for a fixed [tint], or the active persona's own glass when it is null. */
    fun glassTop(tint: GlassTint?): Color = tint?.top ?: personaGlassTop.value
    fun glassBottom(tint: GlassTint?): Color = tint?.bottom ?: personaGlassBottom.value
    fun glassBorder(tint: GlassTint?): Color = tint?.border ?: panelBorder
}

val LocalWaifuColors = staticCompositionLocalOf<WaifuColors> {
    error("LocalWaifuColors is missing: wrap the content in ProjectWaifuTheme")
}

/** Dark cyberpunk theme for [persona]. Switching persona cross-fades [LocalWaifuColors]. */
@Composable
fun ProjectWaifuTheme(
    persona: WaifuPersona,
    content: @Composable () -> Unit,
) {
    val colors = rememberWaifuColors(persona)
    MaterialTheme(
        colorScheme = remember(persona) { persona.toColorScheme() },
        typography = WaifuTypography,
    ) {
        CompositionLocalProvider(
            LocalWaifuColors provides colors,
            LocalContentColor provides colors.inkPrimary,
            content = content,
        )
    }
}

@Composable
private fun rememberWaifuColors(persona: WaifuPersona): WaifuColors {
    val primary = fadeTo(persona.primaryAccent, "primary")
    val secondary = fadeTo(persona.secondaryAccent, "secondary")
    val emphasis = fadeTo(persona.emphasis, "emphasis")
    val glow = fadeTo(persona.glow, "glow")
    val glowSoft = fadeTo(persona.glowSoft, "glowSoft")
    val emphasisGlow = fadeTo(persona.emphasisGlow, "emphasisGlow")
    val background = fadeTo(persona.bg, "background")
    val surface = fadeTo(persona.surface, "surface")
    val panelBg = fadeTo(persona.panelBg, "panelBg")
    val panelBorder = fadeTo(persona.panelBorder, "panelBorder")
    val inkPrimary = fadeTo(persona.inkPrimary, "inkPrimary")
    val inkMuted = fadeTo(persona.inkMuted, "inkMuted")
    val gridMajor = fadeTo(persona.gridMajor, "gridMajor")
    val gridFine = fadeTo(persona.gridFine, "gridFine")
    val chipBg = fadeTo(persona.chipBg, "chipBg")
    val chipText = fadeTo(persona.chipText, "chipText")
    val chipBorder = fadeTo(persona.chipBorder, "chipBorder")
    val glassTop = fadeTo(persona.glass.top, "glassTop")
    val glassBottom = fadeTo(persona.glass.bottom, "glassBottom")
    return remember(
        primary,
        secondary,
        emphasis,
        glow,
        glowSoft,
        emphasisGlow,
        background,
        surface,
        panelBg,
        panelBorder,
        inkPrimary,
        inkMuted,
        gridMajor,
        gridFine,
        chipBg,
        chipText,
        chipBorder,
        glassTop,
        glassBottom,
    ) {
        WaifuColors(
            primary = primary,
            secondary = secondary,
            emphasis = emphasis,
            glow = glow,
            glowSoft = glowSoft,
            emphasisGlow = emphasisGlow,
            background = background,
            surface = surface,
            panelBg = panelBg,
            panelBorder = panelBorder,
            inkPrimary = inkPrimary,
            inkMuted = inkMuted,
            gridMajor = gridMajor,
            gridFine = gridFine,
            chipBg = chipBg,
            chipText = chipText,
            chipBorder = chipBorder,
            personaGlassTop = glassTop,
            personaGlassBottom = glassBottom,
        )
    }
}

@Composable
private fun fadeTo(target: Color, label: String): State<Color> =
    animateColorAsState(targetValue = target, animationSpec = tween(PERSONA_FADE_MS), label = label)

private fun WaifuPersona.toColorScheme(): ColorScheme = darkColorScheme(
    primary = primaryAccent,
    onPrimary = bg,
    primaryContainer = chipBg,
    onPrimaryContainer = chipText,
    secondary = secondaryAccent,
    onSecondary = bg,
    tertiary = emphasis,
    onTertiary = bg,
    background = bg,
    onBackground = inkPrimary,
    surface = surface,
    onSurface = inkPrimary,
    surfaceVariant = chipBg,
    onSurfaceVariant = inkMuted,
    surfaceContainerHigh = surface,
    surfaceContainerHighest = chipBg,
    outline = panelBorder,
    error = WaifuPalette.DangerText,
    onError = bg,
)
