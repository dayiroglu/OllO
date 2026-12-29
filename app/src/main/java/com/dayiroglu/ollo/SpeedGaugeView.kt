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
    /** The radius of the 3D dial on the 290 grid. */
    private val R3 = 144f

    /** Told of every new speed; the road of the scene theme follows it. */
    var onSpeed: (Int?) -> Unit = {}

    /** Speed in the chosen unit, or null while unknown. */
    var speed: Int? = null
        set(value) {
            field = value
            onSpeed(value)
            invalidate()
        }

    var warning = false
        set(value) {
            field = value
            invalidate()
        }

    /** Whether the scene behind the half circle is a day picture: its ink is dark then, white otherwise. */
    var daylight = false
        set(value) {
            field = value
            invalidate()
        }

    private val sceneInk get() = if (daylight) 0xFF15181F.toInt() else 0xFFFFFFFF.toInt()
    private val sceneMuted get() = if (daylight) 0xFF454B5A.toInt() else 0xD9FFFFFF.toInt()

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    /** The part of the ring that is filled; it glides towards the speed. */
    private var filled = 0f

    /** The 3D gauge turns into today's trip for a while when tapped. */
    private var trip = false
    private val back = Runnable { showTrip(false) }

    init {
        setOnClickListener { if (Theme3D.on) showTrip(!trip) }
        // Holding the trip page starts the trip from zero.
        setOnLongClickListener {
            if (trip) {
                resetTrip()
                showTrip(true)
            }
            trip
        }
    }

    /** Only the trip is zeroed: today's figures and the odometer go on. A new day clears the marks too. */
    private fun resetTrip() {
        Tracker.rollOver(context)
        val store = Tracker.store(context)
        store.edit()
            .putFloat("trip_from_meters", store.getFloat("meters", 0f))
            .putLong("trip_from_millis", store.getLong("millis", 0L))
            .apply()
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

    /** Face, chrome, the ring of bars from blue to the accent colour and the thin ring inside them. */
    private fun drawBase(canvas: Canvas, lit: Int) {
        val accent = Accent.color(context)
        val light = Look.isLight(context)
        val cool = if (light) 0xFF2F9BDB.toInt() else 0xFF56BEF5.toInt()
        ThreeDraw.face(context, canvas, 145f, R3, false)
        ThreeDraw.chrome(canvas, 145f, R3)

        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.BUTT
        paint.strokeWidth = R3 * 0.17f
        val bars = R3 * 0.785f
        val step = 270f / 60
        for (i in 0 until 60) {
            val color = if (warning) LOW_RED else Theme3D.mix(cool, accent, i / 59f)
            paint.color = if (i < lit) color else (color and 0x00FFFFFF) or (if (light) 0x40000000 else 0x38000000)
            canvas.drawArc(
                145f - bars, 145f - bars, 145f + bars, 145f + bars,
                135f + i * step + 0.45f, step - 0.9f, false, paint
            )
        }
        val inner = R3 * 0.625f
        paint.strokeWidth = 1.5f
        paint.color = (context.getColor(R.color.text) and 0x00FFFFFF) or 0x38000000
        canvas.drawArc(145f - inner, 145f - inner, 145f + inner, 145f + inner, 135f, 270f, false, paint)
    }

    private fun drawTrip(canvas: Canvas) {
        val accent = Accent.color(context)
        val text = context.getColor(R.color.text)
        val muted = context.getColor(R.color.muted)
        drawBase(canvas, 0)

        Tracker.rollOver(context)
        val store = Tracker.store(context)
        val km = (store.getFloat("meters", 0f) - store.getFloat("trip_from_meters", 0f)) / 1000
        val millis = store.getLong("millis", 0L) - store.getLong("trip_from_millis", 0L)
        val minutes = millis / 60_000
        val average = if (millis > 0) Units.trip(context, km * 3_600_000f / millis).roundToInt() else 0
        val locale = Locale.getDefault()

        fun line(value: String, x: Float, y: Float, size: Float, color: Int, bold: Boolean = true) {
            paint.style = Paint.Style.FILL
            paint.color = color
            paint.textSize = R3 * size
            paint.isFakeBoldText = bold
            canvas.drawText(value, 145f + R3 * x, 145f + R3 * y, paint)
        }
        line("TRIP", 0f, -0.36f, 0.11f, muted)
        line(String.format(locale, "%.1f", Units.trip(context, km)), 0f, 0.06f, 0.40f, text)
        line(Units.distance(context), 0f, 0.22f, 0.12f, accent)
        line(String.format(locale, "%d:%02d", minutes / 60, minutes % 60), -0.27f, 0.42f, 0.115f, text)
        line("$average ${if (Units.mph(context)) "mph" else "km/h"}", 0.27f, 0.42f, 0.115f, text)
        val odometer = Car.odometer(context)?.let { String.format(locale, "%,d", it) } ?: "--"
        line("ODO  $odometer ${Units.care(context)}", 0f, 0.58f, 0.085f, muted, false)
        paint.isFakeBoldText = false
    }

    private fun drawThree(canvas: Canvas) {
        val accent = Accent.color(context)
        val light = Look.isLight(context)
        val top = if (Units.mph(context)) 140f else 220f
        val target = ((speed ?: 0) / top).coerceIn(0f, 1f)
        filled += (target - filled) * 0.15f
        if (abs(target - filled) < 0.002f) filled = target else postInvalidateOnAnimation()
        drawBase(canvas, (filled * 60).roundToInt())

        paint.style = Paint.Style.FILL
        paint.isFakeBoldText = true
        paint.color = if (warning) LOW_RED else context.getColor(R.color.text)
        paint.textSize = R3 * 0.46f
        canvas.drawText(speed?.toString() ?: "--", 145f, 145f + R3 * 0.10f, paint)
        paint.color = if (warning) LOW_RED else accent
        paint.textSize = R3 * 0.13f
        canvas.drawText(if (Units.mph(context)) "mph" else "km/h", 145f, 145f + R3 * 0.29f, paint)

        // N while standing, D while moving.
        val moving = (speed ?: 0) > 0
        val off = if (light) 0xFF8A909B.toInt() else 0x66FFFFFF
        paint.color = if (light) 0x0D000000 else 0x14FFFFFF
        canvas.drawRoundRect(105f, 203f, 185f, 233f, 15f, 15f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.2f
        paint.color = if (light) 0x26000000 else 0x26FFFFFF
        canvas.drawRoundRect(105f, 203f, 185f, 233f, 15f, 15f, paint)
        paint.style = Paint.Style.FILL
        paint.color = if (light) (accent and 0x00FFFFFF) or 0x24000000 else 0x33FFFFFF
        val left = if (moving) 146f else 108f
        canvas.drawRoundRect(left, 206f, left + 36f, 230f, 12f, 12f, paint)
        paint.textSize = 17f
        paint.color = if (moving) off else accent
        canvas.drawText("N", 126f, 224f, paint)
        paint.color = if (moving) accent else off
        canvas.drawText("D", 164f, 224f, paint)
        paint.isFakeBoldText = false
    }

    /** The half circle of the scene theme: nothing inside, so the sky shows through. */
    private fun drawArch(canvas: Canvas, lit: Int) {
        val accent = Accent.color(context)
        val light = daylight
        val cool = if (light) 0xFF2F9BDB.toInt() else 0xFF56BEF5.toInt()
        val ink = sceneInk and 0x00FFFFFF
        fun ring(radius: Float, width: Float, color: Int) {
            paint.style = Paint.Style.STROKE
            paint.strokeCap = Paint.Cap.BUTT
            paint.strokeWidth = width
            paint.color = color
            canvas.drawArc(145f - radius, 145f - radius, 145f + radius, 145f + radius, 180f, 180f, false, paint)
        }
        ring(135f, 1.8f, ink or 0x80000000.toInt())
        ring(84f, 1.2f, ink or 0x50000000)
        val step = 180f / BARS
        for (i in 0 until BARS) {
            val color = if (warning) LOW_RED else Theme3D.mix(cool, accent, i / (BARS - 1f))
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 22f
            paint.color = if (i < lit) color else (color and 0x00FFFFFF) or 0x55000000
            canvas.drawArc(27f, 27f, 263f, 263f, 180f + i * step + 0.6f, step - 1.2f, false, paint)
        }
        paint.color = ink or 0xC0000000.toInt()
        paint.strokeWidth = 1.8f
        for (i in 0..11) {
            canvas.save()
            canvas.rotate(180f + i * 180f / 11, 145f, 145f)
            canvas.drawLine(248f, 145f, 274f, 145f, paint)
            canvas.restore()
        }
    }

    /** Words without a face behind them need a soft shadow to stay readable on the sky. */
    private fun word(canvas: Canvas, value: String, x: Float, y: Float, size: Float, color: Int) {
        paint.style = Paint.Style.FILL
        paint.color = color
        paint.textSize = size
        paint.isFakeBoldText = true
        paint.setShadowLayer(5f, 0f, 1f, if (daylight) 0xC0FFFFFF.toInt() else 0xC0000000.toInt())
        canvas.drawText(value, x, y, paint)
        paint.clearShadowLayer()
        paint.isFakeBoldText = false
    }

    private fun drawScene(canvas: Canvas) {
        val accent = Accent.color(context)
        val light = daylight
        val top = if (Units.mph(context)) 140f else 220f
        val target = ((speed ?: 0) / top).coerceIn(0f, 1f)
        filled += (target - filled) * 0.15f
        if (abs(target - filled) < 0.002f) filled = target else postInvalidateOnAnimation()
        drawArch(canvas, (filled * BARS).roundToInt())

        val text = if (warning) LOW_RED else sceneInk
        paint.textSkewX = -0.18f
        word(canvas, speed?.toString() ?: "--", 145f, 141f, 76f, text)
        paint.textSkewX = 0f
        word(canvas, if (Units.mph(context)) "mph" else "km/h", 145f, 173f, 23f, text)

        // N while standing, D while moving; outlines only.
        val moving = (speed ?: 0) > 0
        val off = if (light) 0xFF6E7585.toInt() else 0x99FFFFFF.toInt()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1.4f
        paint.color = if (light) 0x59000000 else 0x66FFFFFF
        canvas.drawRoundRect(104f, 184f, 186f, 217f, 16.5f, 16.5f, paint)
        canvas.drawCircle(if (moving) 166f else 124f, 200.5f, 13f, paint)
        word(canvas, "N", 124f, 207f, 18f, if (moving) off else accent)
        word(canvas, "D", 166f, 207f, 18f, if (moving) accent else off)
    }

    private fun drawSceneTrip(canvas: Canvas) {
        drawArch(canvas, 0)
        Tracker.rollOver(context)
        val store = Tracker.store(context)
        val km = (store.getFloat("meters", 0f) - store.getFloat("trip_from_meters", 0f)) / 1000
        val millis = store.getLong("millis", 0L) - store.getLong("trip_from_millis", 0L)
        val minutes = millis / 60_000
        val average = if (millis > 0) Units.trip(context, km * 3_600_000f / millis).roundToInt() else 0
        val locale = Locale.getDefault()
        val text = sceneInk
        val muted = sceneMuted
        word(canvas, "TRIP", 145f, 88f, 17f, muted)
        word(canvas, String.format(locale, "%.1f", Units.trip(context, km)), 145f, 131f, 46f, text)
        word(canvas, Units.distance(context), 145f, 154f, 18f, Accent.color(context))
        val pace = "$average ${if (Units.mph(context)) "mph" else "km/h"}"
        word(canvas, String.format(locale, "%d:%02d", minutes / 60, minutes % 60) + "  ·  " + pace, 145f, 182f, 18f, text)
        val odometer = Car.odometer(context)?.let { String.format(locale, "%,d", it) } ?: "--"
        word(canvas, "ODO  $odometer ${Units.care(context)}", 145f, 208f, 14f, muted)
    }

    override fun onDraw(canvas: Canvas) {
        // Drawn on a 290 x 290 grid.
        canvas.scale(width / 290f, height / 290f)
        if (Scene.on) return if (trip) drawSceneTrip(canvas) else drawScene(canvas)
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

    private companion object {
        const val BARS = 36
    }
}
