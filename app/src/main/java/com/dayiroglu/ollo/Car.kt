package com.dayiroglu.ollo

import android.content.Context

/** The odometer: the value the driver entered plus the distance measured by GPS since then. */
object Car {
    private fun prefs(context: Context) = context.getSharedPreferences("car", Context.MODE_PRIVATE)

    /** Null until the driver has entered it. */
    fun odometer(context: Context): Int? {
        val prefs = prefs(context)
        val millimetres = prefs.getLong("odometer_mm", -1L)
        return if (millimetres < 0) null else (millimetres / 1_000_000L).toInt()
    }

    fun setOdometer(context: Context, km: Int) {
        prefs(context).edit().putLong("odometer_mm", km * 1_000_000L).apply()
    }

    fun addDistance(context: Context, metres: Float) {
        val current = prefs(context).getLong("odometer_mm", -1L)
        if (current >= 0) {
            prefs(context).edit().putLong("odometer_mm", current + (metres * 1000).toLong()).apply()
        }
    }
}
