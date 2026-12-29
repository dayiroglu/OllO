package com.dayiroglu.ollo

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.location.Location
import android.util.AttributeSet
import android.view.View
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

class AnalogClockView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val white = context.getColor(R.color.text)

    /** The radius of the 3D dial on the 302 grid. */
    private val R3 = 150f

    /** A tap turns the 3D clock into a compass until it is tapped again. */
    private var compass = false

    /** The compass of the scene theme, which never turns into a clock. */
    var alwaysCompass = false
        set(value) {
            field = value
            compass = value
            invalidate()
        }

    /** Where the car is heading, in degrees from north; known only after it has moved. */
    private var heading: Float? = null

    init {
        setOnClickListener {
            // With a compass of its own beside it, the scene theme keeps the clock a clock.
            if (Theme3D.on && !Scene.on) {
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

    /** The turn shown, which glides towards the heading the short way round. */
    private var shown: Float? = null

    private fun polar(canvas: Canvas, degrees: Float, outer: Float, inner: Float) {
        val angle = Math.toRadians(degrees - 90.0)
        val x = cos(angle).toFloat()
        val y = sin(angle).toFloat()
        canvas.drawLine(151 + x * outer, 151 + y * outer, 151 + x * inner, 151 + y * inner, paint)
    }

    private fun drawCompass(canvas: Canvas) {
        val accent = Accent.color(context)
        val r = R3
        ThreeDraw.face(context, canvas, 151f, r, true)
        fun faded(alpha: Int) = (white and 0x00FFFFFF) or (alpha shl 24)

        val goal = heading
        var turn = 0f
        if (goal != null) {
            val from = shown ?: goal
            val gap = (goal - from + 540f) % 360f - 180f
            turn = if (abs(gap) < 0.4f) goal else (from + gap * 0.2f + 360f) % 360f
            shown = turn
            if (abs(gap) >= 0.4f) postInvalidateOnAnimation()
        }

        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        for (a in 0 until 360 step 5) {
            val long = a % 30 == 0
            val ten = a % 10 == 0
            paint.color = if (a == 0) accent else if (long) white else faded(0x66)
            paint.strokeWidth = r * if (long) 0.022f else if (ten) 0.013f else 0.008f
            polar(canvas, a - turn, r * 0.93f, r * (0.93f - if (long) 0.10f else if (ten) 0.06f else 0.035f))
        }

        paint.style = Paint.Style.FILL
        paint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        val letters = resources.getStringArray(R.array.compass_short)
        for (i in letters.indices) {
            val angle = Math.toRadians(i * 45.0 - turn - 90)
            val main = i % 2 == 0
            paint.textSize = r * if (main) 0.19f else 0.10f
            paint.color = if (i == 0) accent else if (main) white else faded(0x99)
            canvas.drawText(
                letters[i],
                151f + r * 0.70f * cos(angle).toFloat(),
                151f + r * 0.70f * sin(angle).toFloat() + paint.textSize * 0.35f,
                paint
            )
        }

        // The mark at the top, the cross and the arrow stay still; the dial turns.
        paint.color = accent
        canvas.drawPath(Path().apply {
            moveTo(151f, 151f - r * 0.91f)
            lineTo(151f - r * 0.055f, 151f - r * 0.99f)
            lineTo(151f + r * 0.055f, 151f - r * 0.99f)
            close()
        }, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = r * 0.007f
        paint.color = faded(0x30)
        canvas.drawLine(151f - r * 0.5f, 151f, 151f + r * 0.5f, 151f, paint)
        canvas.drawLine(151f, 151f - r * 0.5f, 151f, 151f + r * 0.5f, paint)

        paint.style = Paint.Style.FILL
        val names = resources.getStringArray(R.array.compass_long)
        paint.color = faded(0xE0)
        paint.textSize = r * 0.115f
        goal?.let {
            val name = names[((it + 22.5f) / 45).toInt() % 8].uppercase(Locale.getDefault())
            canvas.drawText(name, 151f, 151f - r * 0.30f, paint)
        }
        paint.color = -1
        paint.shader = LinearGradient(
            0f, 151f - r * 0.25f, 0f, 151f + r * 0.17f, 0xFF7CCBFF.toInt(), 0xFF2E7BE8.toInt(), Shader.TileMode.CLAMP
        )
        canvas.drawPath(Path().apply {
            moveTo(151f, 151f - r * 0.25f)
            lineTo(151f + r * 0.15f, 151f + r * 0.17f)
            lineTo(151f, 151f + r * 0.07f)
            lineTo(151f - r * 0.15f, 151f + r * 0.17f)
            close()
        }, paint)
        paint.shader = null
        paint.typeface = Typeface.DEFAULT
        paint.color = faded(0xB0)
        paint.textSize = r * 0.12f
        canvas.drawText(goal?.let { "${it.roundToInt() % 360}°" } ?: "--°", 151f, 151f + r * 0.40f, paint)
    }

    private fun drawThree(canvas: Canvas) {
        val accent = Accent.color(context)
        val r = R3
        ThreeDraw.face(context, canvas, 151f, r, true)
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        for (i in 0 until 60) {
            val major = i % 5 == 0
            paint.color = if (major) white else (white and 0x00FFFFFF) or 0x59000000
            paint.strokeWidth = r * if (major) 0.016f else 0.008f
            polar(canvas, i * 6f, r * 0.88f, r * (0.88f - if (major) 0.09f else 0.045f))
        }
        paint.style = Paint.Style.FILL
        paint.color = white
        paint.textSize = r * 0.14f
        paint.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        for (n in intArrayOf(12, 3, 6, 9)) {
            val angle = Math.toRadians(n * 30.0 - 90)
            canvas.drawText(
                n.toString(), 151f + r * 0.66f * cos(angle).toFloat(),
                151f + r * 0.66f * sin(angle).toFloat() + r * 0.05f, paint
            )
        }
        paint.typeface = Typeface.DEFAULT
        ThreeDraw.chrome(canvas, 151f, r)

        val now = Calendar.getInstance()
        val second = now.get(Calendar.SECOND).toFloat()
        val minute = now.get(Calendar.MINUTE) + second / 60
        val hour = now.get(Calendar.HOUR) + minute / 60
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = white
        paint.strokeWidth = r * 0.05f
        hand(canvas, hour * 30, r * 0.12f, r * 0.46f)
        paint.strokeWidth = r * 0.034f
        hand(canvas, minute * 6, r * 0.12f, r * 0.72f)
        paint.color = accent
        paint.strokeWidth = r * 0.012f
        hand(canvas, second * 6, r * 0.2f, r * 0.80f)
        paint.style = Paint.Style.FILL
        canvas.drawCircle(151f, 151f, r * 0.055f, paint)
        paint.color = context.getColor(R.color.dial_face)
        canvas.drawCircle(151f, 151f, r * 0.02f, paint)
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
        if (Theme3D.on) return if (compass) drawCompass(canvas) else drawThree(canvas)
        paint.style = Paint.Style.FILL
        paint.color = context.getColor(R.color.dial_face)
        canvas.drawCircle(151f, 151f, 150f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = orange
        canvas.drawCircle(151f, 151f, 149f, paint)

        for (i in 0 until 60) {
            val major = i % 5 == 0
            paint.color = if (major) white else context.getColor(R.color.dial_tick)
            paint.strokeWidth = if (major) 2.5f else 1.2f
            hand(canvas, i * 6f, if (major) -118f else -126f, 134f)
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
        paint.strokeWidth = 7f
        hand(canvas, (now.get(Calendar.HOUR) + minute / 60f) * 30f, 20f, 70f)
        paint.strokeWidth = 4.5f
        hand(canvas, (minute + second / 60f) * 6f, 20f, 106f)
        paint.color = orange
        paint.strokeWidth = 2f
        hand(canvas, second * 6f, 28f, 118f)
        paint.strokeCap = Paint.Cap.BUTT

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
