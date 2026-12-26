package com.dayiroglu.ollo

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.util.Locale
import kotlin.math.roundToInt

/** Consumption from full-tank fills, and the range that follows from it. */
class FuelPage(private val activity: Activity) {
    private val store = activity.getSharedPreferences("fuel", Context.MODE_PRIVATE)

    init {
        activity.findViewById<View>(R.id.add_fill).setOnClickListener { askFill() }
    }

    fun show() {
        val litres = store.getFloat("litres", 0f)
        val consumption = store.getFloat("consumption", 0f)
        val tank = store.getFloat("tank", 0f)
        val since = if (litres == 0f) null else (Car.travelled(activity) - store.getLong("mark", 0L)) / 1_000_000f
        var level: Float? = null
        var range: Int? = null
        if (since != null && consumption > 0 && tank > 0) {
            val left = (tank - since * consumption / 100).coerceIn(0f, tank)
            level = left / tank
            range = (left * 100 / consumption).roundToInt()
        }
        text(R.id.fuel_value, (if (consumption > 0) String.format(Locale.getDefault(), "%.1f", consumption) else "—") + " L/100 km")
        text(R.id.fuel_sub, activity.getString(when {
            litres == 0f -> R.string.no_fill
            consumption == 0f -> R.string.one_more_fill
            else -> R.string.from_last_fill
        }))
        activity.findViewById<View>(R.id.fuel_hint).visibility = if (litres == 0f) View.VISIBLE else View.INVISIBLE
        text(R.id.since_value, since?.let { "${it.roundToInt()} km" } ?: "—")
        text(R.id.fuel_range, range?.let { "$it km" } ?: "--")
        activity.findViewById<FuelGaugeView>(R.id.fuel_gauge).level = level
    }

    private fun text(id: Int, value: String) {
        activity.findViewById<TextView>(id).text = value
    }

    private fun askFill() {
        val form = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (20 * resources.displayMetrics.density).toInt()
            setPadding(pad, 0, pad, 0)
        }
        fun field(hint: Int, value: String, decimal: Boolean): EditText {
            form.addView(TextView(activity).apply { setText(hint) })
            val input = EditText(activity).apply {
                inputType = InputType.TYPE_CLASS_NUMBER or if (decimal) InputType.TYPE_NUMBER_FLAG_DECIMAL else 0
                isSingleLine = true
                setText(value)
            }
            form.addView(input)
            return input
        }
        val tank = store.getFloat("tank", 0f)
        val litres = field(R.string.fill_litres, "", true)
        val odometer = field(R.string.fill_odometer, Car.odometer(activity)?.toString() ?: "", false)
        val size = field(R.string.tank_size, if (tank > 0) tank.roundToInt().toString() else "", false)
        AlertDialog.Builder(activity)
            .setTitle(R.string.fill_title)
            .setView(android.widget.ScrollView(activity).apply { addView(form) })
            .setPositiveButton(R.string.save) { _, _ ->
                val added = litres.text.toString().replace(',', '.').toFloatOrNull()
                val km = odometer.text.toString().toIntOrNull()
                if (added == null || added <= 0 || km == null) {
                    Toast.makeText(activity, R.string.fill_missing, Toast.LENGTH_SHORT).show()
                } else {
                    save(added, km, size.text.toString().toFloatOrNull() ?: 0f)
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun save(litres: Float, km: Int, tank: Float) {
        val previous = store.getInt("odometer", 0)
        val driven = km - previous
        val edit = store.edit()
        if (previous > 0 && driven > 0) edit.putFloat("consumption", litres * 100 / driven)
        edit.putFloat("litres", litres).putInt("odometer", km).putFloat("tank", tank)
            .putLong("mark", Car.travelled(activity)).apply()
        Car.setOdometer(activity, km)
        show()
    }
}
