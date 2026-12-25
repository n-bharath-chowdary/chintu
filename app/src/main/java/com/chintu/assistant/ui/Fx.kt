package com.chintu.assistant.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import com.chintu.assistant.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/*
 * The two drawn things. Both stop when they are off screen and hold still when the phone is set to remove
 * animations, so they cost nothing in the background.
 */

private const val TURN = (2 * PI).toFloat()

/** A view that redraws on a repeating clock (0..1) only while it can be seen. */
abstract class LivingView(context: Context, attrs: AttributeSet?, private val periodMs: Long) : View(context, attrs) {
    protected var phase = 0f
    private var clock: ValueAnimator? = null

    private fun run(on: Boolean) {
        if (on && clock == null && ValueAnimator.areAnimatorsEnabled()) {
            clock = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = periodMs
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener { phase = it.animatedValue as Float; invalidate() }
                start()
            }
        } else if (!on) {
            clock?.cancel()
            clock = null
        }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); run(windowVisibility == VISIBLE) }
    override fun onDetachedFromWindow() { run(false); super.onDetachedFromWindow() }
    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        run(visibility == VISIBLE && isAttachedToWindow)
    }
}

private fun glow(paint: Paint, canvas: Canvas, x: Float, y: Float, r: Float, color: Int, alpha: Int) {
    paint.shader = RadialGradient(
        x, y, r, color and 0x00FFFFFF or (alpha shl 24), color and 0x00FFFFFF, Shader.TileMode.CLAMP,
    )
    canvas.drawCircle(x, y, r, paint)
    paint.shader = null
}

/** The room behind the glass: three soft lights that drift very slowly. */
class AuroraView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : LivingView(context, attrs, 30_000) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val a = phase * TURN
        val r = w * 0.9f
        glow(paint, canvas, w * (0.15f + 0.10f * cos(a)), h * (0.10f + 0.05f * sin(a)), r, context.getColor(R.color.violet), 62)
        glow(paint, canvas, w * (0.95f + 0.08f * sin(a)), h * (0.48f + 0.07f * cos(a)), r * 0.8f, context.getColor(R.color.coral), 34)
        glow(paint, canvas, w * (0.20f + 0.15f * sin(a + 2f)), h * (0.95f + 0.04f * cos(a + 2f)), r * 0.85f, context.getColor(R.color.marigold), 30)
    }
}

/**
 * Chintu itself: a soft living shape. It breathes while waiting, swells with the speaker's voice while listening
 * and churns while thinking. Its colour says how it is doing.
 */
class OrbView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : LivingView(context, attrs, 8_000) {
    enum class Mood(val color: Int, val speed: Int, val wobble: Float) {
        READY(R.color.violet, 1, 0.045f),
        NEEDS_YOU(R.color.marigold, 1, 0.045f),
        LISTENING(R.color.mint, 3, 0.07f),
        THINKING(R.color.violet, 6, 0.10f),
        TROUBLE(R.color.coral, 1, 0.03f),
    }

    var mood = Mood.READY
        set(value) {
            field = value
            voice = 0f
            invalidate()
        }

    private var voice = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    /** Loudness from the speech recognizer, roughly -2..10 dB. */
    fun hear(rmsdB: Float) {
        val level = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
        voice += (level - voice) * 0.5f
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val max = min(cx, cy)
        val color = context.getColor(mood.color)
        val a = phase * TURN * mood.speed
        val base = max * (0.56f + 0.02f * sin(phase * TURN * 2) + 0.14f * voice)

        paint.style = Paint.Style.FILL
        glow(paint, canvas, cx, cy, max, color, 120)

        // Three translucent layers turning against each other give the shape depth.
        for (layer in 0..2) {
            val turn = a * (if (layer == 1) -1 else 1) + layer * 2.1f
            blob(cx, cy, base * (1f - layer * 0.13f), turn, mood.wobble + voice * 0.10f)
            paint.shader = RadialGradient(
                cx - base * 0.35f, cy - base * 0.45f, base * 1.8f,
                intArrayOf(blend(color, Color.WHITE, 0.55f), color, blend(color, DEEP, 0.55f)),
                floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP,
            )
            paint.alpha = if (layer == 2) 255 else 110
            canvas.drawPath(path, paint)
            paint.shader = null
            paint.alpha = 255
        }
        glow(paint, canvas, cx - base * 0.22f, cy - base * 0.28f, base * 0.45f, Color.WHITE, 110)

        // Two eyes, so it reads as someone and not a loading spinner. They blink now and then.
        val blink = if (phase > 0.965f) 0.15f else 1f
        paint.color = DEEP
        val eyeW = base * 0.075f
        val eyeH = base * 0.14f * blink
        for (side in intArrayOf(-1, 1)) {
            val x = cx + side * base * 0.22f
            canvas.drawRoundRect(x - eyeW, cy - eyeH, x + eyeW, cy + eyeH, eyeW, eyeW, paint)
        }
    }

    private fun blob(cx: Float, cy: Float, r: Float, turn: Float, wobble: Float) {
        path.rewind()
        val points = 72
        for (i in 0..points) {
            val t = i * TURN / points
            val k = r * (1f + wobble * sin(3 * t + turn) + wobble * 0.6f * cos(5 * t - turn * 1.3f))
            val x = cx + k * cos(t)
            val y = cy + k * sin(t)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
    }

    private fun blend(a: Int, b: Int, t: Float) = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt(),
    )

    private companion object {
        val DEEP = Color.rgb(20, 15, 46)
    }
}
