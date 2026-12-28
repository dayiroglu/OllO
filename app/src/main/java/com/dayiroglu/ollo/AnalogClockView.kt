package com.dayiroglu.ollo

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.SweepGradient
import android.location.Location
import android.util.AttributeSet
import android.view.View
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

class AnalogClockView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val white = context.getColor(R.color.text)

    /** A tap turns the 3D clock into a compass until it is tapped again. */
    private var compass = false

    /** Where the car is heading, in degrees from north; known only after it has moved. */
    private var heading: Float? = null

    init {
        setOnClickListener {
            if (Theme3D.on) {
                compass = !compass
                invalidate()
            }
        }
    }

    /** GPS gives no useful direction while standing, so the last one stays. */
    fun fix(location: Location) {
        if (!location.hasBearing() || !location.hasSpeed() || location.speed < 1.5f) return
        heading = location.bearing
        if (compass) invalidate()
    }

    private fun drawCompass(canvas: Canvas) {
        val accent = Accent.color(context)
        val muted = context.getColor(R.color.muted)
        val turn = heading ?: 0f
        ThreeDraw.dial(context, canvas, 151f, 149f, 14f)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 4f
        paint.shader = SweepGradient(151f, 151f, intArrayOf(Theme3D.BLUE, accent, Theme3D.BLUE), null)
        canvas.drawCircle(151f, 151f, 128f, paint)
        paint.shader = null

        paint.strokeCap = Paint.Cap.BUTT
        for (i in 0 until 36) {
            val major = i % 9 == 0
            paint.color = if (major) white else context.getColor(R.color.dial_tick)
            paint.strokeWidth = if (major) 2.5f else 1.2f
            hand(canvas, i * 10f - turn, if (major) -110f else -115f, 122f)
        }

        paint.style = Paint.Style.FILL
        paint.isFakeBoldText = true
        val letters = resources.getStringArray(R.array.compass_short)
        for (i in letters.indices) {
            val angle = Math.toRadians((i * 45f - turn).toDouble())
            val main = i % 2 == 0
            paint.textSize = if (main) 23f else 14f
            paint.color = if (i == 0) accent else if (main) white else muted
            canvas.drawText(
                letters[i],
                151f + 93f * sin(angle).toFloat(),
                151f - 93f * cos(angle).toFloat() + paint.textSize * 0.36f,
                paint
            )
        }

        // The mark at the top and the arrow in the middle stay still; the dial turns.
        paint.color = accent
        canvas.drawPath(Path().apply {
            moveTo(151f, 38f)
            lineTo(141f, 17f)
            lineTo(161f, 17f)
            close()
        }, paint)
        paint.color = Theme3D.BLUE
        canvas.drawPath(Path().apply {
            moveTo(151f, 92f)
            lineTo(175f, 152f)
            lineTo(151f, 139f)
            lineTo(127f, 152f)
            close()
        }, paint)

        val names = resources.getStringArray(R.array.compass_long)
        paint.color = white
        paint.textSize = 20f
        canvas.drawText(heading?.let { names[((it + 22.5f) / 45).toInt() % 8] } ?: "--", 151f, 183f, paint)
        paint.isFakeBoldText = false
        paint.color = muted
        paint.textSize = 17f
        canvas.drawText(heading?.let { "${it.roundToInt() % 360}°" } ?: "", 151f, 207f, paint)
    }

    private val tick = object : Runnable {
        override fun run() {
            invalidate()
            postDelayed(this, 1000 - System.currentTimeMillis() % 1000)
        }
    }

    // Only tick while the clock is on screen.
    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        removeCallbacks(tick)
        if (visibility == VISIBLE) post(tick)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(tick)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val orange = Accent.color(context)
        // Drawn on a 302 x 302 grid, centre 151.
        canvas.scale(width / 302f, height / 302f)
        if (Theme3D.on && compass) return drawCompass(canvas)
        if (Theme3D.on) {
            // Plain chrome, straight onto the face.
            ThreeDraw.dial(context, canvas, 151f, 149f, 14f)
            paint.style = Paint.Style.STROKE
        } else {
            paint.style = Paint.Style.FILL
            paint.color = context.getColor(R.color.dial_face)
            canvas.drawCircle(151f, 151f, 150f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f
            paint.color = orange
            canvas.drawCircle(151f, 151f, 149f, paint)
        }

        for (i in 0 until 60) {
            val major = i % 5 == 0
            paint.color = if (major) white else context.getColor(R.color.dial_tick)
            paint.strokeWidth = if (major) 2.5f else 1.2f
            hand(canvas, i * 6f, if (major) -118f else -126f, 134f)
        }

        if (Theme3D.on) {
            // The thin inner ring.
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.5f
            paint.color = white
            paint.alpha = 50
            canvas.drawCircle(151f, 151f, 78f, paint)
            paint.alpha = 255
        }

        paint.style = Paint.Style.FILL
        paint.color = white
        paint.textSize = 23f
        paint.isFakeBoldText = true
        canvas.drawText("12", 151f, 59f, paint)
        canvas.drawText("3", 251f, 159f, paint)
        canvas.drawText("6", 151f, 259f, paint)
        canvas.drawText("9", 51f, 159f, paint)
        paint.isFakeBoldText = false

        val now = Calendar.getInstance()
        val minute = now.get(Calendar.MINUTE)
        val second = now.get(Calendar.SECOND)
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = white
        if (Theme3D.on) paint.setShadowLayer(3f, 0f, 3f, 0x60000000)
        paint.strokeWidth = 7f
        hand(canvas, (now.get(Calendar.HOUR) + minute / 60f) * 30f, 20f, 70f)
        paint.strokeWidth = 4.5f
        hand(canvas, (minute + second / 60f) * 6f, 20f, 106f)
        paint.color = orange
        paint.strokeWidth = 2f
        hand(canvas, second * 6f, 28f, 118f)
        paint.strokeCap = Paint.Cap.BUTT
        paint.clearShadowLayer()

        canvas.drawCircle(151f, 151f, 8f, paint)
        paint.color = context.getColor(R.color.dial_face)
        canvas.drawCircle(151f, 151f, 3f, paint)
    }

    /** Draws a line along the given clock angle, from -tail to length away from the centre. */
    private fun hand(canvas: Canvas, degrees: Float, tail: Float, length: Float) {
        canvas.save()
        canvas.rotate(degrees, 151f, 151f)
        // A negative tail (tick marks) starts the line out near the rim.
        canvas.drawLine(151f, 151f + tail, 151f, 151f - length, paint)
        canvas.restore()
    }
}
