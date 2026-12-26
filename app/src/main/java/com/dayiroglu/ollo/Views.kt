package com.dayiroglu.ollo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.media.AudioManager
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.atan2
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
        // One turn every eight seconds.
        val now = android.os.SystemClock.uptimeMillis()
        if (playing && lastFrame != 0L) angle = (angle + (now - lastFrame).coerceAtMost(100) * 0.045f) % 360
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

    // The bars move with a pattern, not the real audio: that would need microphone permission.
    private fun drawDial(canvas: Canvas) {
        drawGrooves(canvas, 122f, 52f, 8f)
        drawNote(canvas, Accent.mix(context, Color.parseColor("#111215"), 0.18f))
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = if (playing) Accent.color(context) else Color.parseColor("#3A3B40")
        val time = android.os.SystemClock.uptimeMillis() / 1000.0
        for (i in 0..54) {
            val length = if (playing) {
                4f + 15f * kotlin.math.abs(sin(time * 5 + i * 0.7) * sin(time * 2.3 + i * 0.31)).toFloat()
            } else {
                11f + 5f * sin(i * 1.7f)
            }
            canvas.save()
            canvas.rotate(135f + i * 5f, 151f, 151f)
            canvas.drawLine(280f, 151f, 280f + length, 151f, paint)
            canvas.restore()
        }
        paint.strokeCap = Paint.Cap.BUTT
    }
}

/** Dotted line that moves while the radio plays. */
class WaveView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    var playing = false
        set(value) {
            field = value
            invalidate()
        }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        paint.color = Accent.color(context)
        val step = width / 38f
        val time = System.currentTimeMillis() / 160.0
        for (i in 0 until 38) {
            val half = if (playing) (height / 2.5f) * kotlin.math.abs(sin(time + i * 0.7)).toFloat() else 0f
            val x = step * i + step / 4
            canvas.drawRoundRect(x, height / 2f - half - step / 4, x + step / 2, height / 2f + half + step / 4, step / 4, step / 4, paint)
        }
        if (playing && isShown) postInvalidateDelayed(80)
    }
}

/** Media volume knob; drag around it to change. */
class KnobView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        // Drawn on a 290 x 290 grid.
        canvas.scale(width / 290f, height / 290f)
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = context.getColor(R.color.dot_off)
        paint.strokeWidth = 3.5f
        for (i in 0..30) {
            canvas.save()
            canvas.rotate(135f + i * 9f, 145f, 145f)
            canvas.drawLine(if (i % 5 == 0) 261f else 270f, 145f, 284f, 145f, paint)
            canvas.restore()
        }
        paint.style = Paint.Style.FILL
        paint.color = context.getColor(R.color.knob_face)
        canvas.drawCircle(145f, 145f, 108f, paint)
        paint.style = Paint.Style.STROKE
        paint.color = context.getColor(R.color.track)
        paint.strokeWidth = 7f
        canvas.drawCircle(145f, 145f, 105f, paint)
        paint.strokeWidth = 1.5f
        canvas.drawCircle(145f, 145f, 88f, paint)
        val share = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() /
            audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        paint.color = context.getColor(R.color.knob_mark)
        paint.strokeWidth = 10f
        canvas.save()
        canvas.rotate(135f + share * 270f, 145f, 145f)
        canvas.drawLine(200f, 145f, 232f, 145f, paint)
        canvas.restore()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        parent.requestDisallowInterceptTouchEvent(true)
        val angle = Math.toDegrees(atan2(event.y - height / 2.0, event.x - width / 2.0))
        val turned = (angle - 135 + 360) % 360
        // The bottom quarter is the dead zone between minimum and maximum.
        if (turned <= 270 && event.actionMasked != MotionEvent.ACTION_CANCEL) {
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(turned / 270 * max).toInt(), 0)
            invalidate()
        }
        return true
    }
}
