package com.phoesai.waifuagent.service

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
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
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private fun View.dp(value: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

private fun Int.withAlpha(alpha: Int): Int = Color.argb(alpha, Color.red(this), Color.green(this), Color.blue(this))

/** The draggable orb: dark glass, a persona-coloured ring, and a slow glow. Plain Canvas, no Compose. */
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
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    var persona: WaifuPersona = persona
        set(value) {
            field = value
            updatePaints()
            invalidate()
        }

    private val pulse = object : Runnable {
        override fun run() {
            invalidate()
            if (ValueAnimator.areAnimatorsEnabled()) postDelayed(this, FRAME_MS)
        }
    }

    init {
        contentDescription = "Project Waifu quick menu"
        setOnClickListener { callbacks.onOrbTap() }
    }

    private fun updatePaints() {
        if (width == 0 || height == 0) return
        val center = width / 2f
        fillPaint.shader = RadialGradient(
            center, center, center,
            persona.surface.toArgb().withAlpha(0xD9), persona.bg.toArgb().withAlpha(0xE6),
            Shader.TileMode.CLAMP,
        )
        corePaint.shader = RadialGradient(
            center, center, center * 0.42f,
            intArrayOf(persona.secondaryAccent.toArgb(), persona.glow.toArgb().withAlpha(0x66), Color.TRANSPARENT),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP,
        )
        glowPaint.color = persona.glow.toArgb()
        glowPaint.strokeWidth = dp(5f)
        ringPaint.color = persona.primaryAccent.toArgb()
        ringPaint.strokeWidth = dp(2f)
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
        val center = width / 2f
        val ringRadius = center - dp(4f)
        val phase = if (ValueAnimator.areAnimatorsEnabled()) {
            val turn = (SystemClock.uptimeMillis() % PULSE_MS) / PULSE_MS.toFloat()
            (sin(turn * 2 * PI).toFloat() + 1f) / 2f
        } else {
            0.5f
        }
        glowPaint.alpha = (45 + 75 * phase).roundToInt()
        canvas.drawCircle(center, center, ringRadius, fillPaint)
        canvas.drawCircle(center, center, center * 0.42f, corePaint)
        canvas.drawCircle(center, center, ringRadius, glowPaint)
        canvas.drawCircle(center, center, ringRadius, ringPaint)
    }

    private fun startPulse() {
        removeCallbacks(pulse)
        if (ValueAnimator.areAnimatorsEnabled()) post(pulse)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startPulse()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(pulse)
        super.onDetachedFromWindow()
    }

    override fun onScreenStateChanged(screenState: Int) {
        super.onScreenStateChanged(screenState)
        if (screenState == SCREEN_STATE_ON) startPulse() else removeCallbacks(pulse)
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
        const val PULSE_MS = 3_200L
    }
}

/** Compact glass bar with the quick actions, shown next to the orb. */
@SuppressLint("ViewConstructor")
class FloatingOrbMenu(
    context: Context,
    persona: WaifuPersona,
    actions: List<Pair<String, () -> Unit>>,
    private val onOutsideTouch: (MotionEvent) -> Unit,
) : LinearLayout(context) {

    init {
        orientation = HORIZONTAL
        val padding = dp(4f).roundToInt()
        setPadding(padding, padding, padding, padding)
        background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(persona.surface.toArgb().withAlpha(0xF2), persona.bg.toArgb().withAlpha(0xF2)),
        ).apply {
            cornerRadius = dp(18f)
            setStroke(dp(1f).roundToInt(), persona.chipBorder.toArgb().withAlpha(0x99))
        }
        actions.forEach { (label, onClick) ->
            addView(
                TextView(context).apply {
                    text = label
                    gravity = Gravity.CENTER
                    maxLines = 1
                    minWidth = dp(52f).roundToInt()
                    minHeight = dp(48f).roundToInt()
                    setPadding(padding * 2, 0, padding * 2, 0)
                    setTextColor(persona.chipText.toArgb())
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                    val mask = GradientDrawable().apply {
                        cornerRadius = dp(14f)
                        setColor(Color.WHITE)
                    }
                    background = RippleDrawable(
                        ColorStateList.valueOf(persona.primaryAccent.toArgb().withAlpha(0x66)), null, mask,
                    )
                    setOnClickListener { onClick() }
                },
            )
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
}
