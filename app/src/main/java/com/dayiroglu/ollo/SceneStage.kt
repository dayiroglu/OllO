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
            val side = (477 * scale).toInt()
            val place = it.layoutParams as LayoutParams
            place.width = side
            place.height = side
            place.leftMargin = (392 * scale).toInt() - side / 2
            place.topMargin = ((high - 1080 * scale) * 0.6f + 292 * scale).toInt() - side / 2
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }
}
