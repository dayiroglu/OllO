package com.dayiroglu.ollo

import android.Manifest
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

/** The OBD tab of the settings. */
class ObdSettings(private val activity: SettingsActivity, private val refresh: () -> Unit) {
    private val prefs = Look.prefs(activity)
    private var status: TextView? = null
    /** Null until they have been read. */
    private var codes: List<String>? = null

    fun start() = Obd.watch(this, activity) { status?.setText(words(it.status)) }

    fun stop() = Obd.unwatch(this)

    private fun words(status: Obd.Status) = when (status) {
        Obd.Status.OFF -> R.string.obd_off
        Obd.Status.NO_DEVICE -> R.string.obd_no_device
        Obd.Status.NO_PERMISSION -> R.string.obd_no_permission
        Obd.Status.CONNECTING -> R.string.obd_connecting
        Obd.Status.CONNECTED -> R.string.obd_connected
        Obd.Status.FAILED -> R.string.obd_failed
    }

    private fun toast(message: Int) = Toast.makeText(activity, message, Toast.LENGTH_LONG).show()

    private fun changed() {
        Obd.sync(activity)
        refresh()
    }

    private fun put(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
        changed()
    }

    private fun put(key: String, value: Int) {
        prefs.edit().putInt(key, value).apply()
        changed()
    }

    fun show(rows: SettingsRows) {
        status = null
        rows.heading(R.string.obd_experimental)
        val on = Obd.on(activity)
        rows.toggle(R.string.obd_use, R.string.obd_use_hint, on) { put(Obd.ON, it) }
        if (!on) return
        connection(rows)
        display(rows)
        faults(rows)
    }

    private fun connection(rows: SettingsRows) {
        val demo = prefs.getBoolean(Obd.DEMO, false)
        rows.toggle(R.string.obd_demo, R.string.obd_demo_hint, demo) {
            codes = null
            put(Obd.DEMO, it)
        }
        val wifi = prefs.getInt(Obd.TYPE, 0) == 1
        rows.startGroup()
        if (!demo) {
            rows.segmented(R.string.obd_type, listOf("Bluetooth", "Wi-Fi"), if (wifi) 1 else 0, R.string.obd_type_hint) {
                put(Obd.TYPE, it)
            }
            if (wifi) {
                val address = prefs.getString(Obd.HOST, Obd.DEFAULT_HOST).orEmpty()
                rows.value(R.string.obd_address, R.string.obd_address_hint, address) { askAddress(address) }
            } else {
                val name = prefs.getString(Obd.NAME, null) ?: activity.getString(R.string.not_set)
                rows.value(R.string.obd_device, R.string.obd_device_hint, name) { chooseDevice() }
            }
        }
        status = rows.value(R.string.obd_status, 0, activity.getString(words(Obd.state.status)), null)
        rows.value(R.string.obd_reconnect, R.string.obd_reconnect_hint, "") { Obd.sync(activity, again = true) }
        rows.endGroup()
    }

    private fun display(rows: SettingsRows) {
        rows.heading(R.string.obd_show)
        rows.startGroup()
        rows.segmented(R.string.obd_source, listOf("GPS", "OBD"), prefs.getInt(Obd.SPEED, 0), R.string.obd_source_hint) {
            put(Obd.SPEED, it)
        }
        rows.toggle(R.string.obd_show_rpm, 0, prefs.getBoolean(Obd.RPM, true)) { put(Obd.RPM, it) }
        rows.toggle(R.string.obd_show_temp, 0, prefs.getBoolean(Obd.TEMP, true)) { put(Obd.TEMP, it) }
        rows.toggle(R.string.obd_show_volt, 0, prefs.getBoolean(Obd.VOLT, true)) { put(Obd.VOLT, it) }
        limit(rows, R.string.obd_hot, Obd.HOT, Obd.DEFAULT_HOT, listOf(0) + (95..125 step 5)) { "$it °C" }
        limit(rows, R.string.obd_low, Obd.LOW, Obd.DEFAULT_LOW, listOf(0) + (110..125)) {
            String.format(Locale.getDefault(), "%.1f V", it / 10f)
        }
        rows.endGroup()
    }

    private fun limit(rows: SettingsRows, title: Int, key: String, default: Int, choices: List<Int>, text: (Int) -> String) {
        fun label(value: Int) = if (value == 0) activity.getString(R.string.warn_off) else text(value)
        rows.value(title, 0, label(prefs.getInt(key, default))) {
            ListDialog.show(activity, title, choices.map { label(it) }) { put(key, choices[it]) }
        }
    }

    private fun faults(rows: SettingsRows) {
        rows.heading(R.string.obd_codes)
        rows.startGroup()
        rows.value(R.string.obd_read, R.string.obd_read_hint, "") { read() }
        val found = codes
        if (found != null) {
            if (found.isEmpty()) rows.value(R.string.obd_no_codes, 0, "✓", null)
            for (code in found) rows.item(code, activity.getString(meaning(code))) { search(code) }
            if (found.isNotEmpty()) rows.value(R.string.obd_clear, R.string.obd_clear_hint, "") { confirmClear() }
        }
        rows.endGroup()
    }

    private fun read() {
        if (Obd.state.status != Obd.Status.CONNECTED) return toast(R.string.obd_not_connected)
        Obd.readCodes {
            if (activity.isDestroyed) return@readCodes
            if (it == null) toast(R.string.obd_not_connected)
            codes = it
            refresh()
        }
    }

    private fun confirmClear() {
        AlertDialog.Builder(activity)
            .setTitle(R.string.obd_clear)
            .setMessage(R.string.obd_clear_ask)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                Obd.clearCodes { done ->
                    if (activity.isDestroyed) return@clearCodes
                    toast(if (done) R.string.obd_cleared else R.string.obd_not_connected)
                    if (done) codes = null
                    refresh()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** A few common codes by name, the rest by the part of the car they belong to. */
    private fun meaning(code: String) = when (code) {
        "P0128" -> R.string.obd_p0128
        "P0171" -> R.string.obd_p0171
        "P0172" -> R.string.obd_p0172
        "P0300" -> R.string.obd_p0300
        "P0420" -> R.string.obd_p0420
        else -> when {
            code.startsWith("C") -> R.string.obd_c
            code.startsWith("B") -> R.string.obd_b
            code.startsWith("U") -> R.string.obd_u
            code.startsWith("P01") -> R.string.obd_p01
            code.startsWith("P02") -> R.string.obd_p02
            code.startsWith("P03") -> R.string.obd_p03
            code.startsWith("P04") -> R.string.obd_p04
            code.startsWith("P05") -> R.string.obd_p05
            code.startsWith("P06") -> R.string.obd_p06
            code.startsWith("P07") || code.startsWith("P08") -> R.string.obd_p07
            else -> R.string.obd_p_other
        }
    }

    private fun search(code: String) {
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=OBD+$code")))
        } catch (e: Exception) {
            toast(R.string.not_found)
        }
    }

    private fun askAddress(current: String) {
        val input = EditText(activity).apply {
            isSingleLine = true
            setText(current)
        }
        AlertDialog.Builder(activity)
            .setTitle(R.string.obd_address)
            .setView(input)
            .setPositiveButton(R.string.save) { _, _ ->
                prefs.edit().putString(Obd.HOST, input.text.toString().trim().ifEmpty { Obd.DEFAULT_HOST }).apply()
                changed()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** The devices already paired with this unit. */
    @Suppress("DEPRECATION", "MissingPermission")
    fun chooseDevice() {
        if (!Obd.mayUseBluetooth(activity)) {
            if (Build.VERSION.SDK_INT >= 31) {
                activity.requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), PERMISSION)
            }
            return
        }
        val devices = try {
            BluetoothAdapter.getDefaultAdapter()?.bondedDevices.orEmpty().toList()
        } catch (e: SecurityException) {
            emptyList()
        }
        if (devices.isEmpty()) {
            toast(R.string.obd_none_paired)
            try {
                activity.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            } catch (e: Exception) {
                // The toast has said what to do.
            }
            return
        }
        val names = devices.map { it.name ?: it.address }
        ListDialog.show(activity, R.string.obd_device, names) {
            prefs.edit().putString(Obd.MAC, devices[it].address).putString(Obd.NAME, names[it]).apply()
            changed()
        }
    }

    companion object {
        const val PERMISSION = 40
    }
}
