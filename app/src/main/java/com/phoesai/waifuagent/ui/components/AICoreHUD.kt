package com.phoesai.waifuagent.ui.components

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoesai.waifuagent.service.FloatingCubeHudState
import com.phoesai.waifuagent.ui.theme.LocalWaifuColors
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import com.phoesai.waifuagent.ui.theme.WaifuShapes
import com.phoesai.waifuagent.ui.theme.WaifuThemeTokens
import com.phoesai.waifuagent.ui.theme.WaifuType
import kotlinx.coroutines.flow.collectLatest
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** All 8 core states from the spec. SPEAKING has no colour of its own: it follows the active persona. */
enum class AICoreState(private val fixedColor: Color?) {
    IDLE(Color(0xFF22D3EE)),
    LISTENING(WaifuThemeTokens.AlicePrimary),
    THINKING(Color(0xFFFBBF24)),
    SPEAKING(null),
    EXECUTING(WaifuThemeTokens.ZeroTwoPrimary),
    WAITING_APPROVAL(Color(0xFFFBBF24)),
    SUCCESS(Color(0xFF10B981)),
    ERROR(Color(0xFFEF4444));

    val label: String = name.replace('_', ' ')

    fun color(persona: WaifuPersona): Color = fixedColor ?: persona.primaryAccent
}

/**
 * Maps an [AICoreState] onto its honest [FloatingCubeHudState] equivalent without inventing
 * simulated status.
 */
fun AICoreState.toFloatingCubeHudState(): FloatingCubeHudState = when (this) {
    AICoreState.LISTENING -> FloatingCubeHudState.LISTENING
    AICoreState.SPEAKING -> FloatingCubeHudState.SPEAKING
    AICoreState.THINKING, AICoreState.EXECUTING -> FloatingCubeHudState.THINKING
    AICoreState.IDLE,
    AICoreState.WAITING_APPROVAL,
    AICoreState.SUCCESS,
    AICoreState.ERROR,
    -> FloatingCubeHudState.STANDBY
}

private const val BAR_COUNT = 17
private const val CENTER_BAR = BAR_COUNT / 2
private const val TICK_COUNT = 72
private const val TWO_PI = (2 * PI).toFloat()

/** Halves 120 Hz panels to 60 fps. 60 and 90 Hz panels still draw every frame. */
private const val MIN_FRAME_NANOS = 10_000_000L

/** All rates below are whole multiples of 0.01 Hz, so wrapping the clock here is seamless. */
private const val CLOCK_WRAP_SECONDS = 600f

private val WaveformHeight = 44.dp

/**
 * F3 Hero Hologram Card wrapping [AICoreHUD] inside a chamfered `techBox(16.dp)` frame with
 * corner L-bracket ticks, slanted `techTag(8.dp)` persona ribbon, honest status pill,
 * `TAP FOR VOICE` button, and 3-dot status strip.
 */
@Composable
fun AICoreHeroCard(
    state: AICoreState,
    persona: WaifuPersona,
    statusBadgeText: String = "ONLINE",
    onTapForVoice: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    orbSize: Dp = 156.dp,
) {
    val colors = LocalWaifuColors.current
    val frameShape = WaifuShapes.techBox(16.dp)
    val ribbonShape = WaifuShapes.techTag(8.dp)
    val pillShape = RoundedCornerShape(999.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(frameShape)
            .background(colors.panelBg, frameShape)
            .border(1.dp, colors.panelBorder, frameShape)
            .drawBehind {
                // Corner L-bracket ticks in persona primary/emphasis
                val stroke = 2.dp.toPx()
                val len = 14.dp.toPx()
                val inset = 6.dp.toPx()
                val primary = persona.primaryAccent
                val emphasis = colors.emphasis

                // Top-left
                drawLine(primary, Offset(inset, inset), Offset(inset + len, inset), stroke)
                drawLine(primary, Offset(inset, inset), Offset(inset, inset + len), stroke)
                // Top-right
                drawLine(emphasis, Offset(size.width - inset, inset), Offset(size.width - inset - len, inset), stroke)
                drawLine(emphasis, Offset(size.width - inset, inset), Offset(size.width - inset, inset + len), stroke)
                // Bottom-left
                drawLine(emphasis, Offset(inset, size.height - inset), Offset(inset + len, size.height - inset), stroke)
                drawLine(emphasis, Offset(inset, size.height - inset), Offset(inset, size.height - inset - len), stroke)
                // Bottom-right
                drawLine(primary, Offset(size.width - inset, size.height - inset), Offset(size.width - inset - len, size.height - inset), stroke)
                drawLine(primary, Offset(size.width - inset, size.height - inset), Offset(size.width - inset, size.height - inset - len), stroke)
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Top Row: slanted persona CORE ribbon + label + honest status pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .background(persona.primaryAccent, ribbonShape)
                            .padding(horizontal = 12.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = "${persona.displayName.uppercase(Locale.US)} CORE",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF050B14),
                        )
                    }
                    Text(
                        text = state.label,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        color = colors.inkMuted,
                    )
                }

                Text(
                    text = statusBadgeText.uppercase(Locale.US),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.primary,
                    modifier = Modifier
                        .border(1.dp, colors.primary.copy(alpha = 0.65f), pillShape)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }

            // Center animated orb + waveform
            AICoreHUD(state = state, persona = persona, orbSize = orbSize)

            // TAP FOR VOICE pill button
            if (onTapForVoice != null) {
                Row(
                    modifier = Modifier
                        .clip(pillShape)
                        .background(persona.primaryAccent.copy(alpha = 0.14f), pillShape)
                        .border(1.dp, persona.primaryAccent, pillShape)
                        .clickable(onClick = onTapForVoice)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .background(persona.primaryAccent, CircleShape),
                    )
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = "Tap for voice",
                        tint = colors.inkPrimary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "TAP FOR VOICE",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.inkPrimary,
                    )
                }
            }

            // 3-dot status strip
            val stripText = when (state) {
                AICoreState.IDLE -> "STANDBY MODE"
                else -> state.label
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                repeat(3) { idx ->
                    Box(
                        modifier = Modifier
                            .size(4.dp)
                            .background(
                                if (idx == 1) persona.primaryAccent else colors.emphasis.copy(alpha = 0.7f),
                                CircleShape,
                            ),
                    )
                }
                Spacer(Modifier.width(2.dp))
                Text(
                    text = stripText,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    color = colors.inkMuted,
                )
            }

            // Recessed dashed visualizer bar at bottom
            val isActiveAudio = state == AICoreState.LISTENING || state == AICoreState.SPEAKING
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .background(Color.Black.copy(alpha = 0.35f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp),
            ) {
                val dashes = 28
                val step = size.width / dashes
                val y = size.height / 2f
                for (i in 0 until dashes) {
                    val alpha = if (isActiveAudio) 0.9f else 0.32f
                    val color = if (i % 4 == 0) colors.emphasis else persona.primaryAccent
                    drawLine(
                        color = color.copy(alpha = alpha),
                        start = Offset(i * step + 1f, y),
                        end = Offset(i * step + step * 0.6f, y),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
    }
}

/**
 * Orbital core with a 17-bar symmetric waveform, drawn with plain Compose canvas calls.
 *
 * The waveform is a visual cue for [state]; it is not driven by real audio yet.
 */
@Composable
fun AICoreHUD(
    state: AICoreState,
    persona: WaifuPersona,
    modifier: Modifier = Modifier,
    orbSize: Dp = 176.dp,
) {
    val motion = remember { HudMotion(state) }
    val currentState by rememberUpdatedState(state)
    LaunchedEffect(motion) {
        val durationScale = coroutineContext[MotionDurationScale]
        snapshotFlow { durationScale?.scaleFactor == 0f }.collectLatest { animationsOff ->
            if (animationsOff) { // the system-wide "remove animations" setting
                snapshotFlow { currentState }.collect(motion::showStill)
            } else {
                var last = withFrameNanos { it }
                while (true) {
                    withFrameNanos { now ->
                        if (now - last >= MIN_FRAME_NANOS) {
                            motion.advance((now - last) / 1e9f, currentState)
                            last = now
                        }
                    }
                }
            }
        }
    }
    val color = animateColorAsState(state.color(persona), tween(350), label = "hudColor")

    Column(
        modifier = modifier.semantics(mergeDescendants = true) { contentDescription = "AI core" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(
            Modifier
                .size(width = orbSize, height = orbSize + WaveformHeight)
                .graphicsLayer() // own layer, so animating never re-records the surrounding card
                .drawWithCache {
                    val art = HudArt(size, color.value, this)
                    onDrawBehind { drawHud(art, motion) }
                },
        )
        Text(
            text = state.label,
            style = WaifuType.HudLabel,
            color = color.value,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/**
 * Everything that moves. Values ease towards the current state's targets, and rotation is
 * accumulated instead of derived from time, so changing state never makes anything jump.
 *
 * [time] is the only snapshot state: one write per frame means one redraw, no recomposition.
 */
@Stable
private class HudMotion(initial: AICoreState) {
    /** Bar levels by distance from the centre bar. Drawn mirrored, so always symmetric. */
    val bars = FloatArray(CENTER_BAR + 1)
    var state = initial
        private set
    var secondsInState = 0f
        private set
    var turns = 0f
        private set
    var coverage = 0f
        private set
    var energy = 0f
        private set
    var time by mutableFloatStateOf(0f)
        private set
    private var speed = 0f

    fun advance(elapsedSeconds: Float, next: AICoreState) {
        val dt = min(elapsedSeconds, 0.1f) // the first frame after a pause can be seconds long
        secondsInState = if (next == state) secondsInState + dt else 0f
        state = next
        val t = (time + dt) % CLOCK_WRAP_SECONDS
        easeTowardsTargets(t, slow = 1f - exp(-6f * dt), fast = 1f - exp(-14f * dt))
        turns = (turns + speed * dt) % 1f
        time = t
    }

    /** One representative frame per state, for when animations are switched off. */
    fun showStill(next: AICoreState) {
        val t = 1.3f + next.ordinal
        state = next
        secondsInState = 10f
        easeTowardsTargets(t, slow = 1f, fast = 1f)
        time = t
    }

    private fun easeTowardsTargets(t: Float, slow: Float, fast: Float) {
        speed += (turnsPerSecond(state) - speed) * slow
        coverage += (arcCoverage(state) - coverage) * slow
        energy += (coreEnergy(state, t) - energy) * fast
        for (d in bars.indices) bars[d] += (barLevel(state, d, t) - bars[d]) * fast
    }
}

private fun turnsPerSecond(state: AICoreState): Float = when (state) {
    AICoreState.IDLE -> 0.03f
    AICoreState.LISTENING -> 0.08f
    AICoreState.THINKING -> 0.34f
    AICoreState.SPEAKING -> 0.11f
    AICoreState.EXECUTING -> 0.55f
    AICoreState.WAITING_APPROVAL -> 0f // held until the user decides
    AICoreState.SUCCESS -> 0.05f
    AICoreState.ERROR -> 0f
}

/** How much of each ring is filled in; 1 closes it. */
private fun arcCoverage(state: AICoreState): Float = when (state) {
    AICoreState.IDLE -> 0.50f
    AICoreState.LISTENING -> 0.66f
    AICoreState.THINKING -> 0.30f
    AICoreState.SPEAKING -> 0.74f
    AICoreState.EXECUTING -> 0.42f
    AICoreState.WAITING_APPROVAL -> 0.16f
    AICoreState.SUCCESS -> 1f
    AICoreState.ERROR -> 0.36f
}

/** Brightness and size of the crystal, 0..1. */
private fun coreEnergy(state: AICoreState, t: Float): Float = when (state) {
    AICoreState.IDLE -> 0.45f + 0.15f * wave(0.25f * t)
    AICoreState.LISTENING -> 0.65f + 0.25f * wave(0.9f * t)
    AICoreState.THINKING -> 0.55f + 0.30f * wave(1.4f * t)
    AICoreState.SPEAKING -> 0.35f + 0.65f * syllables(t)
    AICoreState.EXECUTING -> 0.80f + 0.20f * wave(3f * t)
    AICoreState.WAITING_APPROVAL -> 0.15f + 0.85f * blink(t)
    AICoreState.SUCCESS -> 0.90f + 0.10f * wave(0.5f * t)
    AICoreState.ERROR -> 0.75f - 0.55f * glitch(t)
}

/** Target level, 0..1, of the bar [d] steps away from the centre. */
private fun barLevel(state: AICoreState, d: Int, t: Float): Float {
    val x = d / CENTER_BAR.toFloat()
    val taper = 1f - 0.72f * x * x
    return when (state) {
        AICoreState.IDLE -> (0.16f + 0.08f * wave(0.3f * t - 0.1f * d)) * taper
        AICoreState.LISTENING -> (0.2f + 0.8f * abs(wave(1.7f * t + 0.37f * d) * wave(0.9f * t + 0.61f * d))) * taper
        AICoreState.THINKING -> {
            val gap = d - (fract(0.9f * t) * (CENTER_BAR + 4) - 2f) // a pulse running centre to edges
            0.1f + 0.72f * exp(-gap * gap / 1.8f)
        }
        AICoreState.SPEAKING -> (0.3f + 0.7f * abs(wave(1.3f * t - 0.17f * d))) * syllables(t) * taper
        AICoreState.EXECUTING -> if ((d + 2 * floor(8f * t).toInt()) % 3 == 0) 0.85f else 0.18f // marquee
        AICoreState.WAITING_APPROVAL -> 0.12f + 0.24f * blink(t)
        AICoreState.SUCCESS -> (0.86f + 0.08f * wave(0.5f * t - 0.06f * d)) * taper
        AICoreState.ERROR -> if (d % 2 == 0) 0.3f + 0.6f * glitch(t + 0.05f * d) else 0.1f
    }
}

private fun wave(turns: Float) = sin(turns * TWO_PI)
private fun fract(x: Float) = x - floor(x)
private fun blink(t: Float) = 0.5f + 0.5f * wave(0.8f * t)
private fun syllables(t: Float) = 0.6f + 0.4f * wave(2.2f * t) * wave(0.7f * t)

/** Mostly 0, with two short spikes every two seconds. */
private fun glitch(t: Float): Float {
    val phase = fract(0.5f * t)
    return if (phase < 0.07f || phase in 0.12f..0.17f) 1f else 0f
}

/** Brushes, paths and strokes for one size and colour, so drawing a frame allocates nothing. */
private class HudArt(size: Size, val tint: Color, density: Density) {
    val radius = size.width / 2
    val center = Offset(radius, radius)
    val bright = lerp(tint, Color.White, 0.65f)

    val hairline = with(density) { Stroke(1.dp.toPx()) }
    val ringStroke = with(density) { Stroke(2.dp.toPx(), cap = StrokeCap.Round) }
    val arcStroke = with(density) { Stroke(3.5.dp.toPx(), cap = StrokeCap.Round) }
    val dotRadius = with(density) { 2.5.dp.toPx() }

    val halo = Brush.radialGradient(
        0f to tint.copy(alpha = 0.42f),
        0.5f to tint.copy(alpha = 0.12f),
        1f to tint.copy(alpha = 0f),
        center = center,
        radius = radius,
    )

    /** Outer dial: every sixth tick is longer. Pairs of points, one pair per line. */
    val ticks: List<Offset> = List(TICK_COUNT * 2) { i ->
        val tick = i / 2
        val inner = if (tick % 6 == 0) 0.875f else 0.915f
        center + polar(tick * 360f / TICK_COUNT, radius * if (i % 2 == 0) inner else 0.95f)
    }

    val crystalHalfWidth = radius * 0.2f
    val crystalTip = radius * 0.34f
    val crystalShoulder = radius * 0.15f
    val crystal = Path().apply {
        moveTo(center.x, center.y - crystalTip)
        lineTo(center.x + crystalHalfWidth, center.y - crystalShoulder)
        lineTo(center.x + crystalHalfWidth, center.y + crystalShoulder)
        lineTo(center.x, center.y + crystalTip)
        lineTo(center.x - crystalHalfWidth, center.y + crystalShoulder)
        lineTo(center.x - crystalHalfWidth, center.y - crystalShoulder)
        close()
    }
    val crystalFill = Brush.verticalGradient(
        0f to bright,
        0.45f to tint,
        1f to lerp(tint, Color.Black, 0.55f),
        startY = center.y - crystalTip,
        endY = center.y + crystalTip,
    )

    val barWidth = with(density) { 4.dp.toPx() }
    val barPitch = with(density) { 8.dp.toPx() }
    val barMaxHeight = (size.height - size.width) * 0.86f
    val waveformCenterY = size.width + (size.height - size.width) / 2
}

private fun polar(degrees: Float, radius: Float): Offset {
    val radians = degrees / 360f * TWO_PI
    return Offset(radius * cos(radians), radius * sin(radians))
}

private fun DrawScope.drawHud(art: HudArt, motion: HudMotion) {
    val t = motion.time
    val shake = if (motion.state == AICoreState.ERROR) glitch(t) * wave(11f * t) * art.radius * 0.05f else 0f
    translate(left = shake) {
        drawRings(art, motion)
        drawRipples(art, motion.state, t, motion.secondsInState)
        drawCrystal(art, motion)
    }
    drawWaveform(art, motion)
}

private fun DrawScope.drawRings(art: HudArt, motion: HudMotion) {
    val r = art.radius
    drawCircle(art.halo, r, art.center, alpha = 0.3f + 0.7f * motion.energy)

    drawCircle(art.tint, r * 0.95f, art.center, alpha = 0.25f, style = art.hairline)
    rotate(motion.turns * 360f, art.center) {
        drawPoints(art.ticks, PointMode.Lines, art.tint, art.hairline.width, alpha = 0.6f)
    }

    // Whole-number speed ratios, so the rings stay continuous when `turns` wraps at 1.
    drawArcs(art, count = 3, r * 0.76f, start = motion.turns * -720f, motion.coverage, art.arcStroke, alpha = 0.95f)
    drawArcs(art, count = 2, r * 0.58f, start = motion.turns * 1080f, motion.coverage * 0.85f, art.ringStroke, alpha = 0.6f)

    for (k in 0 until 3) {
        drawCircle(art.bright, art.dotRadius, art.center + polar(motion.turns * 720f + k * 120f, r * 0.95f))
    }
    if (motion.state == AICoreState.EXECUTING) {
        drawArcs(art, count = 1, r * 0.95f, start = motion.turns * 1080f, coverage = 0.22f, art.arcStroke, alpha = 1f)
    }
}

/** [count] evenly spaced arcs that together fill [coverage] of the circle. */
private fun DrawScope.drawArcs(
    art: HudArt,
    count: Int,
    radius: Float,
    start: Float,
    coverage: Float,
    stroke: Stroke,
    alpha: Float,
) {
    val slot = 360f / count
    for (k in 0 until count) {
        drawArc(
            color = art.tint,
            startAngle = start + k * slot,
            sweepAngle = slot * coverage,
            useCenter = false,
            topLeft = art.center - Offset(radius, radius),
            size = Size(radius * 2, radius * 2),
            alpha = alpha,
            style = stroke,
        )
    }
}

/** Travelling rings: inwards while listening, outwards while speaking, once on success. */
private fun DrawScope.drawRipples(art: HudArt, state: AICoreState, t: Float, secondsInState: Float) {
    when (state) {
        AICoreState.LISTENING -> for (k in 0..1) drawRipple(art, 1f - fract(0.6f * t + 0.5f * k))
        AICoreState.SPEAKING -> for (k in 0..1) drawRipple(art, fract(0.8f * t + 0.5f * k))
        AICoreState.WAITING_APPROVAL -> drawRipple(art, fract(0.4f * t))
        AICoreState.SUCCESS -> if (secondsInState < 0.9f) drawRipple(art, secondsInState / 0.9f)
        AICoreState.IDLE, AICoreState.THINKING, AICoreState.EXECUTING, AICoreState.ERROR -> Unit
    }
}

private fun DrawScope.drawRipple(art: HudArt, progress: Float) {
    val radius = art.radius * (0.36f + 0.6f * progress)
    drawCircle(art.bright, radius, art.center, alpha = 0.7f * (1f - progress), style = art.ringStroke)
}

private fun DrawScope.drawCrystal(art: HudArt, motion: HudMotion) {
    val c = art.center
    scale(0.94f + 0.12f * motion.energy, c) {
        drawPath(art.crystal, art.crystalFill, alpha = 0.5f + 0.5f * motion.energy)
        // Vertical edges sliding across the front read as a slowly turning prism, without any 3D.
        for (k in 0 until 3) {
            val angle = TWO_PI * (motion.turns * 2 + k / 3f)
            val facing = cos(angle)
            if (facing <= 0f) continue
            val x = c.x + art.crystalHalfWidth * sin(angle)
            val top = Offset(x, c.y - art.crystalShoulder)
            val bottom = Offset(x, c.y + art.crystalShoulder)
            drawLine(art.bright, Offset(c.x, c.y - art.crystalTip), top, art.hairline.width, alpha = facing)
            drawLine(art.bright, top, bottom, art.hairline.width, alpha = facing)
            drawLine(art.bright, bottom, Offset(c.x, c.y + art.crystalTip), art.hairline.width, alpha = facing)
        }
        drawPath(art.crystal, art.bright, alpha = 0.9f, style = art.hairline)
    }
}

private fun DrawScope.drawWaveform(art: HudArt, motion: HudMotion) {
    for (i in 0 until BAR_COUNT) {
        val d = abs(i - CENTER_BAR)
        val x = art.center.x + (i - CENTER_BAR) * art.barPitch
        val half = max(0.5f, motion.bars[d] * art.barMaxHeight / 2)
        drawLine(
            color = art.tint,
            start = Offset(x, art.waveformCenterY - half),
            end = Offset(x, art.waveformCenterY + half),
            strokeWidth = art.barWidth,
            cap = StrokeCap.Round,
            alpha = 1f - 0.05f * d,
        )
    }
}
