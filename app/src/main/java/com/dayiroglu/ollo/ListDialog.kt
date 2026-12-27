package com.dayiroglu.ollo

import android.app.Activity
import android.app.Dialog
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.TextView

/** OllO styled list picker. */
object ListDialog {
    fun show(activity: Activity, title: Int, items: List<String>, onPick: (Int) -> Unit) =
        show(activity, activity.getString(title), items, null, onPick)

    fun show(activity: Activity, title: String, items: List<String>, icons: List<Drawable>?, onPick: (Int) -> Unit) {
        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.dialog_list)
        dialog.window?.setBackgroundDrawableResource(R.drawable.dialog)
        dialog.findViewById<TextView>(R.id.title).text = title
        val list = dialog.findViewById<ListView>(R.id.list)
        val density = activity.resources.displayMetrics.density
        list.adapter = object : ArrayAdapter<String>(activity, R.layout.row_list, items) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val row = super.getView(position, convertView, parent) as TextView
                icons?.let {
                    val side = (30 * density).toInt()
                    it[position].setBounds(0, 0, side, side)
                    row.setCompoundDrawablesRelative(it[position], null, null, null)
                    row.compoundDrawablePadding = (16 * density).toInt()
                }
                return row
            }
        }
        list.setOnItemClickListener { _, _, position, _ ->
            dialog.dismiss()
            onPick(position)
        }
        dialog.findViewById<View>(R.id.cancel).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }
}
