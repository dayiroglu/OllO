package com.dayiroglu.ollo

import android.app.Activity
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

/** The thin line of engine values at the top of the home screen. */
class ObdStrip(private val activity: Activity) {
    private val view = TextView(activity)

    init {
        val dp = activity.resources.displayMetrics.density
        view.apply {
            textSize = 17f
            maxLines = 1
            includeFontPadding = false
            gravity = Gravity.CENTER
            setTextColor(activity.getColor(R.color.text))
            setPadding((12 * dp).toInt(), 0, (12 * dp).toInt(), 0)
            background = Accent.shape(activity, activity.getColor(R.color.card_fill), 16f, activity.getColor(R.color.line_card), 1f)
            visibility = View.GONE
            setOnClickListener {
                activity.startActivity(Intent(activity, SettingsActivity::class.java)
                    .putExtra(SettingsActivity.PAGE, R.id.tab_obd))
            }
        }
        val bar = activity.findViewById<View>(R.id.btn_wifi).parent as LinearLayout
        val height = (30 * dp).toInt()
        if (activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            bar.addView(view, bar.indexOfChild(activity.findViewById(R.id.btn_wifi)),
                LinearLayout.LayoutParams(-2, height).apply { marginEnd = (8 * dp).toInt() })
        } else {
            // Held upright there is no room beside the clock.
            val column = bar.parent as ViewGroup
            column.addView(view, column.indexOfChild(bar) + 1, LinearLayout.LayoutParams(-2, height).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = (4 * dp).toInt()
            })
        }
    }

    private val line = SpannableStringBuilder()

    private fun add(value: String, color: Int? = null, size: Float = 1f, bold: Boolean = false) {
        val from = line.length
        line.append(value)
        val spans = listOfNotNull(
            color?.let { ForegroundColorSpan(it) },
            if (size != 1f) RelativeSizeSpan(size) else null,
            if (bold) StyleSpan(Typeface.BOLD) else null
        )
        for (span in spans) line.setSpan(span, from, line.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    fun show(state: Obd.Reading) {
        if (state.status == Obd.Status.OFF) {
            view.visibility = View.GONE
            return
        }
        view.visibility = View.VISIBLE
        val prefs = Look.prefs(activity)
        val muted = activity.getColor(R.color.muted)
        val connected = state.status == Obd.Status.CONNECTED
        line.clear()
        add("● ", if (connected) GREEN else muted, 0.7f)
        add("OBD", muted, 0.8f, true)
        fun value(text: String?, unit: String, alarm: Boolean = false) {
            add("   ")
            add(text ?: "--", if (alarm) LOW_RED else null, 1f, true)
            add(" $unit", if (alarm) LOW_RED else muted, 0.75f)
        }
        if (connected) {
            if (prefs.getBoolean(Obd.RPM, true)) value(state.rpm?.toString(), activity.getString(R.string.obd_rpm_unit))
            if (prefs.getBoolean(Obd.TEMP, true)) {
                val hot = prefs.getInt(Obd.HOT, Obd.DEFAULT_HOT)
                value(state.temp?.let { "$it°" }, activity.getString(R.string.obd_temp_unit),
                    hot > 0 && (state.temp ?: 0) >= hot)
            }
            if (prefs.getBoolean(Obd.VOLT, true)) {
                val low = prefs.getInt(Obd.LOW, Obd.DEFAULT_LOW) / 10f
                value(state.volts?.let { String.format(Locale.getDefault(), "%.1f", it) }, "V",
                    low > 0 && state.volts != null && state.volts < low)
            }
        } else add("   --", muted)
        view.text = line
    }

    private companion object {
        const val GREEN = 0xFF30D158.toInt()
    }
}
