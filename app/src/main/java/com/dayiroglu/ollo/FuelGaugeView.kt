package com.dayiroglu.ollo

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.math.ceil

/** A six bar tank; [level] is null while unknown. */
class FuelGaugeView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    var level: Float? = null
        set(value) {
            field = value
            invalidate()
        }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        // Drawn on a 138 x 237 grid.
        canvas.scale(width / 138f, height / 237f)
        paint.style = Paint.Style.FILL
        paint.color = context.getColor(R.color.text)
        canvas.drawRoundRect(43f, 0f, 95f, 24f, 6f, 6f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 6f
        canvas.drawRoundRect(3f, 20f, 135f, 234f, 20f, 20f, paint)
        paint.style = Paint.Style.FILL
        val share = level
        val bars = if (share == null) 0 else ceil(share * 6).toInt()
        val full = if (bars <= 1) Color.parseColor("#EF5B5B") else Accent.color(context)
        for (i in 0 until 6) {
            paint.color = if (i >= 6 - bars) full else context.getColor(R.color.raised)
            val top = 31f + i * 33.5f
            canvas.drawRoundRect(14f, top, 124f, top + 28f, 4f, 4f, paint)
        }
    }
}
