package com.dayiroglu.ollo

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout

/** The scene screen. The lower cards begin after the car, on every screen shape. */
class SceneStage(context: Context) : FrameLayout(context) {
    var cards: View? = null

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val wide = MeasureSpec.getSize(widthMeasureSpec)
        val high = MeasureSpec.getSize(heightMeasureSpec)
        cards?.let {
            // The picture grows on squarer screens and the car with it; the cards give way.
            val scale = maxOf(wide / (2400f - Scene.SHIFT), high / 1080f)
            val dp = resources.displayMetrics.density
            val car = ((RIGHT - Scene.SHIFT) * scale).toInt()
            val column = it.parent as View
            val start = maxOf(((Scene.ROOM + 8) * dp).toInt(), car + (10 * dp).toInt() - column.paddingLeft)
            val params = it.layoutParams as ViewGroup.MarginLayoutParams
            if (params.marginStart != start || params.leftMargin != start) {
                params.marginStart = start
                // A new start margin only counts once it is turned into left and right again.
                params.resolveLayoutDirection(it.layoutDirection)
                it.forceLayout()
                column.forceLayout()
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private companion object {
        /** The right side of the car in the picture's own measure. */
        const val RIGHT = 553f
    }
}
