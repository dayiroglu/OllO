package com.dayiroglu.ollo

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Outline
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Shows one cockpit page at a time; swipe sideways to change. */
class CockpitPager(context: Context, attrs: AttributeSet?) : FrameLayout(context, attrs) {
    var page = 0
        private set
    var onPage: (Int) -> Unit = {}

    /** Pages that are turned off are skipped. */
    var enabled = BooleanArray(0)

    /** How pages change; see [Look.MOTIONS]. Zero is the plain appearing of the classic theme. */
    var motion = 0

    /** A page is about to be seen, though it has not been chosen yet. */
    var onPeek: (Int) -> Unit = {}
    private var downX = 0f
    private var downY = 0f

    /** Two pages on the screen at once; [share] runs from 0 (only [from]) to 1 (only [to]). */
    private class Change(val from: Int, val to: Int) {
        val direction = if (to > from) 1 else -1
        var share = 0f
    }

    private var change: Change? = null
    private var settling: ValueAnimator? = null
    private var dragging = false
    private var speed: VelocityTracker? = null

    private val pill = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            // Just inside the inner ring of the cockpit.
            val edge = (19 * resources.displayMetrics.density).toInt()
            val across = view.width - 2 * edge
            val tall = view.height - 2 * edge
            val radius = if (tall > across) min(162 * resources.displayMetrics.density, across / 2f) else tall / 2f
            outline.setRoundRect(edge, edge, view.width - edge, view.height - edge, radius)
        }
    }

    override fun onFinishInflate() {
        super.onFinishInflate()
        for (i in 1 until childCount) getChildAt(i).visibility = View.INVISIBLE
    }

    private fun isOn(index: Int) = enabled.getOrElse(index) { true }

    fun first() = (0 until childCount).firstOrNull { isOn(it) } ?: 0

    /** The nearest page that is on, to the left or the right. */
    fun step(direction: Int) {
        val next = neighbour(direction)
        if (next >= 0) show(next)
    }

    private fun neighbour(direction: Int): Int {
        var next = page + direction
        while (next in 0 until childCount && !isOn(next)) next += direction
        return if (next in 0 until childCount) next else -1
    }

    fun show(target: Int, animate: Boolean = true) {
        val next = target.coerceIn(0, childCount - 1)
        finish()
        if (next == page || !isOn(next)) return
        if (motion != 0 && animate && width > 0) {
            begin(next)
            settle(true, 420L)
            return
        }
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

    private fun begin(next: Int) {
        for (i in 0 until childCount) getChildAt(i).animate().cancel()
        change = Change(page, next)
        outlineProvider = pill
        clipToOutline = true
        getChildAt(next).visibility = View.VISIBLE
        onPeek(next)
        pose()
    }

    /** Puts both pages where the change has got to. */
    private fun pose() {
        val now = change ?: return
        val t = now.share.coerceIn(0f, 1f)
        val d = now.direction
        val wide = width.toFloat()
        val old = getChildAt(now.from)
        val new = getChildAt(now.to)
        reset(old)
        reset(new)
        when (motion) {
            DEPTH -> if (d > 0) {
                // The old page sinks back and the new one comes over it.
                shrink(old, 1f - 0.22f * t)
                old.alpha = (1f - 1.5f * t).coerceAtLeast(0f)
                new.translationX = (1f - t) * wide
            } else {
                shrink(new, 0.78f + 0.22f * t)
                new.alpha = (1.5f * t - 0.5f).coerceAtLeast(0f)
                old.translationX = t * wide
            }
            DRUM -> {
                val turned = sin(t * PI / 2).toFloat()
                val left = cos(t * PI / 2).toFloat()
                old.translationX = -d * wide / 2 * turned
                old.scaleX = left
                old.scaleY = 1f - 0.08f * turned
                old.alpha = 1f - 0.6f * turned
                new.translationX = d * wide / 2 * left
                new.scaleX = turned
                new.scaleY = 1f - 0.08f * left
                new.alpha = 1f - 0.6f * left
            }
            else -> {
                old.translationX = -d * t * wide
                new.translationX = d * (1f - t) * wide
            }
        }
    }

    private fun shrink(view: View, by: Float) {
        view.scaleX = by
        view.scaleY = by
    }

    private fun reset(view: View) {
        view.translationX = 0f
        view.scaleX = 1f
        view.scaleY = 1f
        view.alpha = 1f
    }

    /** Runs the change to its end, or back to where it started. */
    private fun settle(forward: Boolean, duration: Long) {
        val now = change ?: return
        if (forward && page != now.to) {
            page = now.to
            onPage(now.to)
        }
        settling = ValueAnimator.ofFloat(now.share, if (forward) 1f else 0f).apply {
            this.duration = duration
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener {
                now.share = it.animatedValue as Float
                pose()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) = finish()
            })
            start()
        }
    }

    /** Leaves only the chosen page on the screen. */
    private fun finish() {
        if (change == null) return
        change = null
        settling?.let {
            settling = null
            it.removeAllListeners()
            it.cancel()
        }
        for (i in 0 until childCount) getChildAt(i).apply {
            reset(this)
            visibility = if (i == page) View.VISIBLE else View.INVISIBLE
        }
        clipToOutline = false
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                finish()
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
                finish()
                downX = event.x
                downY = event.y
            }
            MotionEvent.ACTION_MOVE -> if (motion != 0) drag(event)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val up = event.actionMasked == MotionEvent.ACTION_UP
                val dx = event.x - downX
                if (dragging) release(event, up)
                else if (up && abs(dx) > 50 * resources.displayMetrics.density) step(if (dx < 0) 1 else -1)
                dragging = false
                speed?.recycle()
                speed = null
            }
        }
        return true
    }

    /** The pages follow the finger. */
    private fun drag(event: MotionEvent) {
        val dx = event.x - downX
        if (!dragging) {
            if (abs(dx) <= ViewConfiguration.get(context).scaledTouchSlop) return
            dragging = true
            speed = VelocityTracker.obtain()
        }
        speed?.addMovement(event)
        val next = neighbour(if (dx < 0) 1 else -1)
        if (change?.to != next) finish()
        if (next < 0) {
            // No page that way: it gives a little and comes back.
            getChildAt(page).translationX = dx * 0.15f
            return
        }
        if (change == null) begin(next)
        change?.share = (abs(dx) / (width * 0.7f)).coerceIn(0f, 1f)
        pose()
    }

    private fun release(event: MotionEvent, up: Boolean) {
        speed?.addMovement(event)
        speed?.computeCurrentVelocity(1000)
        val flick = speed?.xVelocity ?: 0f
        val now = change
        if (now == null) {
            getChildAt(page).animate().translationX(0f).setDuration(180).start()
            return
        }
        val quick = 500 * resources.displayMetrics.density
        val onward = -now.direction * flick
        val forward = up && (onward > quick || now.share > 0.35f && onward > -quick)
        val left = if (forward) 1f - now.share else now.share
        settle(forward, (120 + 260 * left).toLong())
    }

    companion object {
        const val SLIDE = 1
        const val DEPTH = 2
        const val DRUM = 3
    }
}
