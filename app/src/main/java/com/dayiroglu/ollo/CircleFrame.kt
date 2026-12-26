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
    private fun size(width: Int, height: Int) = min(height * 0.84f, width * 0.30f).toInt()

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
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            val x = when (child.tag) {
                "left" -> inset
                "right" -> width - inset - size
                else -> continue
            }
            child.layout(x, inset, x + size, inset + size)
        }
        // The middle block shrinks to the room left between the two circles.
        val room = width - 2 * (inset + size) - 8 * resources.displayMetrics.density
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child.tag != "center" || child.width == 0) continue
            val scale = min(1f, room / child.width)
            child.scaleX = scale
            child.scaleY = scale
        }
    }
}
