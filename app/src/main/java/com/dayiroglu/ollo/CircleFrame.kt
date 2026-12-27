package com.dayiroglu.ollo

import android.content.Context
import android.util.AttributeSet
import android.widget.FrameLayout
import kotlin.math.min

/**
 * A cockpit page whose children tagged "left" or "right" are circles that grow with the
 * cockpit and sit concentric with its rounded ends.
 */
class CircleFrame(context: Context, attrs: AttributeSet?) : FrameLayout(context, attrs) {
    // The records of the music page stay large on squarer screens too.
    private val records get() = (0 until childCount).any { getChildAt(it) is DiscView }

    private fun size(width: Int, height: Int) = min(height * 0.84f, width * if (records) 0.32f else 0.30f).toInt()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val side = MeasureSpec.makeMeasureSpec(size(measuredWidth, measuredHeight), MeasureSpec.EXACTLY)
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child.tag == "left" || child.tag == "right") child.measure(side, side)
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        val width = right - left
        val height = bottom - top
        val size = size(width, height)
        val inset = (height - size) / 2
        // A record smaller than the cockpit end may sit closer to the side than its centre.
        val side = if (records) min(inset, (height * 0.085f).toInt()) else inset
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            val x = when (child.tag) {
                "left" -> side
                "right" -> width - side - size
                else -> continue
            }
            child.layout(x, inset, x + size, inset + size)
        }
        // The middle block shrinks to the room left between the two circles.
        val room = width - 2 * (side + size) - 8 * resources.displayMetrics.density
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child.tag != "center" || child.width == 0) continue
            val scale = min(1f, room / child.width)
            child.scaleX = scale
            child.scaleY = scale
        }
    }
}
