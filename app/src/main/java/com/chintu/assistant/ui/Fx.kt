package com.chintu.assistant.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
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
 * The two drawn things: the neon night behind, and Chintu. Both stop when they are off screen and hold still when the phone is set to remove
 * animations, so they cost nothing in the background.
 */

private const val TURN = (2 * PI).toFloat()

private fun svg(data: String): Path = PathParser.createPathFromPathData(data)

private fun stroke(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeWidth = width
    strokeCap = Paint.Cap.ROUND
    strokeJoin = Paint.Join.ROUND
    this.color = color
}

private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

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

/** The room behind the glass: three neon lights that drift very slowly. */
class AuroraView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : LivingView(context, attrs, 30_000) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val a = phase * TURN
        val r = w * 0.9f
        glow(paint, canvas, w * (0.15f + 0.10f * cos(a)), h * (0.10f + 0.05f * sin(a)), r, context.getColor(R.color.neon_green), 40)
        glow(paint, canvas, w * (0.95f + 0.08f * sin(a)), h * (0.48f + 0.07f * cos(a)), r * 0.8f, context.getColor(R.color.neon_orange), 34)
        glow(paint, canvas, w * (0.20f + 0.15f * sin(a + 2f)), h * (0.95f + 0.04f * cos(a + 2f)), r * 0.85f, context.getColor(R.color.neon_green), 20)
    }
}

/**
 * Chintu, the kid from the website, dressed for the night. He floats, waves and blinks while waiting; his mouth moves with your voice
 * while he listens; he looks up while thinking. The ring behind him says how he is doing.
 */
class ChintuView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : LivingView(context, attrs, 5_400) {
    enum class Mood(val ring: Int) {
        READY(R.color.neon_green),
        NEEDS_YOU(R.color.neon_orange),
        LISTENING(R.color.neon_green),
        THINKING(R.color.neon_green),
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

    private val line = stroke(INK, 5f)
    private val rim = stroke(RIM, 11f)
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG)
    private val legs = stroke(SKIN, 28f)
    private val arm = stroke(SKIN, 24f)
    private val sleeve = stroke(SHIRT, 34f)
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
        glow(halo, canvas, 200f, 205f, 208f * pulse, ring, 130)
        canvas.drawCircle(200f, 205f, 160f * pulse, stroke(ring and 0x00FFFFFF or (0x55 shl 24), 2f))
        canvas.save()
        canvas.scale(1f, 0.22f, 200f, 420f)
        glow(halo, canvas, 200f, 420f, 150f, ring, 110)
        canvas.restore()

        canvas.translate(0f, -7f + 7f * cos(t))
        // Light catching the outline: drawn first, so only its outer edge shows.
        for (part in listOf(feet, shorts, shirt, hair)) canvas.drawPath(part, rim)
        for (x in floatArrayOf(103f, 297f)) canvas.drawCircle(x, 170f, 20f, rim)
        canvas.drawCircle(200f, 158f, 100f, rim)
        canvas.drawPath(leftLeg, legs)
        canvas.outlined(feet, SHOE)
        canvas.outlined(shorts, Color.rgb(34, 46, 40))

        canvas.save()
        val swing = if (mood == Mood.THINKING) 0f else 8f - 8f * cos(t * 3)
        canvas.rotate(swing, 292f, 262f)
        canvas.drawPath(wavingArm, arm)
        canvas.disc(321f, 194f, 19f, SKIN)
        canvas.drawPath(wavingSleeve, sleeve)
        canvas.restore()

        canvas.outlined(shirt, SHIRT)
        canvas.drawPath(restingArm, arm)
        canvas.save()
        canvas.rotate(-14f, 122f, 332f)
        canvas.drawRoundRect(RectF(100f, 296f, 144f, 368f), 10f, 10f, fill(INK))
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
                canvas.disc(318f + i * 26f, 82f - i * 16f - up * 10f, 8f + i * 2f, ORANGE)
            }
        }
    }

    private fun eyes(canvas: Canvas) {
        val blink = if (phase in 0.90f..0.93f) 0.1f else 1f
        val up = if (mood == Mood.THINKING) -9f else 0f
        canvas.save()
        canvas.scale(1f, blink, 200f, 170f)
        for (x in floatArrayOf(164f, 236f)) {
            canvas.drawOval(RectF(x - 17f, 148f, x + 17f, 192f), fill(INK))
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
        val HAIR = Color.rgb(34, 40, 36)
        val INK = Color.rgb(12, 16, 13)
        val RIM = Color.rgb(57, 255, 106)
        val SHIRT = Color.rgb(255, 122, 0)
        val ORANGE = Color.rgb(255, 122, 0)
        val SHOE = Color.rgb(57, 255, 106)
        val CREAM = Color.rgb(255, 248, 232)
        val SCREEN = Color.rgb(57, 255, 106)
        val CHEEK = Color.argb(115, 255, 122, 89)
        val MOUTH = Color.rgb(140, 47, 36)
        val TONGUE = Color.rgb(255, 143, 134)
    }
}
