package com.dayiroglu.ollo

import android.app.Activity
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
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

    private fun card(title: Int, hint: Int, end: View, click: (() -> Unit)?) {
        val card = LinearLayout(activity).apply {
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.card)
            setPadding(dp(18), dp(14), dp(18), dp(14))
            if (click != null) setOnClickListener { click() }
        }
        val words = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        words.addView(label(activity.getString(title), 16f, R.color.text, true))
        words.addView(label(activity.getString(hint), 12f, R.color.muted))
        card.addView(words, LinearLayout.LayoutParams(0, -2, 1f))
        card.addView(end, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(12) })
        page.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
    }

    fun value(title: Int, hint: Int, value: String, click: () -> Unit) =
        card(title, hint, label("$value  ›", 14f, R.color.orange), click)

    fun toggle(title: Int, hint: Int, on: Boolean, change: (Boolean) -> Unit) {
        val switch = Switch(activity).apply {
            isChecked = on
            setOnCheckedChangeListener { _, checked -> change(checked) }
        }
        card(title, hint, switch) { switch.toggle() }
    }

    /** One of a few options side by side. */
    fun choice(title: Int, hint: Int, options: List<Int>, selected: Int, pick: (Int) -> Unit) {
        val bar = LinearLayout(activity).apply {
            setBackgroundResource(R.drawable.tab_bar)
            setPadding(dp(3), dp(3), dp(3), dp(3))
        }
        options.forEachIndexed { index, option ->
            val item = label(activity.getString(option), 13f, R.color.text).apply {
                gravity = Gravity.CENTER
                setPadding(dp(14), 0, dp(14), 0)
                setBackgroundResource(R.drawable.tab)
                isSelected = index == selected
                setOnClickListener { pick(index) }
            }
            bar.addView(item, LinearLayout.LayoutParams(-2, dp(40)))
        }
        card(title, hint, bar, null)
    }
}
