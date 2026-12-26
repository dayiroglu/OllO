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
            paint.color = Color.parseColor(if (i == selected) "#F2F3F5" else "#4A4B50")
            canvas.drawCircle(x, height / 2f, height * 0.22f, paint)
            x += step
        }
    }
}

/** Record with the cover art (view id disc) or the faint dial with ticks (view id dial). */
class DiscView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    var art: Bitmap? = null
        set(value) {
            if (field !== value) {
                field = value
                invalidate()
            }
        }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val note = context.getDrawable(R.drawable.ic_music)!!.mutate()

    override fun onDraw(canvas: Canvas) {
        // Drawn on a 302 x 302 grid.
        canvas.scale(width / 302f, height / 302f)
        val dial = id == R.id.dial
        val radius = if (dial) 125f else 149f
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#111215")
        canvas.drawCircle(151f, 151f, radius, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = Color.parseColor("#26272C")
        var ring = if (dial) 52f else 94f
        while (ring < radius - 4) {
            canvas.drawCircle(151f, 151f, ring, paint)
            ring += if (dial) 8f else 4f
        }
        paint.strokeWidth = 7f
        paint.color = Color.parseColor("#33FFFFFF")
        val shine = radius - 15
        canvas.drawArc(151 - shine, 151 - shine, 151 + shine, 151 + shine, 205f, 38f, false, paint)
        canvas.drawArc(151 - shine, 151 - shine, 151 + shine, 151 + shine, 25f, 38f, false, paint)

        if (dial) {
            paint.strokeWidth = 4f
            paint.strokeCap = Paint.Cap.ROUND
            paint.color = Color.parseColor("#3A3B40")
            for (i in 0..54) {
                canvas.save()
                canvas.rotate(135f + i * 5f, 151f, 151f)
                val length = 12f + 6f * sin(i * 1.7f)
                canvas.drawLine(285f, 151f, 285f + length, 151f, paint)
                canvas.restore()
            }
            paint.strokeCap = Paint.Cap.BUTT
        } else {
            paint.strokeWidth = 2f
            paint.color = Color.parseColor("#FF7A1A")
            canvas.drawCircle(151f, 151f, 150f, paint)
        }

        paint.style = Paint.Style.FILL
        val cover = art
        if (!dial && cover != null) {
            val shader = BitmapShader(cover, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val scale = 178f / minOf(cover.width, cover.height)
            shader.setLocalMatrix(Matrix().apply {
                setScale(scale, scale)
                postTranslate(151 - cover.width * scale / 2, 151 - cover.height * scale / 2)
            })
            paint.shader = shader
            paint.color = Color.WHITE
            canvas.drawCircle(151f, 151f, 89f, paint)
            paint.shader = null
        } else {
            if (!dial) {
                paint.color = Color.parseColor("#3F2617")
                canvas.drawCircle(151f, 151f, 89f, paint)
            }
            note.setTint(Color.parseColor(if (dial) "#2E2019" else "#FF7A1A"))
            note.setBounds(91, 89, 215, 213)
            note.draw(canvas)
        }
        if (!dial) {
            paint.color = Color.parseColor("#111215")
            canvas.drawCircle(151f, 151f, 8f, paint)
        }
    }
}

/** Dotted line that moves while the radio plays. */
class WaveView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    var playing = false
        set(value) {
            field = value
            invalidate()
        }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF7A1A") }

    override fun onDraw(canvas: Canvas) {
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
        paint.color = Color.parseColor("#4A4B50")
        paint.strokeWidth = 3.5f
        for (i in 0..30) {
            canvas.save()
            canvas.rotate(135f + i * 9f, 145f, 145f)
            canvas.drawLine(if (i % 5 == 0) 261f else 270f, 145f, 284f, 145f, paint)
            canvas.restore()
        }
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#1A1B1F")
        canvas.drawCircle(145f, 145f, 108f, paint)
        paint.style = Paint.Style.STROKE
        paint.color = Color.parseColor("#2C2D33")
        paint.strokeWidth = 7f
        canvas.drawCircle(145f, 145f, 105f, paint)
        paint.strokeWidth = 1.5f
        canvas.drawCircle(145f, 145f, 88f, paint)
        val share = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() /
            audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        paint.color = Color.parseColor("#9A9BA0")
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
