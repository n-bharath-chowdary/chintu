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
 * The drawn things: the neon night behind, the caller's rings, and Chintu. Both stop when they are off screen and hold still when the phone is set to remove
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

/** The room behind the glass: neon light, a floor grid coming towards you, drifting sparks and a scan line. */
class AuroraView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : LivingView(context, attrs, 12_000) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = stroke(Color.WHITE, 1f)
    private val dot = fill(Color.WHITE)
    private val green = context.getColor(R.color.neon_green)
    private val orange = context.getColor(R.color.neon_orange)

    private fun alpha(color: Int, value: Int) = color and 0x00FFFFFF or (value.coerceIn(0, 255) shl 24)

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val px = resources.displayMetrics.density
        val a = phase * TURN
        val r = w * 0.9f
        glow(paint, canvas, w * (0.15f + 0.10f * cos(a)), h * (0.10f + 0.05f * sin(a)), r, green, 40)
        glow(paint, canvas, w * (0.95f + 0.08f * sin(a)), h * (0.48f + 0.07f * cos(a)), r * 0.8f, orange, 34)
        glow(paint, canvas, w * (0.20f + 0.15f * sin(a + 2f)), h * (0.95f + 0.04f * cos(a + 2f)), r * 0.85f, green, 20)

        // The floor grid. Rows are closer together further away.
        line.strokeWidth = px
        val horizon = h * 0.66f
        for (i in 0 until 10) {
            val near = ((i + phase * 8f) % 10f) / 10f
            val y = horizon + (h - horizon) * near * near
            line.color = alpha(green, (70 * near).toInt())
            canvas.drawLine(0f, y, w, y, line)
        }
        line.color = alpha(green, 28)
        for (i in -6..6) canvas.drawLine(w / 2f + i * w * 0.045f, horizon, w / 2f + i * w * 0.24f, h, line)

        // Sparks rising, each at its own pace; whole turns, so the loop has no jump.
        for (i in 0 until 36) {
            val x = w * ((i * 0.754878f) % 1f) + 6f * px * sin(a * 2 + i)
            val y = h * (1f - (((i * 0.569840f) + phase * (1 + i % 3)) % 1f))
            dot.color = alpha(if (i % 7 == 0) orange else green, 50 + (60 * (0.5f + 0.5f * sin(a * 3 + i))).toInt())
            canvas.drawCircle(x, y, (1f + i % 3 * 0.6f) * px, dot)
        }

        // The scan line and its trail.
        val scan = h * ((phase * 2f) % 1f)
        for (i in 0 until 14) {
            line.color = alpha(green, 46 - i * 3)
            canvas.drawLine(0f, scan - i * 2f * px, w, scan - i * 2f * px, line)
        }

        // Signal bars down both edges.
        line.strokeWidth = 2f * px
        for (i in 0 until 22) {
            val y = h * 0.14f + i * 9f * px
            val long = (4f + 14f * (0.5f + 0.5f * sin(a * (3 + i % 4) + i * 1.7f))) * px
            line.color = alpha(green, 55)
            canvas.drawLine(0f, y, long, y, line)
            line.color = alpha(orange, 45)
            canvas.drawLine(w - long * 0.8f, y + h * 0.3f, w, y + h * 0.3f, line)
        }
    }
}

/** Turning rings around whoever is calling. */
class HudRingView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : LivingView(context, attrs, 8_000) {
    private val green = context.getColor(R.color.neon_green)
    private val orange = context.getColor(R.color.neon_orange)
    private val arc = stroke(Color.WHITE, 1f)
    private val box = RectF()

    override fun onDraw(canvas: Canvas) {
        val px = resources.displayMetrics.density
        val cx = width / 2f
        val cy = height / 2f
        val full = min(cx, cy) - 4f * px
        val turn = phase * 360f

        fun arcs(radius: Float, start: Float, sweep: Float, count: Int, color: Int, thick: Float) {
            box.set(cx - radius, cy - radius, cx + radius, cy + radius)
            arc.color = color
            arc.strokeWidth = thick * px
            for (i in 0 until count) canvas.drawArc(box, start + i * 360f / count, sweep, false, arc)
        }

        arcs(full, turn, 70f, 3, green and 0x00FFFFFF or (0xAA shl 24), 2f)
        arcs(full - 9f * px, -turn * 2, 24f, 6, orange and 0x00FFFFFF or (0x99 shl 24), 3f)
        arcs(full - 17f * px, turn * 3, 2f, 60, green and 0x00FFFFFF or (0x66 shl 24), 4f)
        // A ring that leaves the middle and fades, twice a turn.
        val pulse = (phase * 4f) % 1f
        arcs(full * (0.55f + 0.45f * pulse), 0f, 360f, 1, green and 0x00FFFFFF or ((0x70 * (1f - pulse)).toInt() shl 24), 1.5f)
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
