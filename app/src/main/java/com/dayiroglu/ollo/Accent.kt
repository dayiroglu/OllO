package com.dayiroglu.ollo

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.View
import android.widget.ImageButton
import android.widget.TextView

/** The highlight colour. It is applied in code so it can also follow the album art. */
object Accent {
    const val KEY = "accent"
    private const val FROM_ART = "accent_art"

    /** Orange, red, light blue, blue, green, yellow, pink, purple, gray. */
    val PRESETS = intArrayOf(
        0xFFFF7A1A.toInt(), 0xFFE5262F.toInt(), 0xFF29B6F6.toInt(), 0xFF2F7BF5.toInt(), 0xFF2BBF6A.toInt(),
        0xFFF5B800.toInt(), 0xFFE8467C.toInt(), 0xFF8E5CF7.toInt(), 0xFF9CA3AF.toInt()
    )
    val DYNAMIC = PRESETS.size

    fun color(context: Context): Int {
        val prefs = Look.prefs(context)
        val chosen = prefs.getInt(KEY, 0)
        return if (chosen == DYNAMIC) prefs.getInt(FROM_ART, PRESETS[0]) else PRESETS[chosen.coerceIn(0, DYNAMIC - 1)]
    }

    /** Set while a warning turns the cockpit border red. */
    var alarm = false
    var speeding = false

    fun cluster(activity: Activity) {
        val portrait = activity.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT
        val stroke = if (alarm || speeding) LOW_RED else color(activity)
        if (Theme3D.on) return Theme3D.cluster(activity, if (alarm || speeding) LOW_RED else null)
        activity.findViewById<View>(R.id.cluster)?.background =
            shape(activity, activity.getColor(R.color.surface), if (portrait) 180f else 999f, stroke, 2f)
    }

    /** Takes the liveliest colour of a cover; true if the highlight changed. */
    fun fromArt(context: Context, art: Bitmap): Boolean {
        if (Look.prefs(context).getInt(KEY, 0) != DYNAMIC) return false
        val small = Bitmap.createScaledBitmap(art, 24, 24, true)
        val weight = FloatArray(12)
        val hues = FloatArray(12)
        val hsv = FloatArray(3)
        for (x in 0 until 24) for (y in 0 until 24) {
            Color.colorToHSV(small.getPixel(x, y), hsv)
            val w = hsv[1] * hsv[1] * hsv[2]
            val bucket = (hsv[0] / 30).toInt().coerceIn(0, 11)
            weight[bucket] += w
            hues[bucket] += hsv[0] * w
        }
        val best = weight.indices.maxByOrNull { weight[it] } ?: 0
        // A black and white cover gives gray.
        val found = if (weight[best] < 4f) PRESETS[8]
        else Color.HSVToColor(floatArrayOf(hues[best] / weight[best], 0.75f, 0.95f))
        if (found == color(context)) return false
        Look.prefs(context).edit().putInt(FROM_ART, found).apply()
        return true
    }

    /** The accent mixed into [base]; [share] is how much of the accent. */
    fun mix(context: Context, base: Int, share: Float): Int {
        val accent = color(context)
        fun part(a: Int, b: Int) = (a * share + b * (1 - share)).toInt()
        return Color.rgb(
            part(Color.red(accent), Color.red(base)),
            part(Color.green(accent), Color.green(base)),
            part(Color.blue(accent), Color.blue(base))
        )
    }

    fun shape(context: Context, fill: Int, radius: Float, stroke: Int = 0, width: Float = 0f): Drawable {
        val dp = context.resources.displayMetrics.density
        return GradientDrawable().apply {
            setColor(fill)
            cornerRadius = radius * dp
            if (width > 0) setStroke((width * dp).toInt().coerceAtLeast(1), stroke)
        }
    }

    /** A background that is highlighted while the view is selected. */
    fun selectable(context: Context, normal: Drawable, selected: Drawable) = StateListDrawable().apply {
        addState(intArrayOf(android.R.attr.state_selected), selected)
        addState(intArrayOf(), normal)
    }

    fun row(context: Context) = selectable(
        context,
        shape(context, context.getColor(R.color.row_fill), 17f),
        shape(context, mix(context, context.getColor(R.color.row_fill), 0.2f), 17f, color(context), 1f)
    )

    /** Colours whatever of the home screen is on the activity. */
    fun paint(activity: Activity) {
        val accent = color(activity)
        val surface = activity.getColor(R.color.surface)
        val well = activity.getColor(R.color.well)
        fun <T : View> on(id: Int, action: (T) -> Unit) {
            activity.findViewById<T>(id)?.let(action)
        }
        cluster(activity)
        // Faint, so the cockpit stays the thing that catches the eye.
        val faint = (accent and 0x00FFFFFF) or 0x33000000
        on<View>(R.id.dock) { it.background = shape(activity, surface, 33f, faint, 1.5f) }
        for (id in intArrayOf(R.id.btn_nav, R.id.btn_theme)) {
            on<View>(id) { it.background = shape(activity, surface, 999f, faint, 1.5f) }
        }
        for (id in intArrayOf(R.id.card_maintenance, R.id.card_weather)) {
            on<View>(id) { it.background = shape(activity, activity.getColor(R.color.glass), 28f, faint, 1.5f) }
        }
        on<View>(R.id.cluster_ring) { it.background = shape(activity, well, 999f, mix(activity, well, 0.3f), 1f) }
        for (id in intArrayOf(R.id.pull_browser, R.id.pull_map)) {
            on<View>(id) { it.background = shape(activity, surface, 20f, accent, 2f) }
        }
        for (id in intArrayOf(R.id.music_play, R.id.radio_play, R.id.home_play)) {
            on<View>(id) { it.background = shape(activity, accent, 999f) }
        }
        on<ImageButton>(R.id.btn_nav) { it.imageTintList = ColorStateList.valueOf(accent) }
        on<TextView>(R.id.add_radio) {
            it.background = shape(activity, mix(activity, well, 0.16f), 999f)
            it.setTextColor(accent)
        }
        if (Theme3D.on) Theme3D.paint(activity)
        redraw(activity.window.decorView)
    }

    // The drawn views read the colour while drawing.
    private fun redraw(view: View) {
        view.invalidate()
        if (view is android.view.ViewGroup) for (i in 0 until view.childCount) redraw(view.getChildAt(i))
    }
}
