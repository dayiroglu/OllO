package com.dayiroglu.ollo

import android.content.Context
import android.util.AttributeSet
import android.widget.FrameLayout
import kotlin.math.min

/** Lays the child out on a fixed design size and scales it, so every screen looks the same. */
class ScaleLayout(context: Context, attrs: AttributeSet?) : FrameLayout(context, attrs) {
    private var factor = 1f

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val height = MeasureSpec.getSize(heightMeasureSpec)
        val portrait = height > width
        val density = resources.displayMetrics.density
        val designWidth = (if (portrait) 540 else 1079) * density
        val designHeight = (if (portrait) 960 else 540) * density
        factor = min(width / designWidth, height / designHeight)
        getChildAt(0).measure(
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
