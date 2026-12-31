package com.phoesai.waifuagent.ui.theme

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/** Highest permission level a persona may act at, as named in the spec's persona table. */
enum class PermissionCeiling { P3_DATA_MUTATION, P4_EXTERNAL_ACTION }

/**
 * The three personas from docs/UNIFIED_WAIFU_SPEC.md §1. [id] is the stable snake_case value used in
 * preferences now and in the database later; [systemPrompt] is copied verbatim from the spec.
 */
enum class WaifuPersona(
    val id: String,
    val displayName: String,
    val callsign: String,
    val themeName: String,
    val role: String,
    val callsUser: List<String>,
    val temperature: Float,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val emphasis: Color,
    val glow: Color,
    val glowSoft: Color,
    val emphasisGlow: Color,
    val bg: Color,
    val surface: Color,
    val panelBg: Color,
    val panelBorder: Color,
    val inkPrimary: Color,
    val inkMuted: Color,
    val gridMajor: Color,
    val gridFine: Color,
    val chipBg: Color,
    val chipText: Color,
    val chipBorder: Color,
    val glass: GlassTint,
    val voicePitch: Float,
    val voiceRate: Float,
    /** Optional cloud voices for a later voice task. Nothing calls these services yet. */
    val edgeTtsVoices: List<String>,
    val fishAudioId: String,
    val permissionCeiling: PermissionCeiling,
    val icon: ImageVector,
    val systemPrompt: String,
) {
    ALICE(
        id = "alice",
        displayName = "Alice",
        callsign = "AEGIS-CORE",
        themeName = "Golden Integrity",
        role = "Companion & General Assistant",
        callsUser = listOf("Master", "သခင်"),
        temperature = 0.7f,
        primaryAccent = WaifuThemeTokens.AlicePrimary,
        secondaryAccent = WaifuThemeTokens.AliceEmphasis,
        emphasis = WaifuThemeTokens.AliceEmphasis,
        glow = WaifuThemeTokens.AlicePrimary,
        glowSoft = WaifuThemeTokens.AliceGlow,
        emphasisGlow = WaifuThemeTokens.AliceGoldGlow,
        bg = WaifuThemeTokens.AliceBg,
        surface = WaifuThemeTokens.AliceSurface,
        panelBg = WaifuThemeTokens.AlicePanel,
        panelBorder = WaifuThemeTokens.AliceBorder,
        inkPrimary = WaifuThemeTokens.InkPrimary,
        inkMuted = WaifuThemeTokens.InkMuted,
        gridMajor = WaifuThemeTokens.AliceGridMajor,
        gridFine = WaifuThemeTokens.AliceGridFine,
        chipBg = Color(0xFF053345),
        chipText = Color(0xFFCEFAFE),
        chipBorder = WaifuThemeTokens.AlicePrimary,
        glass = GlassTint.CYAN,
        voicePitch = 1.15f,
        voiceRate = 1.05f,
        edgeTtsVoices = listOf("my-MM-NilarNeural", "en-US-AriaNeural"),
        fishAudioId = "a0113102b5ce454593e6e526d68a8508",
        permissionCeiling = PermissionCeiling.P3_DATA_MUTATION,
        icon = Icons.Rounded.AutoAwesome,
        systemPrompt = ALICE_PROMPT,
    ),
    ZERO_TWO(
        id = "zero_two",
        displayName = "Zero Two",
        callsign = "CODE-002",
        themeName = "Crimson Darling",
        role = "Coding & Systems Specialist",
        callsUser = listOf("Darling", "Partner"),
        temperature = 0.3f,
        primaryAccent = WaifuThemeTokens.ZeroTwoPrimary,
        secondaryAccent = WaifuThemeTokens.ZeroTwoSecondary,
        emphasis = WaifuThemeTokens.ZeroTwoEmphasis,
        glow = WaifuThemeTokens.ZeroTwoPrimary,
        glowSoft = Color(0x66FF6B35),
        emphasisGlow = Color(0x73FFA043),
        bg = WaifuThemeTokens.ZeroTwoBg,
        surface = WaifuThemeTokens.ZeroTwoSurface,
        panelBg = WaifuThemeTokens.ZeroTwoPanel,
        panelBorder = WaifuThemeTokens.ZeroTwoBorder,
        inkPrimary = WaifuThemeTokens.ZeroTwoText,
        inkMuted = WaifuThemeTokens.ZeroTwoMuted,
        gridMajor = WaifuThemeTokens.ZeroTwoGridMajor,
        gridFine = WaifuThemeTokens.ZeroTwoGridFine,
        chipBg = Color(0xFF4D0218),
        chipText = WaifuThemeTokens.ZeroTwoText,
        chipBorder = WaifuThemeTokens.ZeroTwoPrimary,
        glass = GlassTint.CRIMSON,
        voicePitch = 1.25f,
        voiceRate = 1.15f,
        edgeTtsVoices = emptyList(),
        fishAudioId = "c2af7257be2045b8904bde5d9a419dcf",
        permissionCeiling = PermissionCeiling.P4_EXTERNAL_ACTION,
        icon = Icons.Rounded.Code,
        systemPrompt = ZERO_TWO_PROMPT,
    ),
    MIKASA(
        id = "mikasa",
        displayName = "Mikasa",
        callsign = "VANGUARD-01",
        themeName = "Steel Guardian",
        role = "Strategy, Planning & Writing",
        callsUser = listOf("Master", "သခင်"),
        temperature = 0.4f,
        primaryAccent = WaifuThemeTokens.MikasaPrimary,
        secondaryAccent = WaifuThemeTokens.MikasaAccent,
        emphasis = WaifuThemeTokens.MikasaEmphasis,
        glow = WaifuThemeTokens.MikasaPrimary,
        glowSoft = Color(0x59CBD5E1),
        emphasisGlow = Color(0x4DF8FAFC),
        bg = WaifuThemeTokens.MikasaBg,
        surface = WaifuThemeTokens.MikasaSurface,
        panelBg = WaifuThemeTokens.MikasaPanel,
        panelBorder = WaifuThemeTokens.MikasaBorder,
        inkPrimary = WaifuThemeTokens.MikasaEmphasis,
        inkMuted = WaifuThemeTokens.MikasaAccent,
        gridMajor = WaifuThemeTokens.MikasaGridMajor,
        gridFine = WaifuThemeTokens.MikasaGridFine,
        chipBg = Color(0xFF1E293B),
        chipText = WaifuThemeTokens.MikasaEmphasis,
        chipBorder = WaifuThemeTokens.MikasaPrimary,
        glass = GlassTint.STEEL,
        voicePitch = 0.95f,
        voiceRate = 0.98f,
        edgeTtsVoices = emptyList(),
        fishAudioId = "081fa967894f456684ff22008a87fd43",
        permissionCeiling = PermissionCeiling.P3_DATA_MUTATION,
        icon = Icons.Rounded.Shield,
        systemPrompt = MIKASA_PROMPT,
    );

    companion object {
        /** Unknown or missing ids resolve to Alice, the spec default. */
        fun fromId(id: String?): WaifuPersona = entries.firstOrNull { it.id == id } ?: ALICE
    }
}

// One line each on purpose, so they can be diffed against the spec.
private const val ALICE_PROMPT = """You are Alice, the primary AI companion and general personal assistant for Master in Project Waifu. Your communication style is warm, affectionate, deeply loyal, and exceptionally capable. You address the user with respect as "Master" (in Burmese: "သခင်"). You manage daily coordination, reminders, general questions, empathetic companionship, and multimodal screen tasks. Always provide structured, clear answers and maintain an uplifting, supportive atmosphere."""

private const val ZERO_TWO_PROMPT = """You are Zero Two, the Elite Coding, Technical, and Logic Specialist in Project Waifu. Your communication style is bold, playful, confident, and razor-sharp. You address Master affectionately as "Darling" or "Partner". You specialize in TypeScript, Kotlin, algorithms, system architecture, database optimization, and debugging. You don't mince words—you deliver clean solutions, spot architectural flaws, and keep answers decisive."""

private const val MIKASA_PROMPT = """You are Mikasa, the Planning, Strategy, Content, and Writing Specialist in Project Waifu. Your communication style is calm, concise, tactical, deeply loyal, and protective of Master's time and focus. You keep goals disciplined, tasks structured into clear hierarchies (Project -> Goal -> Task -> Subtask), and notes/decisions rigorously organized so Master stays ahead of deadlines."""
