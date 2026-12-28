package com.dayiroglu.ollo

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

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

    /** The 3D gauge turns into today's trip for a while when tapped. */
    private var trip = false
    private val back = Runnable { showTrip(false) }

    init {
        setOnClickListener { if (Theme3D.on) showTrip(!trip) }
    }

    private fun showTrip(value: Boolean) {
        trip = value
        removeCallbacks(back)
        if (value) postDelayed(back, 8_000)
        invalidate()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(back)
        trip = false
        super.onDetachedFromWindow()
    }

    private fun drawTrip(canvas: Canvas) {
        val accent = Accent.color(context)
        val text = context.getColor(R.color.text)
        val muted = context.getColor(R.color.muted)
        ThreeDraw.dial(context, canvas, 145f, 143f, 12f)

        // The same ring of bars as the speed gauge, all dim, and the thin ring inside it.
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.BUTT
        paint.strokeWidth = 6f
        val count = 50
        for (i in 0 until count) {
            val share = i / (count - 1f)
            paint.color = Theme3D.mix(Theme3D.BLUE, accent, share)
            paint.alpha = 65
            canvas.save()
            canvas.rotate(135f + share * 270f, 145f, 145f)
            canvas.drawLine(245f, 145f, 268f, 145f, paint)
            canvas.restore()
        }
        paint.strokeWidth = 1.5f
        paint.color = text
        paint.alpha = 55
        canvas.drawArc(55f, 55f, 235f, 235f, 135f, 270f, false, paint)
        paint.alpha = 255

        Tracker.rollOver(context)
        val store = Tracker.store(context)
        val km = store.getFloat("meters", 0f) / 1000
        val millis = store.getLong("millis", 0L)
        val minutes = millis / 60_000
        val average = if (millis > 0) Units.trip(context, km * 3_600_000f / millis).roundToInt() else 0
        val locale = Locale.getDefault()

        paint.style = Paint.Style.FILL
        paint.color = muted
        paint.textSize = 18f
        canvas.drawText("TRIP", 145f, 94f, paint)
        paint.isFakeBoldText = true
        paint.color = text
        paint.textSize = 60f
        canvas.drawText(String.format(locale, "%.1f", Units.trip(context, km)), 145f, 154f, paint)
        paint.isFakeBoldText = false
        paint.color = accent
        paint.textSize = 19f
        canvas.drawText(Units.distance(context), 145f, 177f, paint)
        paint.isFakeBoldText = true
        paint.color = text
        paint.textSize = 18f
        canvas.drawText(String.format(locale, "%d:%02d", minutes / 60, minutes % 60), 107f, 206f, paint)
        canvas.drawText("$average ${if (Units.mph(context)) "mph" else "km/h"}", 180f, 206f, paint)
        paint.isFakeBoldText = false
        paint.color = muted
        paint.textSize = 14f
        val odometer = Car.odometer(context)?.let { String.format(locale, "%,d", it) } ?: "--"
        canvas.drawText("ODO $odometer ${Units.care(context)}", 145f, 229f, paint)
    }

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
        if (Theme3D.on) return if (trip) drawTrip(canvas) else drawThree(canvas)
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
