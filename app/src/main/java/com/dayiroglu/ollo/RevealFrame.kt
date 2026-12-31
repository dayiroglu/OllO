package com.dayiroglu.ollo

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Path
import android.util.AttributeSet
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout

/** Holds the map and lets it come in from both sides towards the middle. */
class RevealFrame(context: Context, attrs: AttributeSet?) : FrameLayout(context, attrs) {
    private var share = 1f
    private var opening: ValueAnimator? = null
    private val path = Path()

    /** Hides what is inside until [reveal]. */
    fun cover() {
        opening?.cancel()
        set(0f)
    }

    fun reveal(delay: Long) {
        cover()
        opening = ValueAnimator.ofFloat(0f, 1f).apply {
            startDelay = delay
            duration = 650
            interpolator = DecelerateInterpolator(1.5f)
            addUpdateListener { set(it.animatedValue as Float) }
            start()
        }
    }

    private fun set(value: Float) {
        share = value
        invalidate()
    }

    override fun dispatchDraw(canvas: Canvas) {
        if (share >= 1f) return super.dispatchDraw(canvas)
        val half = width / 2f * share
        path.reset()
        path.addRect(0f, 0f, half, height.toFloat(), Path.Direction.CW)
        path.addRect(width - half, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW)
        val saved = canvas.save()
        canvas.clipPath(path)
        super.dispatchDraw(canvas)
        canvas.restoreToCount(saved)
    }
}
