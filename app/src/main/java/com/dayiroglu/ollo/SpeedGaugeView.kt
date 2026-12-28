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

        // A thin ring, open at the bottom for the gear pill.
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.5f
        paint.color = text
        paint.alpha = 55
        canvas.drawArc(55f, 55f, 235f, 235f, 135f, 270f, false, paint)
        paint.alpha = 255

        paint.style = Paint.Style.FILL
        paint.isFakeBoldText = true
        paint.color = if (warning) LOW_RED else text
        paint.textSize = 70f
        canvas.drawText(speed?.toString() ?: "--", 145f, 159f, paint)
        paint.color = if (warning) LOW_RED else accent
        paint.textSize = 19f
        canvas.drawText(if (Units.mph(context)) "mph" else "km/h", 145f, 188f, paint)

        // N while standing, D while moving.
        val moving = (speed ?: 0) > 0
        paint.color = context.getColor(R.color.three_face_edge)
        canvas.drawRoundRect(105f, 203f, 185f, 233f, 15f, 15f, paint)
        paint.color = context.getColor(R.color.three_key_top)
        val left = if (moving) 146f else 108f
        canvas.drawRoundRect(left, 206f, left + 36f, 230f, 12f, 12f, paint)
        paint.textSize = 17f
        paint.color = if (moving) context.getColor(R.color.muted) else accent
        canvas.drawText("N", 126f, 224f, paint)
        paint.color = if (moving) accent else context.getColor(R.color.muted)
        canvas.drawText("D", 164f, 224f, paint)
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
