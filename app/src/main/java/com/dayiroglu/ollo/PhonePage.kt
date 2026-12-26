package com.dayiroglu.ollo

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CallLog
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** Recent calls, with one tap calling back. */
class PhonePage(private val activity: Activity) {
    private class Call(val name: String, val number: String, val missed: Boolean)

    private val list = activity.findViewById<LinearLayout>(R.id.calls)
    private val avatar = activity.findViewById<TextView>(R.id.caller_letter)
    private val name = activity.findViewById<TextView>(R.id.caller_name)
    private val number = activity.findViewById<TextView>(R.id.caller_number)
    private var selected: String? = null

    init {
        Curve.follow(list)
        activity.findViewById<View>(R.id.call).setOnClickListener { call() }
        val car = activity.findViewById<View>(R.id.car_phone)
        car.setOnClickListener { Projection.open(activity, "car_phone") }
        car.setOnLongClickListener {
            Projection.choose(activity, "car_phone") { Projection.open(activity, "car_phone") }
            true
        }
        number.setOnClickListener { if (!allowed()) ask() }
    }

    private fun allowed() =
        activity.checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED

    private fun ask() = activity.requestPermissions(
        arrayOf(Manifest.permission.READ_CALL_LOG, Manifest.permission.CALL_PHONE), 2
    )

    fun load() {
        val calls = read()
        list.removeAllViews()
        if (calls.none { it.number == selected }) selected = calls.firstOrNull()?.number
        for (entry in calls) {
            val row = LayoutInflater.from(activity).inflate(R.layout.row_call, list, false)
            row.findViewById<TextView>(R.id.name).text = entry.name
            row.findViewById<View>(R.id.dot).setBackgroundResource(if (entry.missed) R.drawable.dot_red else R.drawable.dot_orange)
            row.background = Accent.row(activity)
            if (!entry.missed) row.findViewById<View>(R.id.dot).background.mutate().setTint(Accent.color(activity))
            row.isSelected = entry.number == selected
            row.setOnClickListener {
                selected = entry.number
                load()
            }
            list.addView(row)
        }
        val current = calls.firstOrNull { it.number == selected }
        avatar.text = current?.name?.take(1)?.uppercase() ?: "?"
        name.text = current?.name ?: activity.getString(R.string.no_calls)
        number.text = current?.number ?: if (allowed()) "" else activity.getString(R.string.allow_calls)
    }

    private fun read(): List<Call> {
        if (!allowed()) return emptyList()
        val calls = LinkedHashMap<String, Call>()
        try {
            val columns = arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE)
            activity.contentResolver.query(CallLog.Calls.CONTENT_URI, columns, null, null, CallLog.Calls.DATE + " DESC")
                ?.use {
                    while (calls.size < 20 && it.moveToNext()) {
                        val number = it.getString(0).orEmpty()
                        if (number.isEmpty() || number in calls) continue
                        val name = it.getString(1).orEmpty().ifEmpty { number }
                        calls[number] = Call(name, number, it.getInt(2) == CallLog.Calls.MISSED_TYPE)
                    }
                }
        } catch (e: Exception) {
            // Some head units have no call log at all.
        }
        return calls.values.toList()
    }

    private fun call() {
        val target = selected?.let { Uri.fromParts("tel", it, null) }
        val direct = activity.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        val action = if (target != null && direct) Intent.ACTION_CALL else Intent.ACTION_DIAL
        try {
            activity.startActivity(Intent(action, target))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(activity, R.string.not_found, Toast.LENGTH_SHORT).show()
        } catch (e: SecurityException) {
            Toast.makeText(activity, R.string.not_found, Toast.LENGTH_SHORT).show()
        }
    }
}
