package com.dayiroglu.ollo

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import java.util.Locale
import kotlin.math.roundToInt

/** Range and consumption over the road. A tap folds it to the left edge, where a small bar brings it back. */
object RangeCard {
    private const val HIDDEN = "range_hidden"
    private const val WIDE = 236f
    private const val LEFT = 12f
    private const val TOP = 66f

    fun install(activity: Activity, stage: FrameLayout) {
        val dp = activity.resources.displayMetrics.density
        fun px(value: Float) = (value * dp).toInt()
        val fuel = FuelPage(activity, false)
        val card = Card(activity, fuel).apply { id = R.id.range_card }
        val handle = Handle(activity)
        stage.addView(card, FrameLayout.LayoutParams(px(WIDE), px(82f), Gravity.TOP or Gravity.LEFT).apply {
            leftMargin = px(LEFT)
            topMargin = px(TOP)
        })
        // Wider than it looks, so that a finger finds it.
        stage.addView(handle, FrameLayout.LayoutParams(px(34f), px(82f), Gravity.TOP or Gravity.LEFT).apply {
            topMargin = px(TOP)
        })
        val away = -(WIDE + LEFT + 4) * dp
        fun hidden() = Look.prefs(activity).getBoolean(HIDDEN, false)
        if (hidden()) {
            card.translationX = away
            card.visibility = View.INVISIBLE
        } else handle.visibility = View.INVISIBLE

        fun fold(value: Boolean) {
            Look.prefs(activity).edit().putBoolean(HIDDEN, value).apply()
            card.animate().cancel()
            card.visibility = View.VISIBLE
            handle.visibility = if (value) View.VISIBLE else View.INVISIBLE
            card.animate().translationX(if (value) away else 0f).setDuration(280).withEndAction {
                if (value) card.visibility = View.INVISIBLE
            }.start()
        }
        card.setOnClickListener { fold(true) }
        handle.setOnClickListener { fold(false) }
    }

    @SuppressLint("ViewConstructor")
    private class Handle(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(canvas: Canvas) {
            val dp = resources.displayMetrics.density
            paint.color = 0xC410141C.toInt()
            canvas.drawRoundRect(-12 * dp, 6 * dp, 16 * dp, height - 6 * dp, 12 * dp, 12 * dp, paint)
            paint.color = Accent.color(context)
            canvas.drawRoundRect(5 * dp, 18 * dp, 10 * dp, height - 18 * dp, 3 * dp, 3 * dp, paint)
        }
    }

    @SuppressLint("ViewConstructor")
    private class Card(context: Context, private val fuel: FuelPage) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        /** The figures move as the car drives. */
        private val again = Runnable { invalidate() }

        override fun onDetachedFromWindow() {
            removeCallbacks(again)
            super.onDetachedFromWindow()
        }

        override fun onDraw(canvas: Canvas) {
            removeCallbacks(again)
            postDelayed(again, 5_000)
            // Drawn on a 236 x 82 grid.
            canvas.scale(width / WIDE, height / 82f)
            val light = Look.isLight(context)
            val ink = context.getColor(R.color.text)
            val muted = context.getColor(R.color.muted)
            val accent = Accent.color(context)
            val blue = 0xFF3BA7F5.toInt()
            val green = 0xFF2ED89A.toInt()
            val level = fuel.level()

            paint.style = Paint.Style.FILL
            paint.color = if (light) 0xD9FFFFFF.toInt() else 0xC4101828.toInt()
            canvas.drawRoundRect(1f, 1f, 235f, 81f, 40f, 40f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.4f
            paint.color = if (light) 0x26000000 else 0x50FFFFFF
            canvas.drawRoundRect(1f, 1f, 235f, 81f, 40f, 40f, paint)
            // Light along the top and the bottom edge.
            paint.strokeWidth = 2f
            paint.color = -1
            paint.shader = LinearGradient(60f, 0f, 176f, 0f, intArrayOf(0, 0xE66CC4FF.toInt(), 0), null, Shader.TileMode.CLAMP)
            canvas.drawLine(60f, 1f, 176f, 1f, paint)
            canvas.drawLine(60f, 81f, 176f, 81f, paint)
            paint.shader = null

            // The tank in five pieces around the pump, orange to yellow from the bottom.
            paint.strokeWidth = 6f
            val lit = level?.let { (it * 5).roundToInt().coerceAtLeast(1) } ?: 0
            for (i in 0 until 5) {
                val color = if (level != null && level <= 0.1f) LOW_RED else Theme3D.mix(accent, 0xFFFFD23F.toInt(), i / 4f)
                paint.color = if (i < lit) color else (color and 0x00FFFFFF) or 0x40000000
                canvas.drawArc(10f, 7f, 78f, 75f, 118f + i * 30f, 26f, false, paint)
            }
            // Consumption's green arc on the other side.
            paint.strokeWidth = 6f
            paint.color = (green and 0x00FFFFFF) or 0x40000000
            canvas.drawArc(158f, 7f, 226f, 75f, 290f, 130f, false, paint)
            paint.color = green
            canvas.drawArc(158f, 7f, 226f, 75f, 350f, 70f, false, paint)

            context.getDrawable(R.drawable.ic_fuel)!!.mutate().apply {
                setTint(accent)
                setBounds(31, 27, 55, 51)
                draw(canvas)
            }
            paint.style = Paint.Style.FILL
            paint.color = green
            canvas.drawPath(Path().apply {
                moveTo(206f, 27f)
                cubicTo(210f, 34f, 215f, 39f, 215f, 44f)
                cubicTo(215f, 50f, 211f, 53f, 206f, 53f)
                cubicTo(201f, 53f, 197f, 50f, 197f, 44f)
                cubicTo(197f, 39f, 202f, 34f, 206f, 27f)
                close()
            }, paint)

            fun word(value: String, x: Float, y: Float, size: Float, color: Int, bold: Boolean): Float {
                paint.textSize = size
                paint.color = color
                paint.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                canvas.drawText(value, x, y, paint)
                return paint.measureText(value)
            }
            word("E", 41f, 75f, 9f, ink, true)
            val locale = Locale.getDefault()
            fun title(id: Int) = context.getString(id).uppercase(locale) + ":"
            word(title(R.string.range), 66f, 34f, 9.5f, muted, false)
            val range = fuel.range()?.let { Units.trip(context, it.toFloat()).roundToInt().toString() } ?: "--"
            val after = word(range, 66f, 53f, 16f, blue, true)
            word(Units.distance(context), 69f + after, 53f, 10f, muted, false)
            paint.color = if (light) 0x26000000 else 0x50FFFFFF
            canvas.drawRect(121f, 22f, 122f, 60f, paint)
            word(title(R.string.range_card_use), 130f, 34f, 9.5f, muted, false)
            val use = fuel.consumption()?.let { String.format(locale, "%.1f", it) } ?: "--"
            val past = word(use, 130f, 53f, 16f, green, true)
            word("L/100 km", 132f + past, 53f, 9f, muted, false)
        }
    }
}
