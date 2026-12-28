package com.dayiroglu.ollo

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.location.Location
import android.util.AttributeSet
import android.view.View
import java.util.Calendar
import java.util.Locale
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
        ThreeDraw.face(context, canvas, 151f, 148f)

        // The same coloured frame as round the cockpit: a soft glow, the line and a faint one inside.
        fun rim(alpha: Int, width: Float, radius: Float) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = width
            paint.color = -1
            paint.shader = LinearGradient(
                3f, 0f, 299f, 0f,
                (Theme3D.BLUE and 0x00FFFFFF) or (alpha shl 24), (accent and 0x00FFFFFF) or (alpha shl 24),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(151f, 151f, radius, paint)
            paint.shader = null
        }
        rim(40, 7f, 147f)
        rim(255, 3f, 147f)
        rim(70, 1f, 142f)

        // Ticks every ten degrees, long ones every thirty; north has the accent colour.
        paint.strokeCap = Paint.Cap.BUTT
        for (i in 0 until 36) {
            val major = i % 3 == 0
            paint.color = if (i == 0) accent else if (major) white else muted
            paint.strokeWidth = if (major) 3.5f else 1.8f
            hand(canvas, i * 10f - turn, if (major) -123f else -129f, 140f)
        }

        // The inner ring with its cross.
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.2f
        paint.color = white
        paint.alpha = 45
        canvas.drawCircle(151f, 151f, 78f, paint)
        canvas.drawLine(73f, 151f, 229f, 151f, paint)
        canvas.drawLine(151f, 73f, 151f, 229f, paint)
        paint.alpha = 255

        paint.style = Paint.Style.FILL
        paint.isFakeBoldText = true
        val letters = resources.getStringArray(R.array.compass_short)
        for (i in letters.indices) {
            val angle = Math.toRadians((i * 45f - turn).toDouble())
            val main = i % 2 == 0
            paint.textSize = if (main) 30f else 15f
            paint.color = if (i == 0) accent else if (main) white else muted
            canvas.drawText(
                letters[i],
                151f + 103f * sin(angle).toFloat(),
                151f - 103f * cos(angle).toFloat() + paint.textSize * 0.36f,
                paint
            )
        }

        // The mark at the top and the arrow in the middle stay still; the dial turns.
        paint.color = accent
        canvas.drawPath(Path().apply {
            moveTo(151f, 18f)
            lineTo(142f, 3f)
            lineTo(160f, 3f)
            close()
        }, paint)
        paint.color = -1
        paint.shader = LinearGradient(0f, 115f, 0f, 177f, 0xFF6FC4FF.toInt(), 0xFF2A6FD6.toInt(), Shader.TileMode.CLAMP)
        canvas.drawPath(Path().apply {
            moveTo(151f, 114f)
            lineTo(173f, 177f)
            lineTo(151f, 162f)
            lineTo(129f, 177f)
            close()
        }, paint)
        paint.shader = null

        val names = resources.getStringArray(R.array.compass_long)
        val name = heading?.let { names[((it + 22.5f) / 45).toInt() % 8].uppercase(Locale.getDefault()) } ?: "--"
        paint.color = white
        paint.textSize = 19f
        canvas.drawText(name, 151f, 106f, paint)
        paint.textSize = 18f
        canvas.drawText(heading?.let { "${it.roundToInt() % 360}°" } ?: "--°", 151f, 211f, paint)
        paint.isFakeBoldText = false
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
