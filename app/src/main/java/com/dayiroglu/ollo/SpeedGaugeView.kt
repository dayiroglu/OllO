package com.dayiroglu.ollo

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Paint
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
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

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    /** The part of the ring that is filled; it glides towards the speed. */
    private var filled = 0f

    /** How far the greeting sweep has come, and the frame it was last drawn at. */
    private var greetingAt = 0L
    private var greetingFrame = 0L

    fun greetAgain() {
        greetingAt = 0L
        greetingFrame = 0L
        invalidate()
    }

    /**
     * Once after OllO is opened the needle runs up to the end of the dial and back.
     * Answers how far it is along the dial, or null when there is nothing to show.
     */
    private fun greeting(): Float? {
        if (greeted) return null
        // Not while driving.
        if ((speed ?: 0) > 5) {
            greeted = true
            return null
        }
        // Not behind a dialog or the opening animation of the system.
        if (!hasWindowFocus()) return 0f
        // Counted frame by frame: while a slow start holds the screen up, the sweep waits.
        val now = SystemClock.uptimeMillis()
        if (greetingFrame > 0L) greetingAt += (now - greetingFrame).coerceAtMost(50L)
        greetingFrame = now
        val at = greetingAt - GREET_WAIT
        postInvalidateOnAnimation()
        return when {
            at < 0 -> 0f
            at < GREET_UP -> ease(at / GREET_UP.toFloat())
            at < GREET_UP + GREET_HOLD -> 1f
            at < GREET_UP + GREET_HOLD + GREET_DOWN -> 1f - ease((at - GREET_UP - GREET_HOLD) / GREET_DOWN.toFloat())
            else -> {
                greeted = true
                null
            }
        }
    }

    private fun ease(t: Float) = if (t < 0.5f) 4 * t * t * t else 1 - (2 - 2 * t).let { it * it * it } / 2

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus) invalidate()
    }

    /** The 3D gauge turns into today's trip for a while when tapped. */
    private var trip = false
    private val back = Runnable { showTrip(false) }

    init {
        setOnClickListener { if (Theme3D.on) showTrip(!trip) }
        // Holding the trip page starts the trip from zero.
        // Holding the dial itself changes between the two faces.
        setOnLongClickListener {
            if (!Theme3D.on) return@setOnLongClickListener false
            if (trip) {
                resetTrip()
                showTrip(true)
            } else {
                Look.prefs(context).edit().putBoolean(NEON, !neon()).apply()
                invalidate()
            }
            true
        }
    }

    /** Only the trip is zeroed: today's figures and the odometer go on. A new day clears the marks too. */
    fun resetTrip() {
        Tracker.rollOver(context)
        val store = Tracker.store(context)
        store.edit()
            .putFloat("trip_from_meters", store.getFloat("meters", 0f))
            .putLong("trip_from_millis", store.getLong("millis", 0L))
            .apply()
    }

    private fun neon() = Look.prefs(context).getBoolean(NEON, true)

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
        val sweep = greeting()
        val target = ((speed ?: 0) / top).coerceIn(0f, 1f)
        filled += (target - filled) * 0.15f
        if (abs(target - filled) < 0.002f) filled = target else postInvalidateOnAnimation()
        if (sweep != null) filled = sweep
        val shown = if (sweep != null && sweep > 0f) (sweep * top).roundToInt().toString() else speed?.toString() ?: "--"
        drawBase(canvas, (filled * 60).roundToInt())

        paint.style = Paint.Style.FILL
        paint.isFakeBoldText = true
        paint.color = if (warning) LOW_RED else context.getColor(R.color.text)
        paint.textSize = R3 * 0.46f
        canvas.drawText(shown, 145f, 145f + R3 * 0.10f, paint)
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

    /** The second face: a neon ring numbered up to 240, a needle and the drive letters. */
    private fun drawNeon(canvas: Canvas) {
        val accent = Accent.color(context)
        val light = Look.isLight(context)
        val cool = if (light) 0xFF2F7FDB.toInt() else 0xFF56BEF5.toInt()
        val ink = context.getColor(R.color.text)
        val top = if (Units.mph(context)) 160f else 240f
        val sweep = greeting()
        val target = ((speed ?: 0) / top).coerceIn(0f, 1f)
        filled += (target - filled) * 0.15f
        if (abs(target - filled) < 0.002f) filled = target else postInvalidateOnAnimation()
        if (sweep != null) filled = sweep
        val shown = if (sweep != null && sweep > 0f) (sweep * top).roundToInt().toString() else speed?.toString() ?: "--"
        val hot = if (warning) LOW_RED else accent

        paint.style = Paint.Style.FILL
        paint.shader = null
        paint.color = if (light) 0xE6F4F6FA.toInt() else 0xE60B101C.toInt()
        canvas.drawCircle(145f, 145f, 143f, paint)

        fun ring(radius: Float, width: Float, color: Int, start: Float = 0f, sweep: Float = 360f) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = width
            paint.color = color
            canvas.drawArc(145f - radius, 145f - radius, 145f + radius, 145f + radius, start, sweep, false, paint)
        }
        paint.strokeCap = Paint.Cap.ROUND
        paint.shader = LinearGradient(0f, 145f, 290f, 145f, accent, cool, Shader.TileMode.CLAMP)
        ring(142f, 2.4f, -1)
        paint.shader = null
        ring(133f, 1f, (ink and 0x00FFFFFF) or 0x40000000)
        paint.strokeCap = Paint.Cap.BUTT
        for (i in 0..80) {
            val major = i % 10 == 0
            val angle = Math.toRadians(135.0 + i * 270.0 / 80)
            val x = cos(angle).toFloat()
            val y = sin(angle).toFloat()
            val from = if (major) 118f else 125f
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = if (major) 2.8f else 1.1f
            paint.color = if (major) ink else (ink and 0x00FFFFFF) or 0x80000000.toInt()
            canvas.drawLine(145f + x * from, 145f + y * from, 145f + x * 132f, 145f + y * 132f, paint)
        }
        paint.style = Paint.Style.FILL
        paint.color = ink
        paint.textSize = 17f
        paint.isFakeBoldText = true
        for (i in 0..8) {
            val angle = Math.toRadians(135.0 + i * 270.0 / 8)
            canvas.drawText(
                (i * top.toInt() / 8).toString(),
                145f + cos(angle).toFloat() * 100f, 151f + sin(angle).toFloat() * 100f, paint
            )
        }

        // The inner ring and the needle that starts from it.
        ring(75f, 9f, (hot and 0x00FFFFFF) or 0x38000000)
        ring(75f, 3f, hot)
        paint.strokeCap = Paint.Cap.ROUND
        val needle = Math.toRadians(135.0 + filled * 270.0)
        val x = cos(needle).toFloat()
        val y = sin(needle).toFloat()
        paint.strokeWidth = 5f
        paint.color = hot
        canvas.drawLine(145f + x * 77f, 145f + y * 77f, 145f + x * 128f, 145f + y * 128f, paint)

        paint.style = Paint.Style.FILL
        paint.color = if (warning) LOW_RED else ink
        paint.textSkewX = -0.18f
        paint.textSize = 68f
        canvas.drawText(shown, 145f, 153f, paint)
        paint.textSkewX = 0f
        paint.textSize = 20f
        canvas.drawText(if (Units.mph(context)) "mph" else "km/h", 145f, 181f, paint)

        // The tab at the foot of the dial: drive letters.
        val tab = Path().apply {
            moveTo(58f, 254f)
            cubicTo(76f, 240f, 76f, 224f, 98f, 224f)
            lineTo(192f, 224f)
            cubicTo(214f, 224f, 214f, 240f, 232f, 254f)
            cubicTo(182f, 294f, 108f, 294f, 58f, 254f)
            close()
        }
        paint.color = if (light) 0xFFE4E8F0.toInt() else 0xFF1B2233.toInt()
        canvas.drawPath(tab, paint)
        val moving = (speed ?: 0) > 0
        val letters = listOf("P", "R", "N", "D", "S")
        val chosen = if (moving) 3 else 2
        paint.textSize = 24f
        for ((i, letter) in letters.withIndex()) {
            val at = 85f + i * 30f
            if (i == chosen) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2.2f
                paint.color = accent
                canvas.drawRoundRect(at - 14f, 235f, at + 14f, 268f, 7f, 7f, paint)
                paint.style = Paint.Style.FILL
            }
            paint.color = if (i == chosen) accent else context.getColor(R.color.muted)
            canvas.drawText(letter, at, 260f, paint)
        }
        paint.isFakeBoldText = false
    }

    override fun onDraw(canvas: Canvas) {
        // Drawn on a 290 x 290 grid.
        canvas.scale(width / 290f, height / 290f)
        if (Theme3D.on) return if (trip) drawTrip(canvas) else if (neon()) drawNeon(canvas) else drawThree(canvas)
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

    companion object {
        private const val NEON = "gauge_neon"
        private const val GREET_WAIT = 2500L
        private const val GREET_UP = 1500L
        private const val GREET_HOLD = 400L
        private const val GREET_DOWN = 1400L

        /** Once for each start of the app, not each time the home screen comes back. */
        var greeted = false
    }
}
