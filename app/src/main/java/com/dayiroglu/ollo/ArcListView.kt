package com.dayiroglu.ollo

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import android.text.TextUtils
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sqrt

/**
 * A list without an end whose rows follow the round side of the cockpit.
 * The chosen row moves to the top and the first one follows the last.
 */
class ArcListView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private var items = emptyList<String>()
    private var chosen = -1
    /** Shown instead of rows while the list is empty. */
    private var note = ""
    var onPick: (Int) -> Unit = {}
    var onNote: () -> Unit = {}
    var onHold: () -> Unit = {}

    private var held = false
    private val hold = Runnable {
        held = true
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        onHold()
    }

    private var first = 0f
    private var downY = 0f
    private var lastY = 0f
    private var dragging = false
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()
    private val dp = resources.displayMetrics.density
    private val row = 40 * dp
    private val rows get() = (height / row).toInt()

    fun show(names: List<String>, selected: Int, empty: String) {
        val moved = selected != chosen || names != items
        items = names
        chosen = selected
        note = empty
        if (moved) first = selected.coerceAtLeast(0).toFloat()
        invalidate()
    }

    /** How far a row at height [y] is pushed in by the round side. */
    private fun indent(y: Float): Float {
        if (resources.configuration.orientation != android.content.res.Configuration.ORIENTATION_LANDSCAPE) return 0f
        val frame = parent as View
        val page = frame.parent as View
        val radius = page.height / 2f
        val off = (frame.top + top + y - radius).coerceIn(-radius * 0.9f, radius * 0.9f)
        return (radius - sqrt(radius * radius - off * off)) * 1.2f
    }

    override fun onDraw(canvas: Canvas) {
        text.textSize = 13 * resources.displayMetrics.scaledDensity
        if (items.isEmpty()) {
            text.color = context.getColor(R.color.muted)
            text.textAlign = Paint.Align.CENTER
            val line = TextUtils.ellipsize(note, text, width.toFloat(), TextUtils.TruncateAt.END)
            canvas.drawText(line, 0, line.length, width / 2f, row, text)
            return
        }
        val accent = Accent.color(context)
        val base = floor(first).toInt()
        val part = first - base
        val room = indent(height - row / 2).coerceAtLeast(indent(row / 2))
        val wide = width - room
        for (k in 0..rows) {
            if (k >= items.size && items.size <= rows) break
            val index = Math.floorMod(base + k, items.size)
            val top = (k - part) * row
            if (top >= height) break
            val x = indent((top + row / 2).coerceIn(row / 2, height - row / 2))
            val selected = index == chosen
            box.set(x + dp, top + 2 * dp, x + wide - dp, top + row - 3 * dp)
            paint.style = Paint.Style.FILL
            paint.color = if (selected) Accent.mix(context, context.getColor(R.color.row_fill), 0.22f)
            else context.getColor(R.color.row_fill)
            canvas.drawRoundRect(box, row, row, paint)
            if (selected) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = dp
                paint.color = accent
                canvas.drawRoundRect(box, row, row, paint)
                paint.style = Paint.Style.FILL
            }
            paint.color = if (selected) accent else context.getColor(R.color.raised)
            canvas.drawCircle(box.left + 17 * dp, box.centerY(), 11 * dp, paint)
            val middle = box.centerY() - (text.ascent() + text.descent()) / 2
            text.color = context.getColor(R.color.text)
            text.textAlign = Paint.Align.CENTER
            canvas.drawText(items[index].take(1).uppercase(), box.left + 17 * dp, middle, text)
            text.textAlign = Paint.Align.LEFT
            val line = TextUtils.ellipsize(items[index], text, box.width() - 46 * dp, TextUtils.TruncateAt.END)
            canvas.drawText(line, 0, line.length, box.left + 36 * dp, middle, text)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downY = event.y
                lastY = event.y
                dragging = false
                held = false
                postDelayed(hold, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragging && abs(event.y - downY) > ViewConfiguration.get(context).scaledTouchSlop) {
                    dragging = true
                    removeCallbacks(hold)
                    parent.requestDisallowInterceptTouchEvent(true)
                }
                if (dragging && items.size > rows) {
                    first += (lastY - event.y) / row
                    invalidate()
                }
                lastY = event.y
            }
            MotionEvent.ACTION_CANCEL -> removeCallbacks(hold)
            MotionEvent.ACTION_UP -> if (!dragging && !held) {
                removeCallbacks(hold)
                if (items.isEmpty()) onNote() else {
                    val at = floor(first + event.y / row).toInt()
                    val shown = floor(event.y / row + first - floor(first)).toInt()
                    if (items.size > rows || shown < items.size) onPick(Math.floorMod(at, items.size))
                }
                performClick()
            } else removeCallbacks(hold)
        }
        return true
    }
}
