package com.dayiroglu.ollo

import android.view.View
import android.view.ViewGroup
import android.view.ViewParent
import android.view.ViewTreeObserver
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Pushes the rows of a list right so they stay inside the cockpit's rounded end. */
object Curve {
    fun follow(list: ViewGroup) {
        val listener = ViewTreeObserver.OnPreDrawListener {
            if (list.isShown) place(list)
            true
        }
        list.viewTreeObserver.addOnPreDrawListener(listener)
    }

    private fun pager(view: View): View? {
        var parent: ViewParent? = view.parent
        while (parent != null && parent !is CockpitPager) parent = parent.parent
        return parent as? View
    }

    private fun place(list: ViewGroup) {
        val pager = pager(list) ?: return
        if (pager.height == 0) return
        val top = IntArray(2).also { pager.getLocationInWindow(it) }
        // Window pixels per cockpit pixel.
        var scale = 1f
        var view: View? = pager
        while (view != null) {
            scale *= view.scaleX
            view = view.parent as? View
        }
        val height = pager.height * scale
        val width = pager.width * scale
        val dp = list.resources.displayMetrics.density * scale
        val radius = if (height > width) min(180 * dp, width / 2) else height / 2
        val inner = radius - 24 * dp
        for (i in 0 until list.childCount) {
            val row = list.getChildAt(i)
            val at = IntArray(2).also { row.getLocationInWindow(it) }
            var own = row.scaleX
            var parent = row.parent as? View
            while (parent != null) {
                own *= parent.scaleX
                parent = parent.parent as? View
            }
            val middle = at[1] - top[1] + row.height * own / 2
            val dy = min(abs(middle - middle.coerceIn(radius, height - radius)), inner)
            val edge = top[0] + radius - sqrt(inner * inner - dy * dy)
            val params = row.layoutParams as ViewGroup.MarginLayoutParams
            val base = at[0] - params.marginStart * own
            val shift = max(0f, (edge - base) / own)
            // The margin keeps the right edges in line, unlike a translation.
            if (abs(shift - params.marginStart) > 1.5f) {
                params.marginStart = shift.toInt()
                row.layoutParams = params
            }
        }
    }
}
