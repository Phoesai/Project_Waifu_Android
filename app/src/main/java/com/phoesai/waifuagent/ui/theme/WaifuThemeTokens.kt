package com.phoesai.waifuagent.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Centralized color tokens synced with Project_Waifu (03) `src/index.css`.
 * Prefer reading animated persona colors from [LocalWaifuColors.current] inside composables.
 */
object WaifuThemeTokens {
    // Alice (golden-integrity) base tokens
    val AliceBg = Color(0xFF050B14)
    val AliceSurface = Color(0xFF071322)
    val AlicePanel = Color(0xD905111D) // rgba(5,17,29,0.85)
    val AliceBorder = Color(0x5906B6D4) // rgba(6,182,212,0.35)
    val AlicePrimary = Color(0xFF06B6D4)
    val AliceEmphasis = Color(0xFFE5B842)
    val AliceGlow = Color(0x6606B6D4) // rgba(6,182,212,0.40)
    val AliceGoldGlow = Color(0x73E5B842) // rgba(229,184,66,0.45)
    val AliceGridMajor = Color(0x1406B6D4) // rgba(6,182,212,0.08)
    val AliceGridFine = Color(0x0806B6D4) // rgba(6,182,212,0.03)

    // Zero Two (crimson-darling — warm orange/amber switch)
    val ZeroTwoBg = Color(0xFF140508)
    val ZeroTwoSurface = Color(0xFF22080F)
    val ZeroTwoPanel = Color(0xE022080F) // rgba(34,8,15,0.88)
    val ZeroTwoBorder = Color(0x73FF6B35) // rgba(255,107,53,0.45)
    val ZeroTwoPrimary = Color(0xFFFF6B35)
    val ZeroTwoEmphasis = Color(0xFFFFA043)
    val ZeroTwoSecondary = Color(0xFFFF70A6)
    val ZeroTwoText = Color(0xFFFFF1F2)
    val ZeroTwoMuted = Color(0xFFFDA4AF)
    val ZeroTwoGridMajor = Color(0x17FF6B35) // rgba(255,107,53,0.09)
    val ZeroTwoGridFine = Color(0x08FFA043) // rgba(255,160,67,0.03)

    // Mikasa (steel-guardian)
    val MikasaBg = Color(0xFF0D1117)
    val MikasaSurface = Color(0xFF161B22)
    val MikasaPanel = Color(0xE6161B22) // rgba(22,27,34,0.90)
    val MikasaBorder = Color(0x59CBD5E1) // rgba(203,213,225,0.35)
    val MikasaPrimary = Color(0xFFCBD5E1)
    val MikasaAccent = Color(0xFF94A3B8)
    val MikasaEmphasis = Color(0xFFF8FAFC)
    val MikasaGridMajor = Color(0x12CBD5E1) // rgba(203,213,225,0.07)
    val MikasaGridFine = Color(0x08CBD5E1) // rgba(203,213,225,0.03)

    // Shared / backwards-compatible aliases remapped to 03 tokens
    val OledBackground = AliceBg
    val MidnightBg = AliceBg
    val MidnightSurface = AliceSurface
    val MidnightSurfaceGlass = AlicePanel
    val MidnightSurfaceTop = Color(0xD9071322)
    val MidnightAnswer = Color(0xFF0A1D33)
    val MidnightGrid = AliceGridMajor
    val GlassBorderLight = Color(0x33FFFFFF)

    val CyanPrimary = AlicePrimary
    val CyanBorder = AliceBorder

    val GoldHighlight = AliceEmphasis
    val GoldBorder = AliceGoldGlow

    val CrimsonPrimary = ZeroTwoPrimary
    val CrimsonBorder = ZeroTwoBorder
    val CrimsonGrid = ZeroTwoGridMajor

    val MikasaSlate = MikasaAccent

    val InkPrimary = Color(0xFFF1F5F9)
    val InkSecondary = MikasaAccent
    val InkMuted = Color(0xFF7C8DA3)
    val Success = Color(0xFF10B981)
    val Warning = AliceEmphasis
    val Danger = Color(0xFFEF4444)
    val DangerText = Color(0xFFFCA5A5)
}
