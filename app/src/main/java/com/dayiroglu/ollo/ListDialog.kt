package com.dayiroglu.ollo

import android.app.Activity
import android.app.Dialog
import android.view.View
import android.view.Window
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.TextView

/** OllO styled list picker. */
object ListDialog {
    fun show(activity: Activity, title: Int, items: List<String>, onPick: (Int) -> Unit) {
        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.dialog_list)
        dialog.window?.setBackgroundDrawableResource(R.drawable.dialog)
        dialog.findViewById<TextView>(R.id.title).setText(title)
        val list = dialog.findViewById<ListView>(R.id.list)
        list.adapter = ArrayAdapter(activity, R.layout.row_list, items)
        list.setOnItemClickListener { _, _, position, _ ->
            dialog.dismiss()
            onPick(position)
        }
        dialog.findViewById<View>(R.id.cancel).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }
}
