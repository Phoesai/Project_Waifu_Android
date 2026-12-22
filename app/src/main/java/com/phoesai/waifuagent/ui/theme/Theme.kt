package com.phoesai.waifuagent.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Cyberpunk palette (spec: bg #050b14, cyan #06b6d4, cyan-bright #00f0ff)
private val CyberBackground = Color(0xFF050B14)
private val CyberSurface = Color(0xFF071322)
private val CyberCyan = Color(0xFF06B6D4)
private val CyberCyanBright = Color(0xFF00F0FF)
private val CyberTextLight = Color(0xFFCEFAFE)

private val DarkColorScheme = darkColorScheme(
    background = CyberBackground,
    surface = CyberSurface,
    primary = CyberCyan,
    onPrimary = Color.Black,
    onBackground = CyberTextLight,
    onSurface = CyberTextLight,
    tertiary = CyberCyanBright
)

private val LightColorScheme = lightColorScheme(
    background = CyberBackground,
    surface = CyberSurface,
    primary = CyberCyan,
    onPrimary = Color.Black,
    onBackground = CyberTextLight,
    onSurface = CyberTextLight
)

/**
 * Forces a dark cyberpunk theme (default) for the P1-1 starter screen.
 * Per-persona theming (alice / zero_two / mikasa) is deferred to later tasks.
 */
@Composable
fun ProjectWaifuTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
