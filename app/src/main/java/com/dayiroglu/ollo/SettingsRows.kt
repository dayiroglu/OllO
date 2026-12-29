package com.dayiroglu.ollo

import android.content.res.Configuration
import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView

/** The cards of a settings tab, built in code. */
class SettingsRows(private val activity: Activity, private val page: LinearLayout) {
    private fun dp(value: Int) = (value * activity.resources.displayMetrics.density).toInt()

    private fun label(text: String, size: Float, color: Int, bold: Boolean = false) = TextView(activity).apply {
        this.text = text
        textSize = size
        setTextColor(activity.getColor(color))
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private var group: LinearLayout? = null

    /** Rows added from here to [endGroup] share one card, divided by lines. */
    fun startGroup() {
        group = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.card)
        }.also { page.addView(it, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) }) }
    }

    fun endGroup() {
        group = null
    }

    fun heading(title: Int) {
        page.addView(label(activity.getString(title), 12f, R.color.muted, true),
            LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(20); marginStart = dp(6) })
    }

    private fun addRow(row: View) {
        val box = group
        if (box == null) {
            row.setBackgroundResource(R.drawable.card)
            page.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
            return
        }
        if (box.childCount > 0) {
            val line = View(activity).apply { setBackgroundColor(activity.getColor(R.color.line_card)) }
            box.addView(line, LinearLayout.LayoutParams(-1, dp(1)).apply { marginStart = dp(18); marginEnd = dp(18) })
        }
        box.addView(row, LinearLayout.LayoutParams(-1, -2))
    }

    /** Icon, name and one line about the app. */
    fun header(icon: Int, title: Int, text: Int) {
        val row = LinearLayout(activity).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
        }
        row.addView(ImageView(activity).apply { setImageResource(icon) }, LinearLayout.LayoutParams(dp(56), dp(56)))
        val words = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        words.addView(label(activity.getString(title), 18f, R.color.text, true))
        words.addView(label(activity.getString(text), 12f, R.color.muted))
        row.addView(words, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(14) })
        addRow(row)
    }

    private fun card(title: Int, hint: Int, end: View, click: (() -> Unit)?) =
        card(activity.getString(title), if (hint == 0) null else activity.getString(hint), end, click)

    /** A tappable row whose words are made at run time. */
    fun item(title: String, hint: String, click: () -> Unit) =
        card(title, hint, label("›", 18f, R.color.muted), click)

    private fun card(title: String, hint: String?, end: View, click: (() -> Unit)?) {
        val card = LinearLayout(activity).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(14))
            if (click != null) setOnClickListener { click() }
        }
        val words = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        words.addView(label(title, 16f, R.color.text, true))
        if (hint != null) words.addView(label(hint, 12f, R.color.muted))
        card.addView(words, LinearLayout.LayoutParams(0, -2, 1f))
        card.addView(end, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(12) })
        addRow(card)
    }

    /** A row that shows a value, and an arrow if it can be tapped. */
    fun value(title: Int, hint: Int, value: String, click: (() -> Unit)?): TextView {
        val end = label(if (click == null) value else "$value  ›", 14f, R.color.text)
        end.setTextColor(Accent.color(activity))
        card(title, hint, end, click)
        return end
    }

    fun toggle(title: Int, hint: Int, on: Boolean, change: (Boolean) -> Unit) {
        val switch = Switch(activity).apply {
            isChecked = on
            setOnCheckedChangeListener { _, checked -> change(checked) }
            val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
            thumbTintList = ColorStateList(states, intArrayOf(Accent.color(activity), activity.getColor(R.color.muted)))
            trackTintList = thumbTintList
        }
        card(title, hint, switch) { switch.toggle() }
    }

    /** A card with the control on its own line, for wide controls. */
    private fun tall(title: Int, hint: Int, control: View) {
        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.card)
            setPadding(dp(18), dp(14), dp(18), dp(14))
        }
        card.addView(label(activity.getString(title), 16f, R.color.text, true))
        card.addView(label(activity.getString(hint), 12f, R.color.muted))
        card.addView(control, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(10) })
        page.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
    }

    /** One of a few options side by side. */
    fun choice(title: Int, hint: Int, options: List<Int>, selected: Int, pick: (Int) -> Unit) =
        choiceOf(title, hint, options.map { activity.getString(it) }, selected, pick)

    fun choiceOf(title: Int, hint: Int, options: List<String>, selected: Int, pick: (Int) -> Unit) {
        val bar = LinearLayout(activity).apply {
            setBackgroundResource(R.drawable.tab_bar)
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        // Too many for one line: the bar gets more lines, fewer words each when held upright.
        val wide = activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val across = if (wide) 5 else 3
        var line = bar
        if (options.size > across) bar.orientation = LinearLayout.VERTICAL
        options.forEachIndexed { index, option ->
            if (options.size > across && index % across == 0) {
                line = LinearLayout(activity)
                bar.addView(line)
            }
            val item = label(option, 13f, R.color.text).apply {
                gravity = Gravity.CENTER
                setPadding(dp(14), 0, dp(14), 0)
                background = tab(activity)
                isSelected = index == selected
                setOnClickListener { pick(index) }
            }
            line.addView(item, LinearLayout.LayoutParams(-2, dp(40)))
        }
        tall(title, hint, bar)
    }

    /** A row with a small switch between a few words at its end. */
    fun segmented(title: Int, options: List<String>, selected: Int, hint: Int = 0, pick: (Int) -> Unit) {
        val bar = LinearLayout(activity).apply {
            setBackgroundResource(R.drawable.tab_bar)
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        options.forEachIndexed { index, option ->
            val item = label(option, 14f, R.color.text).apply {
                gravity = Gravity.CENTER
                minWidth = dp(48)
                setPadding(dp(10), 0, dp(10), 0)
                background = tab(activity)
                isSelected = index == selected
                setOnClickListener { pick(index) }
            }
            bar.addView(item, LinearLayout.LayoutParams(-2, dp(36)))
        }
        card(title, hint, bar, null)
    }

    /** Round colour samples; the last one stands for the album art. */
    fun colors(title: Int, hint: Int, selected: Int, pick: (Int) -> Unit) {
        val bar = LinearLayout(activity)
        for (index in 0..Accent.DYNAMIC) {
            val circle = if (index == Accent.DYNAMIC) {
                GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(
                    Accent.PRESETS[3], Accent.PRESETS[7], Accent.PRESETS[1], Accent.PRESETS[5], Accent.PRESETS[4]
                ))
            } else {
                GradientDrawable().apply { setColor(Accent.PRESETS[index]) }
            }
            circle.shape = GradientDrawable.OVAL
            if (index == selected) circle.setStroke(dp(3), activity.getColor(R.color.text))
            val sample = View(activity).apply {
                background = circle
                setOnClickListener { pick(index) }
            }
            bar.addView(sample, LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(10) })
        }
        tall(title, hint, HorizontalScrollView(activity).apply { addView(bar) })
    }

    companion object {
        fun tab(activity: Activity) = Accent.selectable(
            activity,
            Accent.shape(activity, 0, 22f),
            Accent.shape(activity, Accent.color(activity), 22f)
        )
    }
}
