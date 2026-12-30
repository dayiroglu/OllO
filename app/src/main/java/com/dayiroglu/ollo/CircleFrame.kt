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

    // The 3D dials of the home page are larger, mostly felt on squarer head units.
    private val dials get() = Theme3D.on && (0 until childCount).any {
        val child = getChildAt(it)
        child is SpeedGaugeView || child is AnalogClockView && child.tag == "left"
    }

    private fun size(width: Int, height: Int) =
        min(height * 0.84f, width * if (dials && Scene.on) 0.30f else if (dials) 0.33f else if (records) 0.32f else 0.30f).toInt()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val side = MeasureSpec.makeMeasureSpec(size(measuredWidth, measuredHeight), MeasureSpec.EXACTLY)
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child.tag == "left" || child.tag == "right") child.measure(side, side)
            // The middle block is measured at its full height, to know whether it has to shrink.
            if (child.tag == "center" && child.layoutParams.height == LayoutParams.WRAP_CONTENT) child.measure(
                MeasureSpec.makeMeasureSpec(child.measuredWidth, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
            )
            if (child.tag == "list") child.measure(
                MeasureSpec.makeMeasureSpec((measuredWidth * 0.335f).toInt(), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec((measuredHeight * 0.78f).toInt(), MeasureSpec.EXACTLY)
            )
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        val width = right - left
        val height = bottom - top
        val size = size(width, height)
        val inset = (height - size) / 2
        // A record smaller than the cockpit end may sit closer to the side than its centre.
        val side = if (records || dials) min(inset, (height * 0.085f).toInt()) else inset
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            val x = when (child.tag) {
                "left" -> side
                "right" -> width - side - size
                else -> continue
            }
            child.layout(x, inset, x + size, inset + size)
        }
        // A list takes the left end; the middle block moves between it and the circle.
        var listEnd = 0
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child.tag != "list" || child.visibility == GONE) continue
            val x = (width * 0.022f).toInt()
            val y = (height * 0.12f).toInt()
            child.layout(x, y, x + child.measuredWidth, y + child.measuredHeight)
            listEnd = x + child.measuredWidth
        }
        // The middle block shrinks to the room left between the two circles.
        val start = if (listEnd > 0) listEnd else side + size
        val density = resources.displayMetrics.density
        val room = width - side - size - start - 8 * density
        // Above the page dots; a low cockpit, as on a phone with the app bar below, has less.
        val tall = height - 40 * density
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child.tag != "center" || child.width == 0) continue
            val low = child.height > tall
            val scale = min(min(1f, room / child.width), if (low) tall / child.height else 1f)
            child.scaleX = scale
            child.scaleY = scale
            child.translationY = if (low) -12 * density else 0f
            child.translationX = if (listEnd > 0) (start + width - side - size) / 2f - (child.left + child.width / 2f) else 0f
        }
    }
}
