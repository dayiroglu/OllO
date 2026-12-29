package com.dayiroglu.ollo

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.view.Gravity
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

/** The 3D look of the home screen. It is laid over the classic layouts in code. */
object Theme3D {
    private const val KEY = "theme_3d"
    const val BLUE = 0xFF2FA8FF.toInt()

    /** Read by the drawn views; set when the home screen is built. */
    var on = false
        private set

    fun chosen(context: Context) = Look.prefs(context).getBoolean(KEY, false) && License.unlocked(context)

    fun choose(context: Context, value: Boolean) = Look.prefs(context).edit().putBoolean(KEY, value).apply()

    /** Portrait stays classic. */
    fun start(context: Context) {
        on = chosen(context) && context.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    }

    fun icon(function: String) = when (function) {
        "home" -> R.drawable.three_home
        "music" -> R.drawable.three_music
        "radio" -> R.drawable.three_radio
        "phone" -> R.drawable.three_phone
        "fuel" -> R.drawable.three_fuel
        "map" -> R.drawable.three_map
        "web" -> R.drawable.three_web
        "apps" -> R.drawable.three_apps
        else -> 0
    }

    fun weatherIcon(code: Int) = when (code) {
        0 -> R.drawable.three_w_clear
        1, 2 -> R.drawable.three_w_partly
        3 -> R.drawable.three_w_cloudy
        45, 48 -> R.drawable.three_w_fog
        in 71..77, 85, 86 -> R.drawable.three_w_snow
        in 95..99 -> R.drawable.three_w_storm
        else -> R.drawable.three_w_rain
    }

    fun mix(a: Int, b: Int, share: Float): Int {
        fun part(shift: Int) = ((a shr shift and 0xFF) * (1 - share) + (b shr shift and 0xFF) * share).toInt()
        return (0xFF shl 24) or (part(16) shl 16) or (part(8) shl 8) or part(0)
    }

    private fun dp(context: Context, value: Float) = value * context.resources.displayMetrics.density

    /** A frame without a fill, for the cards, the dock and the round buttons. */
    private fun frame(context: Context, radius: Float, from: Int, to: Int, border: Float) =
        PanelDrawable(dp(context, radius), from, to, 0, 0, dp(context, border), solid = false)

    /** A card: the same frame, filled a shade darker than the screen behind it. */
    private fun card(context: Context, from: Int, to: Int) = PanelDrawable(
        dp(context, 28f), from, to, context.getColor(R.color.three_card_top), context.getColor(R.color.three_card_bottom),
        dp(context, 1.1f), gloss = false
    )

    private fun key(context: Context, radius: Float, stroke: Int) = GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(context.getColor(R.color.three_key_top), context.getColor(R.color.three_key_bottom))
    ).apply {
        cornerRadius = dp(context, radius)
        setStroke(dp(context, 1f).toInt().coerceAtLeast(1), stroke)
    }

    fun cluster(activity: Activity, warning: Int?) {
        activity.findViewById<View>(R.id.cluster)?.background = PanelDrawable(
            dp(activity, 999f), warning ?: BLUE, warning ?: Accent.color(activity),
            activity.getColor(R.color.three_top), activity.getColor(R.color.three_bottom),
            dp(activity, 2.2f), true, dp(activity, 7f),
            dp(activity, 14f), activity.getColor(R.color.three_core_top), activity.getColor(R.color.three_core_bottom)
        )
        activity.findViewById<View>(R.id.cluster_ring)?.background = null
    }

    /** Called after the classic colours, over them. */
    fun paint(activity: Activity) {
        val accent = Accent.color(activity)
        val middle = mix(BLUE, accent, 0.5f)
        fun view(id: Int) = activity.findViewById<View>(id)
        // The classic colours put their dark well here again; it would cover the inner panel.
        view(R.id.cluster_ring)?.background = null
        activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
            ?.setBackgroundColor(activity.getColor(R.color.three_background))
        view(R.id.dock)?.background = frame(activity, 33f, BLUE, accent, 1.4f)
        for (id in intArrayOf(R.id.btn_nav, R.id.btn_theme)) view(id)?.background = frame(activity, 999f, BLUE, accent, 1.7f)
        view(R.id.card_maintenance)?.background = card(activity, BLUE, middle)
        view(R.id.card_weather)?.background = card(activity, middle, accent)
        for (id in intArrayOf(R.id.btn_wifi, R.id.btn_bluetooth, R.id.btn_voice, R.id.btn_settings)) {
            view(id)?.background = key(activity, 999f, 0x14FFFFFF)
        }
        for (id in intArrayOf(R.id.home_prev, R.id.home_next)) view(id)?.background = key(activity, 999f, 0x18FFFFFF)
        view(R.id.home_play)?.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(mix(accent, -1, 0.3f), accent, mix(accent, 0, 0.12f))
        ).apply { cornerRadius = dp(activity, 999f) }
        dock(activity)
    }

    /**
     * The date, the song and the track buttons are see-through pills of one length. The column is
     * narrow enough not to be shrunk much, and the buttons are sized to fit inside it.
     */
    fun shape(activity: Activity) {
        fun size(value: Float) = dp(activity, value).toInt()
        for ((id, width, height) in listOf(
            Triple(R.id.home_prev, 74f, 46f), Triple(R.id.home_next, 74f, 46f), Triple(R.id.home_play, 96f, 54f)
        )) {
            val button = activity.findViewById<View>(id) ?: continue
            button.layoutParams = (button.layoutParams as LinearLayout.LayoutParams).also {
                it.width = size(width)
                it.height = size(height)
                if (id == R.id.home_play) {
                    it.marginStart = size(12f)
                    it.marginEnd = size(12f)
                }
            }
        }
        val row = activity.findViewById<View>(R.id.home_play)?.parent as? LinearLayout ?: return
        val column = row.parent as? ViewGroup ?: return
        fun wide(view: View) {
            view.layoutParams = view.layoutParams.also { it.width = ViewGroup.LayoutParams.MATCH_PARENT }
        }
        column.layoutParams = column.layoutParams.also { it.width = size(304f) }
        row.gravity = Gravity.CENTER
        row.setBackgroundResource(R.drawable.song_pill)
        row.setPadding(size(12f), size(10f), size(12f), size(10f))
        wide(row)
        (column.getChildAt(0) as? TextView)?.let {
            it.maxLines = 1
            it.textSize = 20f
            it.setPadding(size(8f), size(8f), size(8f), size(8f))
            wide(it)
        }
        activity.findViewById<View>(R.id.home_song)?.let { wide(it) }

        // The same gap between the date, the sun times, the song and the buttons.
        fun gap(view: View?, value: Float) {
            view ?: return
            view.layoutParams = (view.layoutParams as LinearLayout.LayoutParams).also { it.topMargin = size(value) }
        }
        // The car's name above the date already brings some room of its own.
        gap(column.getChildAt(0), 8f)
        gap(activity.findViewById<View>(R.id.sunrise)?.parent as? View, 14f)
        gap(activity.findViewById(R.id.home_song), 14f)
        gap(row, 14f)

        // A larger sign on the play and pause button.
        activity.findViewById<View>(R.id.home_play)?.setPadding(size(12f), size(12f), size(12f), size(12f))
    }

    /** Coloured icons on raised keys; the key of the page on screen is framed. */
    private fun dock(activity: Activity) {
        val bar = activity.findViewById<ViewGroup>(R.id.dock) ?: return
        for (i in 0 until bar.childCount) {
            val button = bar.getChildAt(i) as? ImageButton ?: continue
            val function = button.tag as? Dock.Function
            button.background = Accent.selectable(
                activity, key(activity, 13f, 0x1CFFFFFF), key(activity, 13f, Accent.color(activity))
            )
            val icon = function?.let { icon(it.id) } ?: 0
            if (icon != 0) {
                button.imageTintList = null
                button.setImageResource(icon)
            }
        }
    }

    fun page(activity: Activity, page: Int) {
        val bar = activity.findViewById<ViewGroup>(R.id.dock) ?: return
        for (i in 0 until bar.childCount) {
            val button = bar.getChildAt(i)
            button.isSelected = on && (button.tag as? Dock.Function)?.page == page
        }
    }

    /** The weather card gets its own layout, with the same names for what both show. */
    fun weatherCard(activity: Activity) {
        val card = activity.findViewById<ViewGroup>(R.id.card_weather) ?: return
        card.removeAllViews()
        card.setPadding(dp(activity, 22f).toInt(), dp(activity, 10f).toInt(), dp(activity, 12f).toInt(), dp(activity, 8f).toInt())
        LayoutInflater.from(activity).inflate(R.layout.card_weather_3d, card)
    }

    fun maintenance(parent: LinearLayout, items: List<Maintenance>) {
        val context = parent.context
        parent.removeAllViews()
        for (item in items) {
            val color = item.color(context)
            val row = LayoutInflater.from(context).inflate(R.layout.row_maintenance_3d, parent, false)
            row.findViewById<ImageView>(R.id.icon).apply {
                setImageResource(item.icon)
                imageTintList = ColorStateList.valueOf(color)
            }
            row.findViewById<TextView>(R.id.title).text = item.title(context)
            row.findViewById<TextView>(R.id.left).text = item.left(context)
            row.findViewById<ProgressBar>(R.id.bar).apply {
                progress = (100 * item.remaining(context)).toInt()
                progressTintList = ColorStateList.valueOf(color)
            }
            parent.addView(row)
        }
        if (items.isEmpty()) Maintenance.show(parent, items, false)
    }
}
