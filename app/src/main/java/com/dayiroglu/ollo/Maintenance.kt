package com.dayiroglu.ollo

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import kotlin.math.roundToInt

/** One reminder. [type] indexes R.array.maintenance_types, so the list order must not change. */
data class Maintenance(
    val type: Int,
    val name: String,
    val due: Long,
    val period: Int,
    /** Odometer reading at which it is due, or 0 when only the date counts. */
    val dueKm: Int = 0,
    val periodKm: Int = 0
) {
    fun kmLeft(context: Context): Int? = Car.odometer(context)?.takeIf { dueKm > 0 }?.let { dueKm - it }

    /** Share of the interval still ahead, by date or distance, whichever is closer. */
    fun remaining(context: Context): Float {
        val time = daysLeft.toFloat() / period
        val km = kmLeft(context)
        val distance = if (km != null && periodKm > 0) km.toFloat() / periodKm else time
        return minOf(time, distance).coerceIn(0f, 1f)
    }

    private fun kmFirst(context: Context): Boolean {
        val km = kmLeft(context) ?: return false
        return periodKm > 0 && km.toFloat() / periodKm < daysLeft.toFloat() / period
    }

    val months: Int get() = (period * 12 / 365.0).roundToInt()

    val daysLeft: Int
        get() {
            val today = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 12)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            return ((due - today.timeInMillis) / 86_400_000.0).roundToInt()
        }

    fun title(context: Context): String =
        name.ifEmpty { context.resources.getStringArray(R.array.maintenance_types)[type] }

    fun left(context: Context): String {
        val days = daysLeft
        val km = kmLeft(context)
        if (km != null && km < 0) return context.getString(R.string.overdue)
        if (kmFirst(context)) return "$km ${Units.care(context)}"
        return when {
            days < 0 -> context.getString(R.string.overdue)
            days < 45 -> context.getString(R.string.days, days)
            else -> context.getString(R.string.months, (days / 30.44).roundToInt())
        }
    }

    fun color(context: Context): Int {
        val km = kmLeft(context)
        return Color.parseColor(
            when {
                daysLeft <= 30 || (km != null && km <= 500) -> "#FF453A"
                type == INSURANCE -> "#0A84FF"
                type == INSPECTION -> "#30D158"
                else -> "#FF7A1A"
            }
        )
    }

    val icon: Int
        get() = when (type) {
            INSURANCE -> R.drawable.ic_shield
            INSPECTION -> R.drawable.ic_check
            else -> R.drawable.ic_wrench
        }

    companion object {
        const val OIL = 0
        const val INSURANCE = 15
        const val INSPECTION = 16
        const val OTHER = 18

        /** Sorted by due date, nearest first. */
        fun load(context: Context): List<Maintenance> {
            val text = context.getSharedPreferences("maintenance", Context.MODE_PRIVATE)
                .getString("items", "[]")
            val array = JSONArray(text)
            return (0 until array.length()).map {
                val item = array.getJSONObject(it)
                Maintenance(item.getInt("type"), item.getString("name"), item.getLong("due"), item.getInt("period"),
                    item.optInt("dueKm"), item.optInt("periodKm"))
            }.sortedBy { it.due }
        }

        fun save(context: Context, items: List<Maintenance>) {
            val array = JSONArray()
            items.forEach {
                array.put(
                    JSONObject().put("type", it.type).put("name", it.name).put("due", it.due).put("period", it.period)
                        .put("dueKm", it.dueKm).put("periodKm", it.periodKm)
                )
            }
            context.getSharedPreferences("maintenance", Context.MODE_PRIVATE)
                .edit().putString("items", array.toString()).apply()
        }

        /** Fills [parent] with rows; [detailed] adds the remaining-time bar. */
        fun show(parent: LinearLayout, items: List<Maintenance>, detailed: Boolean, onClick: ((Maintenance) -> Unit)? = null) {
            val context = parent.context
            parent.removeAllViews()
            if (items.isEmpty()) {
                parent.addView(TextView(context).apply {
                    setText(R.string.empty)
                    setTextColor(context.getColor(R.color.muted))
                    textSize = 13f
                    gravity = Gravity.CENTER_VERTICAL
                    minHeight = (36 * resources.displayMetrics.density).toInt()
                })
            }
            for (item in items) {
                val row = LayoutInflater.from(context).inflate(R.layout.row_maintenance, parent, false)
                row.findViewById<ImageView>(R.id.icon).setImageResource(item.icon)
                row.findViewById<TextView>(R.id.title).text = item.title(context)
                row.findViewById<TextView>(R.id.left).text = item.left(context)
                val bar = row.findViewById<ProgressBar>(R.id.bar)
                val stripe = row.findViewById<View>(R.id.stripe)
                if (detailed) {
                    stripe.visibility = View.GONE
                    bar.progress = (100 * item.remaining(context)).toInt()
                    bar.progressTintList = ColorStateList.valueOf(item.color(context))
                } else {
                    bar.visibility = View.GONE
                    stripe.setBackgroundColor(item.color(context))
                }
                if (onClick != null) row.setOnClickListener { onClick(item) }
                parent.addView(row)
            }
        }
    }
}
