package com.dayiroglu.ollo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.View
import kotlin.math.abs
import kotlin.math.sin

/** Page indicator. */
class DotsView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    var count = 1
    var selected = 0
        set(value) {
            field = value
            invalidate()
        }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        val step = height * 0.8f
        var x = (width - step * (count - 1)) / 2
        for (i in 0 until count) {
            paint.color = context.getColor(if (i == selected) R.color.text else R.color.dot_off)
            canvas.drawCircle(x, height / 2f, height * 0.22f, paint)
            x += step
        }
    }
}

/** Record with the cover art (view id disc) or the dial with sound bars (view id dial). */
class DiscView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    var art: Bitmap? = null
        set(value) {
            if (field !== value) {
                field = value
                shader = value?.let { coverShader(it) }
                invalidate()
            }
        }
    var playing = false
        set(value) {
            field = value
            lastFrame = 0L
            invalidate()
        }
    private var shader: BitmapShader? = null
    private var angle = 0f
    private var lastFrame = 0L
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val note = context.getDrawable(R.drawable.ic_music)!!.mutate()

    private fun coverShader(cover: Bitmap) = BitmapShader(cover, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
        val scale = 178f / minOf(cover.width, cover.height)
        setLocalMatrix(Matrix().apply {
            setScale(scale, scale)
            postTranslate(151 - cover.width * scale / 2, 151 - cover.height * scale / 2)
        })
    }

    override fun onDraw(canvas: Canvas) {
        // Drawn on a 302 x 302 grid.
        canvas.scale(width / 302f, height / 302f)
        if (id == R.id.dial) drawDial(canvas) else drawRecord(canvas)
        if (playing && isShown) postInvalidateDelayed(33)
    }

    private fun drawGrooves(canvas: Canvas, radius: Float, first: Float, step: Float) {
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#111215")
        canvas.drawCircle(151f, 151f, radius, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = Color.parseColor("#26272C")
        var ring = first
        while (ring < radius - 4) {
            canvas.drawCircle(151f, 151f, ring, paint)
            ring += step
        }
        paint.strokeWidth = 7f
        paint.color = Color.parseColor("#33FFFFFF")
        val shine = radius - 15
        canvas.drawArc(151 - shine, 151 - shine, 151 + shine, 151 + shine, 205f, 38f, false, paint)
        canvas.drawArc(151 - shine, 151 - shine, 151 + shine, 151 + shine, 25f, 38f, false, paint)
    }

    private fun drawNote(canvas: Canvas, color: Int) {
        note.setTint(color)
        note.setBounds(91, 89, 215, 213)
        note.draw(canvas)
    }

    private fun drawRecord(canvas: Canvas) {
        // One turn every twenty seconds.
        val now = android.os.SystemClock.uptimeMillis()
        if (playing && lastFrame != 0L) angle = (angle + (now - lastFrame).coerceAtMost(100) * 0.018f) % 360
        lastFrame = now

        canvas.save()
        canvas.rotate(angle, 151f, 151f)
        drawGrooves(canvas, 149f, 94f, 4f)
        paint.style = Paint.Style.FILL
        if (shader != null) {
            paint.shader = shader
            paint.color = Color.WHITE
            canvas.drawCircle(151f, 151f, 89f, paint)
            paint.shader = null
        } else {
            paint.color = Accent.mix(context, Color.parseColor("#111215"), 0.25f)
            canvas.drawCircle(151f, 151f, 89f, paint)
            drawNote(canvas, Accent.color(context))
        }
        canvas.restore()

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = Accent.color(context)
        canvas.drawCircle(151f, 151f, 150f, paint)
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#111215")
        canvas.drawCircle(151f, 151f, 8f, paint)
    }

    /** The 3D theme shows sound bars where the classic dial has the cover. */
    private fun drawEqualizer(canvas: Canvas) {
        ThreeDraw.face(context, canvas, 151f, 92f)
        val accent = Accent.color(context)
        val time = android.os.SystemClock.uptimeMillis() / 1000.0
        val bars = 11
        paint.style = Paint.Style.FILL
        for (i in 0 until bars) {
            val envelope = 0.45f + 0.55f * sin(Math.PI * (i + 0.5) / bars).toFloat()
            val wave = if (playing) abs(sin(time * 3.1 + i * 0.9) * sin(time * 1.3 + i * 0.47))
            else abs(sin(i * 1.3) * 0.5)
            val half = 6f + 50f * envelope * wave.toFloat()
            val x = 151f + (i - bars / 2) * 13f
            paint.color = Theme3D.mix(Theme3D.BLUE, accent, i / (bars - 1f))
            canvas.drawRoundRect(x - 4f, 151f - half, x + 4f, 151f + half, 4f, 4f, paint)
        }
    }

    // The bars move with a pattern, not the real audio: that would need microphone permission.
    private fun drawDial(canvas: Canvas) {
        drawGrooves(canvas, 125f, 52f, 8f)
        if (Theme3D.on) {
            drawEqualizer(canvas)
        } else if (shader != null) {
            paint.style = Paint.Style.FILL
            paint.shader = shader
            paint.color = Color.WHITE
            canvas.drawCircle(151f, 151f, 89f, paint)
            paint.shader = null
        } else {
            drawNote(canvas, Accent.color(context))
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4.5f
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = Accent.color(context)
        val time = android.os.SystemClock.uptimeMillis() / 1000.0
        for (i in 0..71) {
            val length = if (playing) {
                9f + 13f * abs(sin(time * 1.8 + i * 0.7) * sin(time * 0.8 + i * 0.31)).toFloat()
            } else {
                16f + 5f * sin(i * 1.7f)
            }
            canvas.save()
            canvas.rotate(i * 5f, 151f, 151f)
            canvas.drawLine(299f - length, 151f, 299f, 151f, paint)
            canvas.restore()
        }
        paint.strokeCap = Paint.Cap.BUTT
    }
}

/** Sound wave in the accent colour; it moves slowly while the radio plays. */
class WaveView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    var playing = false
        set(value) {
            field = value
            invalidate()
        }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        paint.color = Accent.color(context)
        val bars = 61
        val step = width / bars.toFloat()
        val time = android.os.SystemClock.uptimeMillis() / 450.0
        for (i in 0 until bars) {
            // Tall towards the middle, flat at both ends.
            val envelope = sin(Math.PI * (i + 0.5) / bars)
            val wave = if (playing) abs(sin(time + i * 0.7) * sin(time * 0.6 + i * 0.23))
            else abs(sin(i * 0.9) * sin(i * 0.31 + 1))
            val half = (height / 2f * envelope * envelope * wave).toFloat() + 1f
            val x = step * i + step * 0.2f
            canvas.drawRoundRect(x, height / 2f - half, x + step * 0.55f, height / 2f + half, step, step, paint)
        }
        if (playing && isShown) postInvalidateDelayed(40)
    }
}

/** The tuning dial of the radio page. */
class TunerView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    var frequency: String? = null
        set(value) {
            field = value
            invalidate()
        }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        // Drawn on a 400 x 400 grid.
        canvas.scale(width / 400f, height / 400f)
        val accent = Accent.color(context)
        val muted = context.getColor(R.color.muted)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        for (i in 0..45) {
            val angle = 135f + i * 6f
            paint.color = if (i % 9 == 0) accent else context.getColor(R.color.dot_off)
            canvas.save()
            canvas.rotate(angle, 200f, 200f)
            canvas.drawLine(if (i % 9 == 0) 346f else 350f, 200f, 362f, 200f, paint)
            canvas.restore()
        }

        paint.color = accent
        for ((stroke, alpha) in listOf(18f to 30, 10f to 60, 4f to 255)) {
            paint.strokeWidth = stroke
            paint.alpha = alpha
            canvas.drawCircle(200f, 200f, 137f, paint)
        }
        paint.alpha = 255

        paint.style = Paint.Style.FILL
        paint.color = context.getColor(R.color.knob_face)
        canvas.drawCircle(200f, 200f, 118f, paint)
        paint.color = accent
        canvas.drawRoundRect(196f, 70f, 204f, 108f, 4f, 4f, paint)

        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.DEFAULT
        paint.textSize = 15f
        paint.color = muted
        val labels = listOf(
            Triple("87.5", 70f, 330f), Triple("90.0", 18f, 205f), Triple("98.5", 70f, 80f),
            Triple("103.5", 332f, 80f), Triple("108.0", 381f, 205f), Triple("108.0", 332f, 330f)
        )
        for ((label, x, y) in labels) canvas.drawText(label, x, y, paint)
        paint.textSize = 13f
        canvas.drawText("STEREO  •  RDS", 200f, 285f, paint)
        paint.textSize = 24f
        canvas.drawText("MHz", 200f, 245f, paint)
        paint.color = context.getColor(R.color.text)
        paint.typeface = Typeface.DEFAULT_BOLD
        canvas.drawText(frequency ?: "--.-", 200f, 208f, paint.apply { textSize = 68f })
    }
}

/** The person being called: initials or the last digit inside sounding rings. */
class CallerView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    var letter = ""
        set(value) {
            field = value
            invalidate()
        }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        // Drawn on a 260 x 182 grid.
        canvas.scale(width / 260f, height / 182f)
        val accent = Accent.color(context)
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = accent
        paint.strokeWidth = 1.5f
        for ((radius, alpha) in listOf(73f to 110, 86f to 55)) {
            paint.alpha = alpha
            canvas.drawCircle(130f, 91f, radius, paint)
        }
        paint.strokeWidth = 4f
        for ((radius, alpha) in listOf(96f to 160, 108f to 100, 120f to 50)) {
            paint.alpha = alpha
            canvas.drawArc(130 - radius, 91 - radius, 130 + radius, 91 + radius, -16f, 32f, false, paint)
            canvas.drawArc(130 - radius, 91 - radius, 130 + radius, 91 + radius, 164f, 32f, false, paint)
        }
        paint.alpha = 255
        paint.style = Paint.Style.FILL
        paint.color = context.getColor(R.color.raised)
        canvas.drawCircle(130f, 91f, 61f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = accent
        canvas.drawCircle(130f, 91f, 61f, paint)
        paint.style = Paint.Style.FILL
        paint.color = context.getColor(R.color.text)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = 48f
        canvas.drawText(letter, 130f, 108f, paint)
    }
}
