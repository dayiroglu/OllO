package com.dayiroglu.ollo

import android.animation.ValueAnimator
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
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * A list whose rows follow the round side of the cockpit. Unless [follow] is set it has no end:
 * the chosen row moves to the top and the first one follows the last.
 */
class ArcListView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private var items = emptyList<String>()
    private var chosen = -1
    /** Shown instead of rows while the list is empty. */
    private var note = ""
    var onPick: (Int) -> Unit = {}
    var onNote: () -> Unit = {}
    /** A long press, with the row it was on or -1. */
    var onHold: (Int) -> Unit = {}
    /** A list with a start and an end; the chosen row only moves once it has left the list. */
    var follow = false
    private var details = emptyList<String>()
    private var moving: ValueAnimator? = null

    private var held = false
    private val hold = Runnable {
        held = true
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        onHold(rowAt(downY))
    }

    private var first = 0f
    private var downY = 0f
    private var lastY = 0f
    private var dragging = false
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()
    private val dp = resources.displayMetrics.density
    private var row = 40 * dp
    /** Taller rows with larger words, for lists picked from while driving. */
    var large = false
        set(value) {
            field = value
            row = (if (value) 48 else 40) * dp
            invalidate()
        }
    private val rows get() = (height / row + 0.05f).toInt()

    private fun rowAt(y: Float): Int {
        if (items.isEmpty()) return -1
        val shown = floor(y / row + first - floor(first)).toInt()
        val at = floor(first + y / row).toInt()
        if (follow) return if (at in items.indices) at else -1
        if (items.size <= rows && shown >= items.size) return -1
        return Math.floorMod(at, items.size)
    }

    /** The furthest a list with an end can be scrolled. */
    private val end get() = (items.size - height / row).coerceAtLeast(0f)

    /** Turns the list the short way round until row [index] is at the top. */
    private fun bring(index: Int) {
        val size = items.size
        var way = Math.floorMod(index - first.roundToInt(), size)
        if (way > size / 2) way -= size
        val target = if (follow) index.toFloat().coerceAtMost(end) else first.roundToInt() + way.toFloat()
        moving?.cancel()
        moving = ValueAnimator.ofFloat(first, target).apply {
            duration = 280
            addUpdateListener {
                first = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    fun show(names: List<String>, selected: Int, empty: String, extra: List<String> = emptyList()) {
        val moved = selected != chosen || names != items
        val replaced = names != items
        items = names
        details = extra
        chosen = selected
        note = empty
        if (moved) when {
            !follow -> first = selected.coerceAtLeast(0).toFloat()
            // Wait for the size before judging what can be seen.
            height == 0 -> post { place() }
            replaced && items.size <= rows -> first = 0f
            else -> place()
        }
        invalidate()
    }

    private fun place() {
        if (items.size <= rows) first = 0f
        else {
            if (follow) first = first.coerceIn(0f, end)
            val out = if (follow) chosen < first - 0.5f || chosen > first + rows - 0.5f
            else Math.floorMod(chosen - first.roundToInt(), items.size) >= rows
            if (chosen >= 0 && out) bring(chosen)
        }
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
        text.textSize = (if (large) 16 else 13) * resources.displayMetrics.scaledDensity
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
            if (follow && base + k >= items.size) break
            if (!follow && k >= items.size && items.size <= rows) break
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
            canvas.drawCircle(box.left + 19 * dp, box.centerY(), (if (large) 14 else 11) * dp, paint)
            val middle = box.centerY() - (text.ascent() + text.descent()) / 2
            text.color = context.getColor(R.color.text)
            text.textAlign = Paint.Align.CENTER
            canvas.drawText(items[index].take(1).uppercase(), box.left + 19 * dp, middle, text)
            text.textAlign = Paint.Align.LEFT
            val room = box.width() - 48 * dp
            val line = TextUtils.ellipsize(items[index], text, room, TextUtils.TruncateAt.END)
            canvas.drawText(line, 0, line.length, box.left + 38 * dp, middle, text)
            val extra = details.getOrNull(index).orEmpty()
            val used = text.measureText(line, 0, line.length)
            if (extra.isNotEmpty() && used + text.measureText(extra) <= room) {
                text.color = context.getColor(R.color.muted)
                canvas.drawText(extra, box.left + 38 * dp + used, middle, text)
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                moving?.cancel()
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
                    if (follow) first = first.coerceIn(0f, end)
                    invalidate()
                }
                lastY = event.y
            }
            MotionEvent.ACTION_CANCEL -> removeCallbacks(hold)
            MotionEvent.ACTION_UP -> if (!dragging && !held) {
                removeCallbacks(hold)
                val at = rowAt(event.y)
                if (items.isEmpty()) onNote() else if (at >= 0) onPick(at)
                performClick()
            } else removeCallbacks(hold)
        }
        return true
    }
}
