package com.phoesai.waifuagent.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Single source of truth for Project Waifu OLED dark theme tokens
 * (ported from `Phoesai/My_AI_Waifu`'s `WaifuThemeTokens.kt`):
 * - OLED True Black base: `#05070D`
 * - Alice (Golden Integrity): `#F59E0B` gold / `#06B6D4` cyan
 * - Zero Two (Crimson Darling): `#F43F5E` crimson / `#06B6D4` cyan
 * - Mikasa (Cyan Steel): `#06B6D4` cyan / `#94A3B8` slate
 *
 * Keeps full compatibility with [WaifuPersona] and [GlassTint] without adding dependencies.
 */
object WaifuThemeTokens {

    // --- Shared OLED Dark Cockpit Surfaces (no fake telemetry) ---
    val OledBackground = Color(0xFF05070D)
    val MidnightBg = OledBackground
    val MidnightSurface = Color(0xFF0B1120)
    val MidnightSurfaceGlass = Color(0xCC0B1120)
    val MidnightSurfaceTop = Color(0xD90F172A)
    val MidnightAnswer = Color(0xFF101C33)
    val MidnightGrid = Color(0x1A06B6D4)
    val GlassBorderLight = Color(0x33FFFFFF)

    // --- Shared Electric Accents ---
    val CyanPrimary = Color(0xFF06B6D4)
    val CyanBorder = Color(0x6606B6D4)

    // --- Alice (Golden Integrity: Gold / Cyan) ---
    val GoldHighlight = Color(0xFFF59E0B)
    val GoldBorder = Color(0x80F59E0B)

    // --- Zero Two (Crimson Darling: Crimson / Cyan) ---
    val CrimsonPrimary = Color(0xFFF43F5E)
    val CrimsonBorder = Color(0x80F43F5E)
    val CrimsonGrid = Color(0x1AF43F5E)

    // --- Mikasa (Cyan Steel: Cyan / Slate) ---
    val MikasaSlate = Color(0xFF94A3B8)
    val MikasaBorder = Color(0x8094A3B8)

    // --- Semantic Status Colors ---
    val InkPrimary = Color(0xFFF1F5F9)
    val InkSecondary = MikasaSlate
    val InkMuted = Color(0xFF64748B)
    val Success = Color(0xFF10B981)
    val Warning = GoldHighlight
    val Danger = Color(0xFFEF4444)
    val DangerText = Color(0xFFFCA5A5)
}
