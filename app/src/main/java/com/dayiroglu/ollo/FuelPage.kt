package com.dayiroglu.ollo

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.text.InputType
import android.view.View
import android.view.Window
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

/** Consumption between full fills, and the level and range that follow from it. */
class FuelPage(private val activity: Activity, buttons: Boolean = true) {
    private val store = activity.getSharedPreferences("fuel", Context.MODE_PRIVATE)

    /** True while this is the cockpit page on screen; a low tank then turns the cockpit red. */
    var active = false

    init {
        // A second reader, such as the range card, leaves the buttons to the page itself.
        if (buttons) {
            activity.findViewById<View>(R.id.add_fill).setOnClickListener { askFill() }
            activity.findViewById<View>(R.id.tank_edit).setOnClickListener { askTank() }
        }
    }

    private fun tank() = store.getFloat("tank", 0f).takeIf { it > 0 } ?: 55f

    private fun sinceKm() = (Car.travelled(activity) - store.getLong("mark", 0L)) / 1_000_000f

    /** Litres in the tank now, or null if there is no way to tell. */
    private fun left(): Float? {
        val after = store.getFloat("after", -1f)
        if (after < 0) return null
        val consumption = store.getFloat("consumption", 0f)
        val since = sinceKm()
        if (consumption <= 0) return if (since < 1) after else null
        return (after - since * consumption / 100).coerceIn(0f, tank())
    }

    /** Kilometres the fuel in the tank is good for, or null before two fills tell. */
    fun range(): Int? {
        val consumption = store.getFloat("consumption", 0f)
        val left = left() ?: return null
        return if (consumption > 0) (left * 100 / consumption).roundToInt() else null
    }

    /** Litres per 100 km between the last two full fills, or null. */
    fun consumption(): Float? = store.getFloat("consumption", 0f).takeIf { it > 0 }

    /** The share of the tank that is full, or null. */
    fun level(): Float? = left()?.let { (it / tank()).coerceIn(0f, 1f) }

    fun show() {
        activity.findViewById<View>(R.id.range_card)?.invalidate()
        val filled = store.getFloat("after", -1f) >= 0
        val consumption = store.getFloat("consumption", 0f)
        val tank = tank()
        val left = left()
        val level = left?.let { (it / tank).coerceIn(0f, 1f) }
        val low = level != null && level <= 0.1f
        val range = if (left != null && consumption > 0) (left * 100 / consumption).roundToInt() else null
        val since = if (filled) sinceKm() else null
        val millis = if (filled) Car.drivingMillis(activity) - store.getLong("mark_ms", 0L) else 0L
        val accent = Accent.color(activity)
        val text = activity.getColor(R.color.text)

        text(R.id.fuel_value, (if (consumption > 0) number(consumption) else "—") + " L/100 km")
        text(R.id.fuel_sub, activity.getString(when {
            !filled -> R.string.no_fill
            consumption == 0f -> R.string.one_more_fill
            else -> R.string.from_last_fill
        }))
        // Instant consumption needs data from the engine, which a launcher cannot read.
        text(R.id.instant_value, "-- L/100 km")
        val unit = Units.distance(activity)
        val reach = range?.let { "${Units.trip(activity, it.toFloat()).roundToInt()} $unit" }
        text(R.id.page_range, reach ?: "-- $unit")
        text(R.id.fuel_range, reach ?: "--")
        text(R.id.since_value, since?.let { "${Units.trip(activity, it).roundToInt()} $unit" } ?: "— $unit")
        val minutes = (millis / 60_000).coerceAtLeast(0)
        text(R.id.since_time, activity.getString(R.string.duration_value,
            String.format(Locale.US, "%02d:%02d", minutes / 60, minutes % 60)))
        val speed = if (since != null && millis >= 60_000) Units.trip(activity, since / (millis / 3_600_000f)).roundToInt().toString() else "--"
        text(R.id.avg_speed, Units.speed(activity, speed))
        text(R.id.fuel_percent, level?.let { "%" + (it * 100).roundToInt() } ?: "--")
        text(R.id.fuel_level_label, activity.getString(if (low) R.string.fuel_low else R.string.fuel_level))
        text(R.id.tank_value, (left?.let { "${it.roundToInt()} L" } ?: "--") + " / ${tank.roundToInt()} L")

        color(R.id.fuel_percent, if (low) LOW_RED else text)
        color(R.id.fuel_level_label, if (low) LOW_RED else activity.getColor(R.color.muted))
        color(R.id.page_range, if (low) LOW_RED else text)
        activity.findViewById<View>(R.id.fuel_warn).visibility = if (low) View.VISIBLE else View.GONE
        activity.findViewById<View>(R.id.range_warn).visibility = if (low) View.VISIBLE else View.GONE
        activity.findViewById<ImageView>(R.id.range_icon).imageTintList =
            ColorStateList.valueOf(if (low) LOW_RED else activity.getColor(R.color.muted))
        val button = activity.findViewById<TextView>(R.id.add_fill)
        button.background = if (low) {
            Accent.shape(activity, Accent.mix(activity, activity.getColor(R.color.well), 0.14f), 30f, accent, 1.5f)
        } else Accent.shape(activity, accent, 30f)
        button.setTextColor(if (low) accent else -1)
        activity.findViewById<FuelGaugeView>(R.id.fuel_gauge).level = level
        activity.findViewById<TankBarView>(R.id.tank_bar).level = level

        val alarm = active && low
        if (Accent.alarm != alarm) {
            Accent.alarm = alarm
            Accent.cluster(activity)
        }
    }

    private fun number(value: Float) = String.format(Locale.getDefault(), "%.1f", value)

    private fun text(id: Int, value: String) {
        activity.findViewById<TextView>(id).text = value
    }

    private fun color(id: Int, value: Int) = activity.findViewById<TextView>(id).setTextColor(value)

    private fun askTank() {
        val input = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            isSingleLine = true
            setText(tank().roundToInt().toString())
        }
        AlertDialog.Builder(activity)
            .setTitle(R.string.tank_size)
            .setView(input)
            .setPositiveButton(R.string.save) { _, _ ->
                input.text.toString().toFloatOrNull()?.takeIf { it > 0 }?.let {
                    store.edit().putFloat("tank", it).apply()
                    show()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun askFill() {
        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.dialog_fill)
        dialog.window?.setBackgroundDrawableResource(R.drawable.dialog)
        val accent = Accent.color(activity)
        dialog.findViewById<View>(R.id.underline).background = Accent.shape(activity, accent, 2f)
        val full = dialog.findViewById<CheckBox>(R.id.fill_full)
        full.buttonTintList = ColorStateList.valueOf(accent)
        val litres = dialog.findViewById<EditText>(R.id.fill_litres)
        val price = dialog.findViewById<EditText>(R.id.fill_price)
        val odometer = dialog.findViewById<EditText>(R.id.fill_km)
        odometer.hint = activity.getString(R.string.fill_odometer, Units.care(activity))
        Car.odometer(activity)?.let { odometer.setText(it.toString()) }
        dialog.findViewById<View>(R.id.cancel).setOnClickListener { dialog.dismiss() }
        dialog.findViewById<View>(R.id.save).apply {
            background = Accent.shape(activity, accent, 30f)
            setOnClickListener {
                val added = litres.text.toString().replace(',', '.').toFloatOrNull()
                val km = odometer.text.toString().toIntOrNull()
                if (added == null || added <= 0 || km == null) {
                    Toast.makeText(activity, R.string.fill_missing, Toast.LENGTH_SHORT).show()
                } else {
                    save(added, price.text.toString().replace(',', '.').toFloatOrNull() ?: 0f, km, full.isChecked)
                    dialog.dismiss()
                }
            }
        }
        dialog.show()
        val screen = activity.resources.displayMetrics
        dialog.window?.setLayout(min(screen.widthPixels * 0.92f, 440 * screen.density).toInt(), -2)
    }

    private fun save(litres: Float, price: Float, km: Int, full: Boolean) {
        val before = left() ?: 0f
        val tank = tank()
        val previous = store.getInt("full_km", 0)
        val pending = store.getFloat("pending", 0f) + litres
        val edit = store.edit()
        if (full) {
            // Consumption stays in litres per 100 km whatever the odometer shows.
            val driven = (km - previous) * if (Units.careMiles(activity)) Units.MILE else 1f
            if (previous > 0 && driven > 0) edit.putFloat("consumption", pending * 100 / driven)
            edit.putInt("full_km", km).putFloat("pending", 0f).putFloat("after", tank)
        } else {
            edit.putFloat("pending", pending).putFloat("after", min(tank, before + litres))
        }
        edit.putFloat("price", price)
            .putLong("mark", Car.travelled(activity))
            .putLong("mark_ms", Car.drivingMillis(activity))
            .apply()
        Car.setOdometer(activity, km)
        show()
    }
}
