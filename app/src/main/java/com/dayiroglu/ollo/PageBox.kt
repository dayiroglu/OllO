package com.dayiroglu.ollo

import android.content.Context
import android.util.AttributeSet
import android.widget.FrameLayout
import kotlin.math.min

/** Scales a cockpit page by its design size and stretches it over the whole cockpit. */
class PageBox(context: Context, attrs: AttributeSet?) : FrameLayout(context, attrs) {
    private var factor = 1f

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = MeasureSpec.getSize(heightMeasureSpec)
        val child = getChildAt(0)
        val design = child.layoutParams
        factor = minOf(1f, width.toFloat() / design.width, height.toFloat() / design.height)
        child.measure(
            MeasureSpec.makeMeasureSpec((width / factor).toInt(), MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec((height / factor).toInt(), MeasureSpec.EXACTLY)
        )
        setMeasuredDimension(width, height)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val child = getChildAt(0)
        child.layout(0, 0, child.measuredWidth, child.measuredHeight)
        child.pivotX = 0f
        child.pivotY = 0f
        child.scaleX = factor
        child.scaleY = factor
    }
}
