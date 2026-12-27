package com.dayiroglu.ollo

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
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

    override fun onDraw(canvas: Canvas) {
        // Drawn on a 290 x 290 grid.
        canvas.scale(width / 290f, height / 290f)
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
