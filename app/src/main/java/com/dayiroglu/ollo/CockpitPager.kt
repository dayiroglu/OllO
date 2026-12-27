package com.dayiroglu.ollo

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs

/** Shows one cockpit page at a time; swipe sideways to change. */
class CockpitPager(context: Context, attrs: AttributeSet?) : FrameLayout(context, attrs) {
    var page = 0
        private set
    var onPage: (Int) -> Unit = {}

    /** Pages that are turned off are skipped. */
    var enabled = BooleanArray(0)
    private var downX = 0f
    private var downY = 0f

    override fun onFinishInflate() {
        super.onFinishInflate()
        for (i in 1 until childCount) getChildAt(i).visibility = View.INVISIBLE
    }

    private fun isOn(index: Int) = enabled.getOrElse(index) { true }

    fun first() = (0 until childCount).firstOrNull { isOn(it) } ?: 0

    /** The nearest page that is on, to the left or the right. */
    private fun step(direction: Int) {
        var next = page + direction
        while (next in 0 until childCount && !isOn(next)) next += direction
        if (next in 0 until childCount) show(next)
    }

    fun show(target: Int, animate: Boolean = true) {
        val next = target.coerceIn(0, childCount - 1)
        if (next == page || !isOn(next)) return
        val direction = if (next > page) 1 else -1
        getChildAt(page).visibility = View.INVISIBLE
        getChildAt(next).apply {
            visibility = View.VISIBLE
            animate().cancel()
            translationX = if (animate) direction * this@CockpitPager.width / 3f else 0f
            alpha = if (animate) 0f else 1f
            animate().translationX(0f).alpha(1f).setDuration(220).start()
        }
        page = next
        onPage(next)
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
            }
            MotionEvent.ACTION_MOVE -> {
                // The map and the browser keep their gestures; only their rounded ends change page.
                if (getChildAt(page).tag == "content" && downX > width * 0.09f && downX < width * 0.91f) return false
                val dx = abs(event.x - downX)
                if (dx > ViewConfiguration.get(context).scaledTouchSlop * 2 && dx > abs(event.y - downY)) return true
            }
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
            }
            MotionEvent.ACTION_UP -> {
                val dx = event.x - downX
                if (abs(dx) > 50 * resources.displayMetrics.density) step(if (dx < 0) 1 else -1)
            }
        }
        return true
    }
}
