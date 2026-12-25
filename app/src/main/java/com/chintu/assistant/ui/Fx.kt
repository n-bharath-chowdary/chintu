package com.chintu.assistant.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.RectF
import androidx.core.graphics.PathParser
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
 * The two drawn things, both taken from the website: Chintu and the sunny backdrop. Both stop when they are off screen and hold still when the phone is set to remove
 * animations, so they cost nothing in the background.
 */

private const val TURN = (2 * PI).toFloat()

private fun svg(data: String): Path = PathParser.createPathFromPathData(data)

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

private fun stroke(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeWidth = width
    strokeCap = Paint.Cap.ROUND
    strokeJoin = Paint.Join.ROUND
    this.color = color
}

private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

/** A warm sky: soft drifting blobs and little pictures of what Chintu does. */
class BackdropView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : LivingView(context, attrs, 16_000) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private class Doodle(val path: Path, val color: Int, val x: Float, val y: Float, val size: Float, val delay: Float)

    private val doodles = listOf(
        // mail, chat, calendar, music: the website's own four
        Doodle(svg("M6 20a6 6 0 0 1 6-6h40a6 6 0 0 1 6 6v24a6 6 0 0 1-6 6h-40a6 6 0 0 1-6-6zM8 18l24 18 24-18"), LEAF_DARK, 0.74f, 0.035f, 40f, 0f),
        Doodle(svg("M8 12h48v32H28L14 56V44H8zM20 28h2M31 28h2M42 28h2"), EMBER, 0.55f, 0.075f, 30f, 0.3f),
        Doodle(svg("M8 20a8 8 0 0 1 8-8h32a8 8 0 0 1 8 8v28a8 8 0 0 1-8 8h-32a8 8 0 0 1-8-8zM8 26h48M20 6v12M44 6v12"), OCHRE, 0.04f, 0.19f, 36f, 0.55f),
        Doodle(svg("M24 48V14l28-6v34M8 48a8 8 0 1 0 16 0a8 8 0 1 0-16 0M36 42a8 8 0 1 0 16 0a8 8 0 1 0-16 0"), EMBER, 0.84f, 0.27f, 34f, 0.8f),
    )

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val d = resources.displayMetrics.density
        paint.shader = LinearGradient(
            0f, 0f, w * 0.6f, h,
            intArrayOf(context.getColor(R.color.sun), context.getColor(R.color.mint), context.getColor(R.color.peach)),
            floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.shader = null

        val sway = sin(phase * TURN)
        blob(canvas, w * 0.02f + sway * 30 * d, h * 0.10f - sway * 24 * d, w * 0.55f, Color.rgb(255, 211, 92))
        blob(canvas, w * 0.98f - sway * 26 * d, h * 0.45f + sway * 20 * d, w * 0.60f, Color.rgb(143, 220, 138))
        blob(canvas, w * 0.30f + sway * 22 * d, h * 0.99f - sway * 18 * d, w * 0.50f, Color.rgb(255, 157, 126))

        for (doodle in doodles) {
            val bob = sin((phase * 2 + doodle.delay) * TURN)
            val scale = doodle.size * d / 64f
            canvas.save()
            canvas.translate(w * doodle.x, h * doodle.y + bob * 8 * d)
            canvas.rotate(bob * 7, 32 * scale, 32 * scale)
            canvas.scale(scale, scale)
            canvas.drawPath(doodle.path, stroke(doodle.color and 0x00FFFFFF or (0x80 shl 24), 4f))
            canvas.restore()
        }
    }

    private fun blob(canvas: Canvas, x: Float, y: Float, r: Float, color: Int) {
        paint.shader = RadialGradient(x, y, r, color and 0x00FFFFFF or (0x99 shl 24), color and 0x00FFFFFF, Shader.TileMode.CLAMP)
        canvas.drawCircle(x, y, r, paint)
        paint.shader = null
    }

    private companion object {
        val LEAF_DARK = Color.rgb(20, 101, 54)
        val EMBER = Color.rgb(224, 96, 47)
        val OCHRE = Color.rgb(185, 119, 0)
    }
}

/**
 * Chintu, the kid from the website. He floats, waves and blinks while waiting; his mouth moves with your voice
 * while he listens; he looks up while thinking. The ring behind him says how he is doing.
 */
class ChintuView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : LivingView(context, attrs, 5_400) {
    enum class Mood(val ring: Int) {
        READY(R.color.leaf),
        NEEDS_YOU(R.color.mango),
        LISTENING(R.color.leaf),
        THINKING(R.color.mango),
        TROUBLE(R.color.coral),
    }

    var mood = Mood.READY
        set(value) {
            field = value
            voice = 0f
            invalidate()
        }

    private var voice = 0f

    /** Loudness from the speech recognizer, roughly -2..10 dB. */
    fun hear(rmsdB: Float) {
        val level = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
        voice += (level - voice) * 0.5f
        invalidate()
    }

    private val line = stroke(HAIR, 5f)
    private val legs = stroke(SKIN, 28f)
    private val arm = stroke(SKIN, 24f)
    private val sleeve = stroke(LEAF, 34f)
    private val feet = svg("M128 402h42q8 18-12 18h-36q-8-12 6-18zM230 402h42q14 6 6 18h-36q-20 0-12-18z")
    private val shorts = svg("M146 306h108l6 52h-48l-12-24-12 24h-48z")
    private val shirt = svg("M150 244q50-22 100 0l14 70q-64 18-128 0z")
    private val leftLeg = svg("M160 338l-6 62M240 338l6 62")
    private val restingArm = svg("M138 262q-34 22-20 58")
    private val wavingArm = svg("M262 262q40-6 56-60")
    private val wavingSleeve = svg("M262 262q20-3 32-18")
    private val hair = svg("M101 150C92 66 160 38 214 52q14-30 46-22-18 8-14 30 58 28 53 92-30-10-44-48-34 40-154 46z")
    private val smile = svg("M166 209q34 42 68 0z")
    private val tongue = svg("M184 227q16-10 32 0-16 14-32 0z")
    private val frown = svg("M172 228q28-24 56 0")
    private val logo = svg("M214 265a19 19 0 1 0 0 26")
    private val fit = Matrix()

    private fun Canvas.outlined(path: Path, color: Int) {
        drawPath(path, fill(color))
        drawPath(path, line)
    }

    private fun Canvas.disc(x: Float, y: Float, r: Float, color: Int, edge: Boolean = true) {
        drawCircle(x, y, r, fill(color))
        if (edge) drawCircle(x, y, r, line)
    }

    override fun onDraw(canvas: Canvas) {
        // The drawing is 400 x 440, as on the website.
        val scale = min(width / 400f, height / 456f)
        fit.setScale(scale, scale)
        fit.postTranslate((width - 400 * scale) / 2f, (height - 440 * scale) / 2f)
        canvas.concat(fit)

        val t = phase * TURN
        val ring = context.getColor(mood.ring)
        val pulse = if (mood == Mood.LISTENING) 1f + voice * 0.18f else 1f + 0.03f * sin(t)
        canvas.drawCircle(200f, 205f, 182f * pulse, fill(ring and 0x00FFFFFF or (0x26 shl 24)))
        canvas.drawCircle(200f, 205f, 146f * pulse, fill(Color.argb(150, 255, 255, 255)))
        canvas.drawOval(RectF(90f, 407f, 310f, 433f), fill(Color.argb(40, 20, 101, 54)))

        canvas.translate(0f, -7f + 7f * cos(t))
        canvas.drawPath(leftLeg, legs)
        canvas.outlined(feet, CORAL)
        canvas.outlined(shorts, MANGO)

        canvas.save()
        val swing = if (mood == Mood.THINKING) 0f else 8f - 8f * cos(t * 3)
        canvas.rotate(swing, 292f, 262f)
        canvas.drawPath(wavingArm, arm)
        canvas.disc(321f, 194f, 19f, SKIN)
        canvas.drawPath(wavingSleeve, sleeve)
        canvas.restore()

        canvas.outlined(shirt, LEAF)
        canvas.drawPath(restingArm, arm)
        canvas.save()
        canvas.rotate(-14f, 122f, 332f)
        canvas.drawRoundRect(RectF(100f, 296f, 144f, 368f), 10f, 10f, fill(HAIR))
        canvas.drawRoundRect(RectF(107f, 305f, 137f, 357f), 4f, 4f, fill(SCREEN))
        canvas.restore()
        canvas.disc(122f, 326f, 14f, SKIN)

        canvas.disc(103f, 170f, 20f, SKIN)
        canvas.disc(297f, 170f, 20f, SKIN)
        canvas.disc(200f, 158f, 100f, FACE)
        canvas.outlined(hair, HAIR)
        eyes(canvas)
        canvas.disc(137f, 204f, 15f, CHEEK, edge = false)
        canvas.disc(263f, 204f, 15f, CHEEK, edge = false)
        mouth(canvas)
        canvas.drawPath(logo, stroke(CREAM, 8f))

        if (mood == Mood.THINKING) {
            for (i in 0..2) {
                val up = sin(t * 4 - i * 0.9f).coerceAtLeast(0f)
                canvas.disc(318f + i * 26f, 82f - i * 16f - up * 10f, 8f + i * 2f, MANGO)
            }
        }
    }

    private fun eyes(canvas: Canvas) {
        val blink = if (phase in 0.90f..0.93f) 0.1f else 1f
        val up = if (mood == Mood.THINKING) -9f else 0f
        canvas.save()
        canvas.scale(1f, blink, 200f, 170f)
        for (x in floatArrayOf(164f, 236f)) {
            canvas.drawOval(RectF(x - 17f, 148f, x + 17f, 192f), fill(HAIR))
            canvas.drawCircle(x + 6f, 161f + up, 6f, fill(Color.WHITE))
        }
        canvas.restore()
    }

    private fun mouth(canvas: Canvas) {
        when (mood) {
            Mood.TROUBLE -> canvas.drawPath(frown, line)
            Mood.THINKING -> canvas.disc(200f, 222f, 11f, MOUTH)
            else -> {
                canvas.save()
                // Opens wider the louder you speak.
                if (mood == Mood.LISTENING) canvas.scale(1f, 0.55f + voice * 0.9f, 200f, 209f)
                canvas.outlined(smile, MOUTH)
                canvas.drawPath(tongue, fill(TONGUE))
                canvas.restore()
            }
        }
    }

    private companion object {
        val SKIN = Color.rgb(242, 185, 138)
        val FACE = Color.rgb(247, 199, 154)
        val HAIR = Color.rgb(43, 29, 23)
        val LEAF = Color.rgb(31, 138, 76)
        val MANGO = Color.rgb(255, 182, 46)
        val CORAL = Color.rgb(255, 122, 89)
        val CREAM = Color.rgb(255, 248, 232)
        val SCREEN = Color.rgb(217, 247, 200)
        val CHEEK = Color.argb(115, 255, 122, 89)
        val MOUTH = Color.rgb(140, 47, 36)
        val TONGUE = Color.rgb(255, 143, 134)
    }
}
