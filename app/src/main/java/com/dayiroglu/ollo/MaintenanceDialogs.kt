package com.dayiroglu.ollo

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.Dialog
import android.content.Intent
import android.text.InputFilter
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.Window
import android.widget.EditText
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.DateFormat
import java.util.Calendar

object MaintenanceDialogs {
    fun details(activity: Activity, onChange: () -> Unit) {
        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.dialog_maintenance)
        dialog.window?.setBackgroundDrawableResource(R.drawable.dialog)
        val rows = dialog.findViewById<LinearLayout>(R.id.rows)
        fun refresh() {
            Maintenance.show(rows, Maintenance.load(activity), true)
            onChange()
        }
        refresh()
        dialog.findViewById<View>(R.id.add).setOnClickListener { add(activity) { refresh() } }
        dialog.findViewById<View>(R.id.settings).setOnClickListener {
            dialog.dismiss()
            activity.startActivity(
                Intent(activity, SettingsActivity::class.java).putExtra(SettingsActivity.PAGE, R.id.tab_vehicle)
                    .putExtra(SettingsActivity.UPKEEP, true)
            )
        }
        dialog.findViewById<View>(R.id.close).background = Accent.shape(activity, Accent.color(activity), 22f)
        dialog.findViewById<View>(R.id.close).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    fun add(activity: Activity, onChange: () -> Unit) {
        val types = activity.resources.getStringArray(R.array.maintenance_types).toList()
        val icons = types.indices.map { glyph(activity, Maintenance.icon(it)) }
        ListDialog.show(activity, activity.getString(R.string.add), types, icons) { type ->
            if (type == Maintenance.OTHER) askName(activity) { name ->
                pickIcon(activity) { edit(activity, type, name, null, onChange, it) }
            } else edit(activity, type, "", null, onChange)
        }
    }

    private fun glyph(activity: Activity, icon: Int) =
        activity.getDrawable(icon)!!.mutate().apply { setTint(activity.getColor(R.color.text)) }

    /** Grid of all icons for a custom reminder. */
    private fun pickIcon(activity: Activity, done: (String) -> Unit) {
        val dp = activity.resources.displayMetrics.density
        val grid = GridLayout(activity).apply { columnCount = 5 }
        val dialog = AlertDialog.Builder(activity)
            .setTitle(R.string.icon_pick)
            .setView(ScrollView(activity).apply {
                setPadding((16 * dp).toInt(), (12 * dp).toInt(), (16 * dp).toInt(), 0)
                addView(grid)
            })
            .setNegativeButton(R.string.cancel, null)
            .create()
        for ((symbol, icon) in Maintenance.SYMBOLS) {
            grid.addView(ImageView(activity).apply {
                setImageDrawable(glyph(activity, icon))
                contentDescription = symbol
                val pad = (12 * dp).toInt()
                setPadding(pad, pad, pad, pad)
                setOnClickListener {
                    dialog.dismiss()
                    done(symbol)
                }
            }, GridLayout.LayoutParams().apply {
                width = (52 * dp).toInt()
                height = (52 * dp).toInt()
            })
        }
        dialog.show()
    }

    fun edit(activity: Activity, item: Maintenance, onChange: () -> Unit) =
        edit(activity, item.type, item.name, item, onChange)

    fun edit(activity: Activity, type: Int, onChange: () -> Unit) = edit(activity, type, "", null, onChange)

    fun askOdometer(activity: Activity, onChange: () -> Unit) {
        val input = number(activity, Car.odometer(activity))
        AlertDialog.Builder(activity)
            .setTitle(R.string.odometer)
            .setView(input)
            .setPositiveButton(R.string.save) { _, _ ->
                input.text.toString().toIntOrNull()?.let {
                    Car.setOdometer(activity, it)
                    onChange()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    fun defaultMonths(type: Int) = if (type == Maintenance.INSPECTION) 24 else 12

    private fun number(activity: Activity, value: Int?) = EditText(activity).apply {
        inputType = InputType.TYPE_CLASS_NUMBER
        filters = arrayOf(InputFilter.LengthFilter(7))
        isSingleLine = true
        value?.let { setText(it.toString()) }
    }

    private fun askName(activity: Activity, done: (String) -> Unit) {
        val input = EditText(activity).apply {
            setHint(R.string.name_hint)
            isSingleLine = true
        }
        AlertDialog.Builder(activity)
            .setTitle(R.string.add)
            .setView(input)
            .setPositiveButton(R.string.ok) { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) done(name)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** One form for a new and an existing reminder. */
    private fun edit(
        activity: Activity, type: Int, name: String, old: Maintenance?, onChange: () -> Unit,
        picked: String = old?.symbol ?: ""
    ) {
        val form = LayoutInflater.from(activity).inflate(R.layout.dialog_edit, null)
        val months = form.findViewById<EditText>(R.id.months)
        var symbol = picked
        if (type == Maintenance.OTHER) {
            val row = form.findViewById<TextView>(R.id.symbol)
            row.visibility = View.VISIBLE
            fun showSymbol() {
                val side = (26 * activity.resources.displayMetrics.density).toInt()
                val drawable = glyph(activity, Maintenance.icon(type, symbol)).apply { setBounds(0, 0, side, side) }
                row.setCompoundDrawablesRelative(drawable, null, null, null)
            }
            showSymbol()
            row.setOnClickListener {
                pickIcon(activity) {
                    symbol = it
                    showSymbol()
                }
            }
        }
        val everyKm = form.findViewById<EditText>(R.id.every_km)
        val kmLeft = form.findViewById<EditText>(R.id.km_left)
        val dateButton = form.findViewById<TextView>(R.id.date)
        form.findViewById<TextView>(R.id.every_km_label).text = activity.getString(R.string.every_km, Units.care(activity))
        form.findViewById<TextView>(R.id.km_left_label).text = activity.getString(R.string.km_left, Units.care(activity))

        months.setText((old?.months ?: defaultMonths(type)).toString())
        old?.periodKm?.takeIf { it > 0 }?.let { everyKm.setText(it.toString()) }
        old?.kmLeft(activity)?.let { kmLeft.setText(it.coerceAtLeast(0).toString()) }
        // Distance reminders need an odometer reading to count from.
        val odometer = Car.odometer(activity)
        if (odometer == null) form.findViewById<View>(R.id.km_fields).visibility = View.GONE

        val date = Calendar.getInstance()
        if (old != null) date.timeInMillis = old.due else date.add(Calendar.MONTH, defaultMonths(type))
        fun showDate() {
            dateButton.text = DateFormat.getDateInstance(DateFormat.LONG).format(date.time)
        }
        showDate()
        dateButton.setOnClickListener {
            DatePickerDialog(activity, { _, year, month, day ->
                date.set(year, month, day, 12, 0, 0)
                showDate()
            }, date.get(Calendar.YEAR), date.get(Calendar.MONTH), date.get(Calendar.DAY_OF_MONTH)).show()
        }

        val title = name.ifEmpty { activity.resources.getStringArray(R.array.maintenance_types)[type] }
        val builder = AlertDialog.Builder(activity)
            .setTitle(title)
            .setView(form)
            .setPositiveButton(R.string.save) { _, _ ->
                val period = (months.text.toString().toIntOrNull() ?: defaultMonths(type)).coerceIn(1, 240)
                val interval = everyKm.text.toString().toIntOrNull() ?: 0
                val left = kmLeft.text.toString().toIntOrNull() ?: interval
                // Without an odometer the distance fields are hidden, so keep what was there.
                val dueKm = if (odometer == null) old?.dueKm ?: 0 else if (left > 0) odometer + left else 0
                val periodKm = if (odometer == null) old?.periodKm ?: 0 else maxOf(interval, left)
                val item = Maintenance(type, name, date.timeInMillis, period * 365 / 12, dueKm, periodKm, symbol)
                val items = Maintenance.load(activity)
                Maintenance.save(activity, (if (old != null) items - old else items) + item)
            }
            .setNegativeButton(R.string.cancel, null)
        if (old != null) {
            builder.setNeutralButton(R.string.delete) { _, _ ->
                Maintenance.save(activity, Maintenance.load(activity) - old)
            }
        }
        // Closing the oil form without saving must also refresh its switch.
        builder.setOnDismissListener { onChange() }.show()
    }
}
