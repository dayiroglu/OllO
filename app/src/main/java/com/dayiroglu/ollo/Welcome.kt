package com.dayiroglu.ollo

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import java.util.Calendar

/** The animated greeting shown once when OllO starts. */
object Welcome {
    const val KEY = "welcome"
    private var shown = false

    fun enabled(context: Context) = Look.prefs(context).getBoolean(KEY, true)

    /** Rotating the screen or changing the theme must not bring it back. */
    fun show(activity: Activity) {
        if (shown) return
        shown = true
        if (!enabled(activity)) return
        val view = WelcomeView(activity, greeting(activity), Units.text(activity, Units.DRIVER))
        activity.addContentView(view, ViewGroup.LayoutParams(-1, -1))
    }

    private fun greeting(context: Context) = context.getString(
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> R.string.hello_morning
            in 12..17 -> R.string.hello_day
            in 18..21 -> R.string.hello_evening
            else -> R.string.hello_night
        }
    )
}

/** The logo draws itself, then the greeting rises under it. A tap skips. */
private class WelcomeView(context: Context, private val greeting: String, private val name: String) : View(context) {
    private var start = 0L
    private var leaving = false
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()

    init {
        isClickable = true
        setOnClickListener { leave() }
    }

    private fun leave() {
        if (leaving) return
        leaving = true
        animate().alpha(0f).setDuration(350).withEndAction { (parent as? ViewGroup)?.removeView(this) }.start()
    }

    /** How far a step that begins at [from] and takes [length] ms has come. */
    private fun part(time: Long, from: Int, length: Int): Float {
        val x = ((time - from) / length.toFloat()).coerceIn(0f, 1f)
        return 1 - (1 - x) * (1 - x)
    }

    private fun stroke(color: Int, width: Float) = paint.apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = width
        strokeCap = Paint.Cap.ROUND
    }

    private fun fill(color: Int) = paint.apply {
        this.color = color
        style = Paint.Style.FILL
    }

    override fun onDraw(canvas: Canvas) {
        if (start == 0L) start = SystemClock.uptimeMillis()
        val time = SystemClock.uptimeMillis() - start
        canvas.drawColor(BACKGROUND)

        // The logo is laid out on a 320 x 120 field.
        val unit = minOf(width * 0.78f / 320, height * 0.45f / 120)
        val top = height / 2f - unit * 105
        canvas.save()
        canvas.translate(width / 2f - unit * 160, top)
        canvas.scale(unit, unit)

        val ring = 360 * part(time, 0, 900)
        for ((x, color) in listOf(60f to BLUE, 260f to ORANGE)) {
            box.set(x - 42, 18f, x + 42, 102f)
            canvas.drawArc(box, -90f, ring, false, stroke(color, 9f))
        }

        val rise = 84 * part(time, 500, 600)
        for ((x, color) in listOf(122f to BLUE, 185f to ORANGE)) {
            box.set(x, 102 - rise, x + 13, 102f)
            canvas.drawRoundRect(box, 6f, 6f, fill(color))
        }

        if (time > 900) {
            // The dashes run towards the driver for a while.
            val shift = minOf(time - 900, 1800L) * 0.04f % 20
            canvas.save()
            canvas.clipRect(150f, 22f, 170f, 100f)
            val road = stroke(WHITE, 4f).apply { strokeCap = Paint.Cap.BUTT }
            var y = 2f + shift
            while (y < 100) {
                canvas.drawLine(160f, y, 160f, y + 12, road)
                y += 20
            }
            canvas.restore()
        }

        if (time > 700) {
            // The needle swings up and settles, the clock hand goes once round.
            val needle = if (time < 1470) -130 + 240 * part(time, 700, 770) else 110 - 80 * part(time, 1470, 630)
            val clock = -300 + 360 * part(time, 700, 1400)
            hand(canvas, 60f, needle)
            hand(canvas, 260f, clock)
            canvas.drawLine(260f, 60f, 242f, 60f, stroke(WHITE, 4f))
        }
        canvas.restore()

        val base = top + unit * 120
        text(canvas, greeting, base + unit * 34, unit * 18, GRAY, part(time, 1400, 600))
        if (name.isNotEmpty()) text(canvas, name, base + unit * 66, unit * 28, WHITE, part(time, 1700, 600))

        if (time >= SHOW_MS) leave()
        if (!leaving) postInvalidateOnAnimation()
    }

    private fun hand(canvas: Canvas, x: Float, degrees: Float) {
        canvas.save()
        canvas.rotate(degrees, x, 60f)
        canvas.drawLine(x, 60f, x, 32f, stroke(WHITE, 4f))
        canvas.restore()
        canvas.drawCircle(x, 60f, 5f, fill(WHITE))
    }

    private fun text(canvas: Canvas, value: String, y: Float, size: Float, color: Int, shown: Float) {
        fill(color).apply {
            textSize = size
            textAlign = Paint.Align.CENTER
            alpha = (255 * shown).toInt()
        }
        // A long name is made smaller to stay on the screen.
        val wide = paint.measureText(value)
        if (wide > width * 0.9f) paint.textSize = size * width * 0.9f / wide
        canvas.drawText(value, width / 2f, y + size * 0.5f * (1 - shown), paint)
    }

    private companion object {
        const val SHOW_MS = 3200L
        const val BACKGROUND = 0xFF0E1117.toInt()
        const val BLUE = 0xFF469DD1.toInt()
        const val ORANGE = 0xFFE06B22.toInt()
        const val WHITE = 0xFFFFFFFF.toInt()
        const val GRAY = 0xFFAAB4C3.toInt()
    }
}
