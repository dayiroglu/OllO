package com.dayiroglu.ollo

import android.content.Context
import android.view.View
import android.widget.FrameLayout

/** The scene screen. The half circle follows the picture: centred over the car on every screen shape. */
class SceneStage(context: Context) : FrameLayout(context) {
    var gauge: View? = null

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val wide = MeasureSpec.getSize(widthMeasureSpec)
        val high = MeasureSpec.getSize(heightMeasureSpec)
        gauge?.let {
            val scale = maxOf(wide / 2400f, high / 1080f)
            // A squarer screen enlarges the picture, but the cards stay put: the gauge stops short of them.
            val dp = resources.displayMetrics.density
            val side = minOf((477 * scale).toInt(), (238 * dp).toInt())
            val cards = (322 * dp).toInt()
            val place = it.layoutParams as LayoutParams
            place.width = side
            place.height = side
            place.leftMargin = minOf((392 * scale).toInt() - side / 2, cards - side)
            place.topMargin = ((high - 1080 * scale) * 0.6f + 292 * scale).toInt() - side / 2
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}
