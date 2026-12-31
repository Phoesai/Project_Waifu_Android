package com.phoesai.waifuagent.ui.components

import com.phoesai.waifuagent.ui.theme.WaifuThemeTokens
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoesai.waifuagent.data.voice.SttState
import com.phoesai.waifuagent.ui.theme.LocalWaifuColors
import com.phoesai.waifuagent.ui.theme.MinTouchTarget
import com.phoesai.waifuagent.ui.theme.WaifuPalette
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.flow.collectLatest

/**
 * Unified avatar border state covering the 8 [AICoreState] HUD states plus foreground [TRANSCRIBING].
 */
enum class AvatarRingState(val label: String) {
    IDLE("Idle"),
    LISTENING("Listening"),
    TRANSCRIBING("Transcribing"),
    THINKING("Thinking"),
    SPEAKING("Speaking"),
    EXECUTING("Executing"),
    WAITING_APPROVAL("Waiting for approval"),
    SUCCESS("Success"),
    ERROR("Error");

    fun primaryColor(persona: WaifuPersona): Color = when (this) {
        IDLE -> persona.primaryAccent
        LISTENING -> persona.glow
        TRANSCRIBING -> WaifuPalette.Warning
        THINKING -> WaifuPalette.Warning
        SPEAKING -> persona.primaryAccent
        EXECUTING -> WaifuThemeTokens.ZeroTwoPrimary
        WAITING_APPROVAL -> WaifuPalette.Warning
        SUCCESS -> WaifuPalette.Success
        ERROR -> WaifuPalette.Danger
    }

    fun secondaryColor(persona: WaifuPersona): Color = when (this) {
        IDLE -> persona.secondaryAccent
        LISTENING -> persona.primaryAccent
        TRANSCRIBING -> persona.secondaryAccent
        THINKING -> persona.secondaryAccent
        SPEAKING -> persona.glow
        EXECUTING -> persona.secondaryAccent
        WAITING_APPROVAL -> persona.secondaryAccent
        SUCCESS -> persona.primaryAccent
        ERROR -> WaifuPalette.DangerText
    }

    companion object {
        fun from(hudState: AICoreState, sttState: SttState): AvatarRingState = when {
            sttState is SttState.Transcribing -> TRANSCRIBING
            sttState is SttState.Listening -> LISTENING
            else -> when (hudState) {
                AICoreState.IDLE -> IDLE
                AICoreState.LISTENING -> LISTENING
                AICoreState.THINKING -> THINKING
                AICoreState.SPEAKING -> SPEAKING
                AICoreState.EXECUTING -> EXECUTING
                AICoreState.WAITING_APPROVAL -> WAITING_APPROVAL
                AICoreState.SUCCESS -> SUCCESS
                AICoreState.ERROR -> ERROR
            }
        }
    }
}

private const val AVATAR_TWO_PI = (2 * PI).toFloat()
private const val AVATAR_MIN_FRAME_NANOS = 10_000_000L // caps 120 Hz displays to ~60 fps
private const val AVATAR_CLOCK_WRAP = 600f

/**
 * Messenger-style compact profile avatar badge with an AI-inspired rotating sweep arc and subtle
 * pulse ring mapped to [persona] and [ringState]. Pure Compose (`Canvas`/`drawWithCache` +
 * `graphicsLayer`) with no character sprites, no WebP/PNG art, and no 3D assets.
 *
 * Zero per-frame allocations inside `DrawScope`: brushes and strokes are cached in `drawWithCache`,
 * and rotation/scale/alpha updates happen on GPU layers.
 */
@Composable
fun PersonaAvatarBadge(
    persona: WaifuPersona,
    ringState: AvatarRingState,
    modifier: Modifier = Modifier,
    badgeSize: Dp = 44.dp,
    useMonogram: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val colors = LocalWaifuColors.current
    val haptics = LocalHapticFeedback.current
    val motion = remember { AvatarRingMotion(ringState) }
    val currentState by rememberUpdatedState(ringState)

    val ringPrimary by animateColorAsState(
        targetValue = ringState.primaryColor(persona),
        animationSpec = tween(280),
        label = "avatarRingPrimary",
    )
    val ringSecondary by animateColorAsState(
        targetValue = ringState.secondaryColor(persona),
        animationSpec = tween(280),
        label = "avatarRingSecondary",
    )

    LaunchedEffect(motion) {
        val durationScale = coroutineContext[MotionDurationScale]
        snapshotFlow { durationScale?.scaleFactor == 0f }.collectLatest { animationsOff ->
            if (animationsOff) {
                snapshotFlow { currentState }.collect(motion::showStill)
            } else {
                var last = withFrameNanos { it }
                while (true) {
                    withFrameNanos { now ->
                        if (now - last >= AVATAR_MIN_FRAME_NANOS) {
                            motion.advance((now - last) / 1e9f, currentState)
                            last = now
                        }
                    }
                }
            }
        }
    }

    val coreSize = badgeSize * 0.78f
    val description = "${persona.displayName}, ${ringState.label}"
    val rootModifier = modifier
        .sizeIn(
            minWidth = if (onClick != null) MinTouchTarget else badgeSize,
            minHeight = if (onClick != null) MinTouchTarget else badgeSize,
        )
        .semantics(mergeDescendants = true) { contentDescription = description }
        .then(
            if (onClick != null) {
                Modifier
                    .clip(CircleShape)
                    .clickable(role = Role.Button) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick()
                    }
            } else {
                Modifier
            },
        )

    Box(modifier = rootModifier, contentAlignment = Alignment.Center) {
        // Subtle expanding/breathing pulse ring driven purely via graphicsLayer.
        Spacer(
            modifier = Modifier
                .size(badgeSize)
                .graphicsLayer {
                    scaleX = motion.pulseScale
                    scaleY = motion.pulseScale
                    alpha = motion.pulseAlpha
                }
                .drawWithCache {
                    val strokeWidth = 1.5.dp.toPx()
                    val stroke = Stroke(width = strokeWidth)
                    val radius = (size.minDimension - strokeWidth) / 2f
                    val center = Offset(size.width / 2f, size.height / 2f)
                    onDrawBehind {
                        drawCircle(
                            color = ringPrimary,
                            radius = radius,
                            center = center,
                            style = stroke,
                        )
                    }
                },
        )

        // Rotating sweep arc cached once per size/color; GPU handles rotationZ with zero redraw.
        Spacer(
            modifier = Modifier
                .size(badgeSize)
                .graphicsLayer {
                    rotationZ = motion.angleDeg
                    alpha = motion.arcAlpha
                }
                .drawWithCache {
                    val strokeWidth = 2.4.dp.toPx()
                    val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    val inset = strokeWidth / 2f
                    val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                    val topLeft = Offset(inset, inset)
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val sweepBrush = Brush.sweepGradient(
                        0.0f to ringPrimary.copy(alpha = 0.08f),
                        0.28f to ringPrimary.copy(alpha = 0.95f),
                        0.48f to ringSecondary.copy(alpha = 0.92f),
                        0.62f to Color.Transparent,
                        1.0f to ringPrimary.copy(alpha = 0.08f),
                        center = center,
                    )
                    val closedRingBrush = Brush.sweepGradient(
                        0.0f to ringPrimary,
                        0.5f to ringSecondary,
                        1.0f to ringPrimary,
                        center = center,
                    )
                    val trackColor = ringPrimary.copy(alpha = 0.16f)
                    val trackStroke = Stroke(width = 1.dp.toPx())
                    val trackRadius = (size.minDimension - strokeWidth) / 2f
                    onDrawBehind {
                        drawCircle(
                            color = trackColor,
                            radius = trackRadius,
                            center = center,
                            style = trackStroke,
                        )
                        if (motion.sweepDeg >= 359f) {
                            drawCircle(
                                brush = closedRingBrush,
                                radius = trackRadius,
                                center = center,
                                style = stroke,
                            )
                        } else {
                            drawArc(
                                brush = sweepBrush,
                                startAngle = 0f,
                                sweepAngle = motion.sweepDeg,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = stroke,
                            )
                            drawArc(
                                color = ringSecondary,
                                startAngle = 210f,
                                sweepAngle = 36f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = stroke,
                                alpha = 0.65f,
                            )
                        }
                    }
                },
        )

        // Inner circular avatar core (monogram or persona icon — no character sprites).
        Box(
            modifier = Modifier
                .size(coreSize)
                .clip(CircleShape)
                .background(colors.chipBg)
                .border(1.dp, ringPrimary.copy(alpha = 0.35f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (useMonogram) {
                Text(
                    text = persona.monogram(),
                    color = colors.chipText,
                    fontSize = (coreSize.value * 0.40f).sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            } else {
                Icon(
                    imageVector = persona.icon,
                    contentDescription = null,
                    tint = colors.chipText,
                    modifier = Modifier.size(coreSize * 0.56f),
                )
            }
        }
    }
}

private fun WaifuPersona.monogram(): String = when (this) {
    WaifuPersona.ALICE -> "A"
    WaifuPersona.ZERO_TWO -> "02"
    WaifuPersona.MIKASA -> "M"
}

@Stable
private class AvatarRingMotion(initial: AvatarRingState) {
    var angleDeg by mutableFloatStateOf(0f)
        private set
    var pulseScale by mutableFloatStateOf(1f)
        private set
    var pulseAlpha by mutableFloatStateOf(0.2f)
        private set
    var arcAlpha by mutableFloatStateOf(0.85f)
        private set
    var sweepDeg by mutableFloatStateOf(sweepFor(initial))
        private set

    private var clock = 0f
    private var currentSpeed = speedFor(initial)

    fun advance(elapsedSeconds: Float, state: AvatarRingState) {
        val dt = min(elapsedSeconds, 0.1f)
        val ease = 1f - exp(-7f * dt)
        clock = (clock + dt) % AVATAR_CLOCK_WRAP
        currentSpeed += (speedFor(state) - currentSpeed) * ease
        angleDeg = (angleDeg + currentSpeed * dt) % 360f

        val targetSweep = sweepFor(state)
        sweepDeg += (targetSweep - sweepDeg) * ease

        val wave = 0.5f + 0.5f * sin(clock * pulseFreqFor(state) * AVATAR_TWO_PI)
        pulseScale = when (state) {
            AvatarRingState.LISTENING -> 1f + 0.12f * wave
            AvatarRingState.SPEAKING -> 1f + 0.10f * wave
            AvatarRingState.TRANSCRIBING, AvatarRingState.THINKING -> 1f + 0.06f * wave
            AvatarRingState.EXECUTING -> 1f + 0.09f * wave
            AvatarRingState.WAITING_APPROVAL -> 1f + 0.08f * wave
            AvatarRingState.SUCCESS -> 1.03f
            AvatarRingState.ERROR -> 1.0f
            AvatarRingState.IDLE -> 1f + 0.03f * wave
        }
        pulseAlpha = when (state) {
            AvatarRingState.LISTENING -> 0.25f + 0.45f * (1f - wave)
            AvatarRingState.SPEAKING -> 0.22f + 0.40f * wave
            AvatarRingState.TRANSCRIBING, AvatarRingState.THINKING -> 0.18f + 0.28f * wave
            AvatarRingState.EXECUTING -> 0.30f + 0.38f * wave
            AvatarRingState.WAITING_APPROVAL -> 0.12f + 0.55f * wave
            AvatarRingState.SUCCESS -> 0.38f
            AvatarRingState.ERROR -> 0.45f * (if (wave > 0.5f) 1f else 0.35f)
            AvatarRingState.IDLE -> 0.10f + 0.10f * wave
        }
        arcAlpha = when (state) {
            AvatarRingState.WAITING_APPROVAL -> 0.45f + 0.50f * wave
            AvatarRingState.ERROR -> 0.70f + 0.30f * (if (wave > 0.5f) 1f else 0.2f)
            AvatarRingState.IDLE -> 0.72f
            else -> 0.96f
        }
    }

    /** Static representative state when the system "remove animations" toggle is active. */
    fun showStill(state: AvatarRingState) {
        angleDeg = -45f
        sweepDeg = sweepFor(state)
        pulseScale = if (state == AvatarRingState.LISTENING || state == AvatarRingState.SPEAKING) 1.06f else 1.0f
        pulseAlpha = if (state == AvatarRingState.IDLE) 0.16f else 0.40f
        arcAlpha = 0.90f
    }

    private fun speedFor(state: AvatarRingState): Float = when (state) {
        AvatarRingState.IDLE -> 24f
        AvatarRingState.LISTENING -> 85f
        AvatarRingState.TRANSCRIBING -> 160f
        AvatarRingState.THINKING -> 190f
        AvatarRingState.SPEAKING -> 110f
        AvatarRingState.EXECUTING -> 260f
        AvatarRingState.WAITING_APPROVAL -> 0f
        AvatarRingState.SUCCESS -> 18f
        AvatarRingState.ERROR -> 0f
    }

    private fun sweepFor(state: AvatarRingState): Float = when (state) {
        AvatarRingState.IDLE -> 150f
        AvatarRingState.LISTENING -> 210f
        AvatarRingState.TRANSCRIBING -> 180f
        AvatarRingState.THINKING -> 140f
        AvatarRingState.SPEAKING -> 240f
        AvatarRingState.EXECUTING -> 160f
        AvatarRingState.WAITING_APPROVAL -> 120f
        AvatarRingState.SUCCESS -> 360f
        AvatarRingState.ERROR -> 360f
    }

    private fun pulseFreqFor(state: AvatarRingState): Float = when (state) {
        AvatarRingState.IDLE -> 0.30f
        AvatarRingState.LISTENING -> 1.10f
        AvatarRingState.TRANSCRIBING -> 1.40f
        AvatarRingState.THINKING -> 1.50f
        AvatarRingState.SPEAKING -> 1.80f
        AvatarRingState.EXECUTING -> 2.40f
        AvatarRingState.WAITING_APPROVAL -> 0.80f
        AvatarRingState.SUCCESS -> 0.40f
        AvatarRingState.ERROR -> 1.20f
    }
}
