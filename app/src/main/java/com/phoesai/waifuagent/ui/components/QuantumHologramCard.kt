package com.phoesai.waifuagent.ui.components

import android.animation.ValueAnimator
import android.os.Debug
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoesai.waifuagent.service.HologramState
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import com.phoesai.waifuagent.ui.theme.WaifuThemeTokens
import com.phoesai.waifuagent.ui.theme.liquidGlass
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Honest runtime telemetry snapshot sampled directly from the Android/JVM process.
 * Zero fake temperatures, fake sync percentages, or simulated analyser readouts.
 */
data class RuntimeTelemetry(
    val heapUsedMb: Float,
    val heapMaxMb: Float,
    val nativeRssMb: Float,
    val voiceEngineLabel: String,
    val isVoiceReady: Boolean,
)

private fun readRuntimeTelemetry(voiceEngineReady: Boolean, voiceLanguageTag: String): RuntimeTelemetry {
    val rt = Runtime.getRuntime()
    val usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024f * 1024f)
    val maxMb = rt.maxMemory() / (1024f * 1024f)
    val nativeMb = Debug.getNativeHeapAllocatedSize() / (1024f * 1024f)
    return RuntimeTelemetry(
        heapUsedMb = usedMb,
        heapMaxMb = maxMb.coerceAtLeast(1f),
        nativeRssMb = nativeMb,
        voiceEngineLabel = if (voiceEngineReady) "READY ($voiceLanguageTag)" else "NOT READY",
        isVoiceReady = voiceEngineReady,
    )
}

/**
 * `QuantumHologramCard` — Cyber OLED centerpiece card (Task F3.3).
 *
 * - Renders a rotating isometric 3D hologram cube reflecting the honest [HologramState]
 *   (`STANDBY`, `LISTENING`, `THINKING`, `SPEAKING`).
 * - Shows a tap-to-talk Burmese voice trigger pill.
 * - Displays **honest** runtime telemetry gauges (`HEAP MEM`, `NATIVE ALLOC`, `ACTIVE STATE`,
 *   `VOICE LINK`) sampled from the real JVM/Android process every 2 seconds.
 */
@Composable
fun QuantumHologramCard(
    persona: WaifuPersona,
    hologramState: HologramState,
    voiceEngineReady: Boolean,
    voiceLanguageTag: String = "my-MM",
    onCubeTap: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var telemetry by remember(voiceEngineReady, voiceLanguageTag) {
        mutableStateOf(readRuntimeTelemetry(voiceEngineReady, voiceLanguageTag))
    }

    LaunchedEffect(voiceEngineReady, voiceLanguageTag) {
        while (true) {
            telemetry = readRuntimeTelemetry(voiceEngineReady, voiceLanguageTag)
            delay(2_000L)
        }
    }

    val stateColor = when (hologramState) {
        HologramState.STANDBY -> persona.primaryAccent
        HologramState.LISTENING -> WaifuThemeTokens.Success
        HologramState.THINKING -> persona.secondaryAccent
        HologramState.SPEAKING -> WaifuThemeTokens.CrimsonPrimary
    }

    val animEnabled = remember { ValueAnimator.areAnimatorsEnabled() }
    val rotationAngle = if (animEnabled) {
        val transition = rememberInfiniteTransition(label = "hologram_cube")
        val period = when (hologramState) {
            HologramState.STANDBY -> 12_000
            HologramState.LISTENING -> 4_500
            HologramState.THINKING -> 2_800
            HologramState.SPEAKING -> 3_800
        }
        val angle by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = period, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "cube_angle",
        )
        angle
    } else {
        0.55f
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .liquidGlass(accentColor = stateColor, cornerRadius = 16.dp)
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(stateColor.copy(alpha = 0.18f))
                    .border(1.dp, stateColor.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "${persona.displayName.uppercase()} CORE",
                    color = stateColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.8.sp,
                )
            }
            Text(
                text = "3D QUANTUM HOLOGRAM",
                color = WaifuThemeTokens.InkSecondary,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.sp,
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(WaifuThemeTokens.Success.copy(alpha = 0.15f))
                    .border(1.dp, WaifuThemeTokens.Success.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Text(
                    text = hologramState.label,
                    color = stateColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }

        // Rotating 3D Cube Canvas
        Box(
            modifier = Modifier
                .size(156.dp)
                .clip(CircleShape)
                .clickable(onClick = onCubeTap),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(156.dp)) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val radius = size.minDimension * 0.28f
                val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                // Outer orbital ring
                drawCircle(
                    color = stateColor.copy(alpha = 0.30f),
                    radius = size.minDimension * 0.44f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.dp.toPx(), pathEffect = dash),
                )
                // Inner core halo
                drawCircle(
                    color = stateColor.copy(alpha = 0.16f),
                    radius = size.minDimension * 0.32f,
                    center = Offset(cx, cy),
                )

                val cosA = cos(rotationAngle)
                val sinA = sin(rotationAngle)
                val cosT = cos(0.48f)
                val sinT = sin(0.48f)

                val px = FloatArray(8)
                val py = FloatArray(8)
                for (i in 0 until 8) {
                    val v = CUBE_VERTICES[i]
                    val x1 = v[0] * cosA - v[2] * sinA
                    val z1 = v[0] * sinA + v[2] * cosA
                    val y1 = v[1] * cosT - z1 * sinT
                    px[i] = cx + x1 * radius
                    py[i] = cy + y1 * radius
                }
                for (i in CUBE_EDGES.indices) {
                    val a = CUBE_EDGES[i][0]
                    val b = CUBE_EDGES[i][1]
                    val edgeColor = if (i < 4) persona.secondaryAccent else persona.primaryAccent
                    drawLine(
                        color = edgeColor.copy(alpha = 0.92f),
                        start = Offset(px[a], py[a]),
                        end = Offset(px[b], py[b]),
                        strokeWidth = 1.8.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                // Center dot
                drawCircle(
                    color = stateColor,
                    radius = 5.dp.toPx(),
                    center = Offset(cx, cy),
                )
            }
        }

        // Tap-to-talk trigger pill
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(WaifuThemeTokens.MidnightSurfaceGlass)
                .border(1.dp, stateColor.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                .clickable(onClick = onCubeTap)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(stateColor),
            )
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Rounded.Mic,
                contentDescription = null,
                tint = WaifuThemeTokens.InkPrimary,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "TAP CUBE FOR BURMESE VOICE",
                color = WaifuThemeTokens.InkPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 0.6.sp,
            )
        }

        // Honest live runtime telemetry gauges
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TelemetryGaugeTile(
                label = "HEAP MEM",
                value = "${telemetry.heapUsedMb.roundToInt()}M",
                subtext = "/ ${telemetry.heapMaxMb.roundToInt()}M MAX",
                fraction = (telemetry.heapUsedMb / telemetry.heapMaxMb).coerceIn(0f, 1f),
                accent = persona.primaryAccent,
                modifier = Modifier.weight(1f),
            )
            TelemetryGaugeTile(
                label = "NATIVE",
                value = "${telemetry.nativeRssMb.roundToInt()}M",
                subtext = "ALLOCATED",
                fraction = (telemetry.nativeRssMb / 256f).coerceIn(0f, 1f),
                accent = persona.secondaryAccent,
                modifier = Modifier.weight(1f),
            )
            TelemetryGaugeTile(
                label = "VOICE LINK",
                value = if (telemetry.isVoiceReady) "READY" else "OFF",
                subtext = voiceLanguageTag,
                fraction = if (telemetry.isVoiceReady) 1f else 0.1f,
                accent = if (telemetry.isVoiceReady) WaifuThemeTokens.Success else WaifuThemeTokens.Warning,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun TelemetryGaugeTile(
    label: String,
    value: String,
    subtext: String,
    fraction: Float,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(WaifuThemeTokens.MidnightSurfaceGlass)
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            color = WaifuThemeTokens.InkSecondary,
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.5.sp,
        )
        Box(
            modifier = Modifier.size(44.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(44.dp)) {
                val stroke = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
                drawArc(
                    color = accent.copy(alpha = 0.18f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = stroke,
                )
                drawArc(
                    color = accent,
                    startAngle = -90f,
                    sweepAngle = 360f * fraction,
                    useCenter = false,
                    style = stroke,
                )
            }
            Text(
                text = value,
                color = WaifuThemeTokens.InkPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            )
        }
        Text(
            text = subtext,
            color = WaifuThemeTokens.InkMuted,
            fontSize = 8.sp,
            fontFamily = FontFamily.Monospace,
        )
    }
}

private val CUBE_VERTICES = arrayOf(
    floatArrayOf(-1f, -1f, -1f),
    floatArrayOf(1f, -1f, -1f),
    floatArrayOf(1f, 1f, -1f),
    floatArrayOf(-1f, 1f, -1f),
    floatArrayOf(-1f, -1f, 1f),
    floatArrayOf(1f, -1f, 1f),
    floatArrayOf(1f, 1f, 1f),
    floatArrayOf(-1f, 1f, 1f),
)

private val CUBE_EDGES = arrayOf(
    intArrayOf(0, 1), intArrayOf(1, 2), intArrayOf(2, 3), intArrayOf(3, 0),
    intArrayOf(4, 5), intArrayOf(5, 6), intArrayOf(6, 7), intArrayOf(7, 4),
    intArrayOf(0, 4), intArrayOf(1, 5), intArrayOf(2, 6), intArrayOf(3, 7),
)
