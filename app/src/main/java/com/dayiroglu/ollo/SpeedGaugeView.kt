package com.dayiroglu.ollo

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import kotlin.math.abs

class SpeedGaugeView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    /** Speed in the chosen unit, or null while unknown. */
    var speed: Int? = null
        set(value) {
            field = value
            invalidate()
        }

    var warning = false
        set(value) {
            field = value
            invalidate()
        }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    /** The part of the ring that is filled; it glides towards the speed. */
    private var filled = 0f

    private fun drawThree(canvas: Canvas) {
        val accent = Accent.color(context)
        val text = context.getColor(R.color.text)
        ThreeDraw.dial(context, canvas, 145f, 143f, 12f)

        val top = if (Units.mph(context)) 140f else 220f
        val target = ((speed ?: 0) / top).coerceIn(0f, 1f)
        filled += (target - filled) * 0.15f
        if (abs(target - filled) < 0.002f) filled = target else postInvalidateOnAnimation()
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.BUTT
        paint.strokeWidth = 6f
        val count = 50
        for (i in 0 until count) {
            val share = i / (count - 1f)
            val color = if (warning) LOW_RED else Theme3D.mix(Theme3D.BLUE, accent, share)
            paint.color = color
            if (filled <= 0f || share > filled) paint.alpha = 60
            canvas.save()
            canvas.rotate(135f + share * 270f, 145f, 145f)
            canvas.drawLine(245f, 145f, 268f, 145f, paint)
            canvas.restore()
        }
        paint.alpha = 255

        ThreeDraw.face(context, canvas, 145f, 87f)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = -1
        paint.shader = LinearGradient(
            58f, 0f, 232f, 0f, Theme3D.BLUE, if (warning) LOW_RED else accent, Shader.TileMode.CLAMP
        )
        canvas.drawCircle(145f, 145f, 87f, paint)
        paint.shader = null

        paint.style = Paint.Style.FILL
        paint.isFakeBoldText = true
        paint.color = if (warning) LOW_RED else text
        paint.textSize = 66f
        canvas.drawText(speed?.toString() ?: "--", 145f, 152f, paint)
        paint.color = if (warning) LOW_RED else accent
        paint.textSize = 18f
        canvas.drawText(if (Units.mph(context)) "mph" else "km/h", 145f, 176f, paint)

        // N while standing, D while moving; it stays inside the inner circle.
        val moving = (speed ?: 0) > 0
        paint.color = context.getColor(R.color.three_face_edge)
        canvas.drawRoundRect(111f, 186f, 179f, 208f, 11f, 11f, paint)
        paint.color = context.getColor(R.color.three_key_top)
        val left = if (moving) 146f else 113f
        canvas.drawRoundRect(left, 188f, left + 31f, 206f, 9f, 9f, paint)
        paint.textSize = 13f
        paint.color = if (moving) context.getColor(R.color.muted) else accent
        canvas.drawText("N", 128.5f, 202f, paint)
        paint.color = if (moving) accent else context.getColor(R.color.muted)
        canvas.drawText("D", 161.5f, 202f, paint)
        paint.isFakeBoldText = false
    }

    override fun onDraw(canvas: Canvas) {
        // Drawn on a 290 x 290 grid.
        canvas.scale(width / 290f, height / 290f)
        if (Theme3D.on) return drawThree(canvas)
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = context.getColor(R.color.track)
        paint.strokeWidth = 18f
        canvas.drawArc(11f, 11f, 279f, 279f, 135f, 270f, false, paint)

        val top = if (Units.mph(context)) 140f else 220f
        val target = ((speed ?: 0) / top).coerceIn(0f, 1f)
        filled += (target - filled) * 0.15f
        if (abs(target - filled) < 0.002f) filled = target else postInvalidateOnAnimation()
        if (filled > 0f) {
            paint.color = if (warning) LOW_RED else Accent.color(context)
            canvas.drawArc(11f, 11f, 279f, 279f, 135f, 270f * filled, false, paint)
        }

        paint.color = context.getColor(R.color.gauge_tick)
        paint.strokeWidth = 2.5f
        paint.strokeCap = Paint.Cap.BUTT
        for (i in 0..10) {
            canvas.save()
            canvas.rotate(135f + i * 27f, 145f, 145f)
            canvas.drawLine(240f, 145f, 253f, 145f, paint)
            canvas.restore()
        }

        paint.style = Paint.Style.FILL
        paint.color = if (warning) LOW_RED else context.getColor(R.color.text)
        paint.textSize = 72f
        canvas.drawText(speed?.toString() ?: "--", 145f, 162f, paint)
        paint.color = context.getColor(R.color.muted)
        paint.textSize = 24f
        canvas.drawText(if (Units.mph(context)) "MPH" else "KM/H", 145f, 207f, paint)
    }
}
