package com.dayiroglu.ollo

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.Dialog
import android.content.Intent
import android.view.View
import android.view.Window
import android.widget.EditText
import android.widget.LinearLayout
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
                Intent(activity, SettingsActivity::class.java).putExtra(SettingsActivity.PAGE, R.id.menu_maintenance)
            )
        }
        dialog.findViewById<View>(R.id.close).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    fun add(activity: Activity, onChange: () -> Unit) {
        val types = activity.resources.getStringArray(R.array.maintenance_types)
        AlertDialog.Builder(activity)
            .setTitle(R.string.add)
            .setItems(types) { _, type ->
                if (type == Maintenance.OTHER) askName(activity) { pickDate(activity, type, it, null, onChange) }
                else pickDate(activity, type, "", null, onChange)
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    fun edit(activity: Activity, item: Maintenance, onChange: () -> Unit) {
        val actions = arrayOf(activity.getString(R.string.change_date), activity.getString(R.string.delete))
        AlertDialog.Builder(activity)
            .setTitle(item.title(activity))
            .setItems(actions) { _, action ->
                if (action == 0) {
                    pickDate(activity, item.type, item.name, item, onChange)
                } else {
                    Maintenance.save(activity, Maintenance.load(activity) - item)
                    onChange()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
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

    private fun pickDate(activity: Activity, type: Int, name: String, old: Maintenance?, onChange: () -> Unit) {
        // Inspections are usually valid for two years, everything else for one.
        val months = if (type == Maintenance.INSPECTION) 24 else 12
        val date = Calendar.getInstance()
        if (old != null) date.timeInMillis = old.due else date.add(Calendar.MONTH, months)
        DatePickerDialog(activity, { _, year, month, day ->
            val due = Calendar.getInstance().apply {
                clear()
                set(year, month, day, 12, 0)
            }.timeInMillis
            val items = Maintenance.load(activity)
            val others = if (old != null) items - old else items
            Maintenance.save(activity, others + Maintenance(type, name, due, months * 365 / 12))
            onChange()
        }, date.get(Calendar.YEAR), date.get(Calendar.MONTH), date.get(Calendar.DAY_OF_MONTH)).apply {
            setTitle(R.string.due_date)
        }.show()
    }
}
