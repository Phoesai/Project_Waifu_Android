package com.phoesai.waifuagent.service

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private fun View.dp(value: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

private fun Int.withAlpha(alpha: Int): Int = Color.argb(alpha, Color.red(this), Color.green(this), Color.blue(this))

/**
 * The draggable Floating 3D Cube HUD: dark glass, a dashed orbital ring, rotating isometric 3D cube,
 * and a pulsing core dot reflecting the honest [HologramState]. Plain Canvas, no Compose overhead.
 * Ported from `My_AI_Waifu`'s `FloatingCubeHud`.
 */
@SuppressLint("ViewConstructor") // only ever created by FloatingOrbService
class FloatingOrbView(context: Context, persona: WaifuPersona, private val callbacks: Callbacks) : View(context) {

    interface Callbacks {
        fun onOrbTap()
        fun onDragStart()

        /** Distance from where the finger went down, in pixels. */
        fun onDrag(dx: Float, dy: Float)
        fun onDragEnd()
        fun onScreenChanged()
    }

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var isDragging = false

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val orbitalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(8f, 8f), 0f)
    }
    private val edgeFrontPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val edgeBackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val centerDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val projectedX = FloatArray(8)
    private val projectedY = FloatArray(8)

    var persona: WaifuPersona = persona
        set(value) {
            field = value
            updatePaints()
            invalidate()
        }

    var hologramState: HologramState = HologramState.STANDBY
        set(value) {
            if (field == value) return
            field = value
            updatePaints()
            invalidate()
        }

    /** Wires a resolved [FloatingCubeHudState] cleanly into this HUD view. */
    fun applyHudState(state: FloatingCubeHudState) {
        hologramState = state.toHologramState()
    }

    private val tick = object : Runnable {
        override fun run() {
            invalidate()
            if (ValueAnimator.areAnimatorsEnabled()) postDelayed(this, FRAME_MS)
        }
    }

    init {
        contentDescription = "Project Waifu Floating Cube HUD"
        setOnClickListener { callbacks.onOrbTap() }
    }

    private fun coreColorForState(): Int = when (hologramState) {
        HologramState.STANDBY -> persona.primaryAccent.toArgb()
        HologramState.LISTENING -> COLOR_LISTENING
        HologramState.THINKING -> persona.secondaryAccent.toArgb()
        HologramState.SPEAKING -> COLOR_SPEAKING
    }

    private fun rotationPeriodMs(): Long = when (hologramState) {
        HologramState.STANDBY -> 12_000L
        HologramState.LISTENING -> 4_500L
        HologramState.THINKING -> 2_800L
        HologramState.SPEAKING -> 3_800L
    }

    private fun pulsePeriodMs(): Long = if (hologramState == HologramState.STANDBY) 1_800L else 600L

    private fun updatePaints() {
        if (width == 0 || height == 0) return
        val center = width / 2f
        val stateColor = coreColorForState()
        val accent = persona.primaryAccent.toArgb()
        val highlight = persona.secondaryAccent.toArgb()

        fillPaint.shader = RadialGradient(
            center, center, center,
            persona.surface.toArgb().withAlpha(0xEB),
            persona.bg.toArgb().withAlpha(0xF2),
            Shader.TileMode.CLAMP,
        )
        corePaint.shader = RadialGradient(
            center, center, center * 0.55f,
            intArrayOf(stateColor.withAlpha(0x38), Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        borderPaint.color = stateColor.withAlpha(0xB3)
        borderPaint.strokeWidth = dp(1.5f)
        orbitalPaint.color = stateColor.withAlpha(0x59)
        orbitalPaint.strokeWidth = dp(1f)
        edgeBackPaint.color = highlight.withAlpha(0xE6)
        edgeBackPaint.strokeWidth = dp(1.5f)
        edgeFrontPaint.color = accent.withAlpha(0xF2)
        edgeFrontPaint.strokeWidth = dp(1.5f)
        centerDotPaint.color = stateColor.withAlpha(0xF2)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updatePaints()
        // Otherwise dragging the orb away from the edge would trigger the system Back gesture.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            systemGestureExclusionRects = listOf(Rect(0, 0, w, h))
        }
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val minDim = minOf(width, height).toFloat()
        val outerRadius = minDim / 2f - dp(2f)
        val cubeRadius = minDim * 0.27f

        val now = SystemClock.uptimeMillis()
        val angle = if (ValueAnimator.areAnimatorsEnabled()) {
            ((now % rotationPeriodMs()) / rotationPeriodMs().toFloat()) * (2f * PI.toFloat())
        } else {
            STATIC_ANGLE
        }
        val pulse = if (ValueAnimator.areAnimatorsEnabled()) {
            val turn = (now % pulsePeriodMs()) / pulsePeriodMs().toFloat()
            0.7f + 0.3f * ((sin(turn * 2 * PI).toFloat() + 1f) / 2f)
        } else {
            0.85f
        }

        // Background disc, halo, orbital ring, and border
        canvas.drawCircle(cx, cy, outerRadius, fillPaint)
        canvas.drawCircle(cx, cy, minDim * 0.55f, corePaint)
        canvas.drawCircle(cx, cy, minDim * 0.42f, orbitalPaint)
        canvas.drawCircle(cx, cy, outerRadius, borderPaint)

        // Project 3D isometric cube vertices
        val cosA = cos(angle)
        val sinA = sin(angle)
        val cosT = cos(TILT_X)
        val sinT = sin(TILT_X)
        for (i in 0 until 8) {
            val vx = CUBE_VERTICES[i][0]
            val vy = CUBE_VERTICES[i][1]
            val vz = CUBE_VERTICES[i][2]
            val x1 = vx * cosA - vz * sinA
            val z1 = vx * sinA + vz * cosA
            val y1 = vy * cosT - z1 * sinT
            projectedX[i] = cx + x1 * cubeRadius
            projectedY[i] = cy + y1 * cubeRadius
        }

        // Draw cube edges (first 4 back/top edges in highlight, remaining in accent)
        for (i in CUBE_EDGES.indices) {
            val a = CUBE_EDGES[i][0]
            val b = CUBE_EDGES[i][1]
            val paint = if (i < 4) edgeBackPaint else edgeFrontPaint
            canvas.drawLine(projectedX[a], projectedY[a], projectedX[b], projectedY[b], paint)
        }

        // Pulsing center core dot reflecting honest HologramState
        canvas.drawCircle(cx, cy, cubeRadius * 0.22f * pulse, centerDotPaint)
    }

    private fun startAnimation() {
        removeCallbacks(tick)
        if (ValueAnimator.areAnimatorsEnabled()) post(tick)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startAnimation()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    override fun onScreenStateChanged(screenState: Int) {
        super.onScreenStateChanged(screenState)
        if (screenState == SCREEN_STATE_ON) startAnimation() else removeCallbacks(tick)
    }

    override fun onConfigurationChanged(newConfig: Configuration?) {
        super.onConfigurationChanged(newConfig)
        callbacks.onScreenChanged()
    }

    @SuppressLint("ClickableViewAccessibility") // a tap does call performClick()
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                downY = event.rawY
                isDragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downX
                val dy = event.rawY - downY
                if (!isDragging && hypot(dx, dy) > touchSlop) {
                    isDragging = true
                    callbacks.onDragStart()
                }
                if (isDragging) callbacks.onDrag(dx, dy)
            }
            MotionEvent.ACTION_UP -> if (isDragging) finishDrag() else performClick()
            MotionEvent.ACTION_CANCEL -> if (isDragging) finishDrag()
        }
        return true
    }

    private fun finishDrag() {
        isDragging = false
        callbacks.onDragEnd()
    }

    private companion object {
        const val FRAME_MS = 33L // about 30 fps
        const val TILT_X = 0.48f
        const val STATIC_ANGLE = 0.55f
        const val COLOR_LISTENING = 0xFF10B981.toInt() // Emerald
        const val COLOR_SPEAKING = 0xFFF43F5E.toInt() // Crimson

        val CUBE_VERTICES = arrayOf(
            floatArrayOf(-1f, -1f, -1f),
            floatArrayOf(1f, -1f, -1f),
            floatArrayOf(1f, 1f, -1f),
            floatArrayOf(-1f, 1f, -1f),
            floatArrayOf(-1f, -1f, 1f),
            floatArrayOf(1f, -1f, 1f),
            floatArrayOf(1f, 1f, 1f),
            floatArrayOf(-1f, 1f, 1f),
        )

        val CUBE_EDGES = arrayOf(
            intArrayOf(0, 1), intArrayOf(1, 2), intArrayOf(2, 3), intArrayOf(3, 0),
            intArrayOf(4, 5), intArrayOf(5, 6), intArrayOf(6, 7), intArrayOf(7, 4),
            intArrayOf(0, 4), intArrayOf(1, 5), intArrayOf(2, 6), intArrayOf(3, 7),
        )
    }
}

/** Tone styling for a quick-action shortcut in the capsule arc, matching My_AI_Waifu's ArcTone. */
enum class CapsuleArcTone {
    PRIMARY,
    PLAIN,
    QUIET,
}

/** A single shortcut item rendered inside [FloatingOrbMenu]. */
data class CapsuleArcItem(
    val label: String,
    val tone: CapsuleArcTone = CapsuleArcTone.PLAIN,
    val onClick: () -> Unit,
)

/**
 * Compact vertical arc shortcut menu inspired by `My_AI_Waifu`'s `CapsuleArc`:
 * stacks pill-shaped glass buttons aligned toward the docked screen edge, with a staggered
 * decelerate entrance animation (respecting `ValueAnimator.areAnimatorsEnabled()`).
 * Plain Android Views — zero Compose overlay overhead.
 */
@SuppressLint("ViewConstructor")
class FloatingOrbMenu(
    context: Context,
    persona: WaifuPersona,
    isRightEdge: Boolean,
    actions: List<CapsuleArcItem>,
    private val onOutsideTouch: (MotionEvent) -> Unit,
) : LinearLayout(context) {

    private val decelerate = DecelerateInterpolator()

    init {
        orientation = VERTICAL
        gravity = if (isRightEdge) Gravity.END else Gravity.START
        val pad = dp(4f).roundToInt()
        setPadding(pad, pad, pad, pad)
        clipChildren = false
        clipToPadding = false

        val gap = dp(6f).roundToInt()
        val accent = persona.primaryAccent.toArgb()
        val surface = persona.surface.toArgb()
        val bg = persona.bg.toArgb()
        val chipBorder = persona.chipBorder.toArgb()
        val chipText = persona.chipText.toArgb()

        actions.forEachIndexed { index, item ->
            val bgColor = when (item.tone) {
                CapsuleArcTone.PRIMARY -> accent.withAlpha(0xEE)
                CapsuleArcTone.PLAIN -> surface.withAlpha(0xF0)
                CapsuleArcTone.QUIET -> bg.withAlpha(0xD8)
            }
            val fgColor = when (item.tone) {
                CapsuleArcTone.PRIMARY -> Color.BLACK
                CapsuleArcTone.PLAIN -> chipText
                CapsuleArcTone.QUIET -> chipText.withAlpha(0xB3)
            }
            val strokeColor = when (item.tone) {
                CapsuleArcTone.PRIMARY -> accent
                CapsuleArcTone.PLAIN -> chipBorder.withAlpha(0xAA)
                CapsuleArcTone.QUIET -> chipBorder.withAlpha(0x55)
            }

            val pill = TextView(context).apply {
                text = item.label
                gravity = Gravity.CENTER
                maxLines = 1
                minWidth = dp(76f).roundToInt()
                minHeight = dp(40f).roundToInt()
                setPadding(dp(14f).roundToInt(), dp(6f).roundToInt(), dp(14f).roundToInt(), dp(6f).roundToInt())
                setTextColor(fgColor)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                paint.isFakeBoldText = item.tone == CapsuleArcTone.PRIMARY
                contentDescription = item.label

                val shape = GradientDrawable().apply {
                    cornerRadius = dp(20f)
                    setColor(bgColor)
                    setStroke(dp(1f).roundToInt(), strokeColor)
                }
                val mask = GradientDrawable().apply {
                    cornerRadius = dp(20f)
                    setColor(Color.WHITE)
                }
                background = RippleDrawable(
                    ColorStateList.valueOf(accent.withAlpha(0x66)), shape, mask,
                )
                setOnClickListener { item.onClick() }
            }

            val lp = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                if (index > 0) topMargin = gap
            }
            addView(pill, lp)

            if (ValueAnimator.areAnimatorsEnabled()) {
                pill.alpha = 0f
                pill.scaleX = ARC_FROM_SCALE
                pill.scaleY = ARC_FROM_SCALE
                pill.translationX = if (isRightEdge) dp(12f) else -dp(12f)
                pill.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .translationX(0f)
                    .setStartDelay(index * ARC_STAGGER_MS)
                    .setDuration(ARC_IN_MS)
                    .setInterpolator(decelerate)
                    .start()
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
            onOutsideTouch(event)
            return true
        }
        return super.onTouchEvent(event)
    }

    private companion object {
        const val ARC_IN_MS = 220L
        const val ARC_STAGGER_MS = 26L
        const val ARC_FROM_SCALE = 0.65f
    }
}
