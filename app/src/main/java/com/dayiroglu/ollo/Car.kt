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

    /** Everything GPS has measured, whether or not the odometer was entered. */
    fun travelled(context: Context) = prefs(context).getLong("total_mm", 0L)

    /** Time spent moving, as long as GPS was on. */
    fun drivingMillis(context: Context) = prefs(context).getLong("total_ms", 0L)

    fun addTime(context: Context, millis: Long) {
        prefs(context).edit().putLong("total_ms", drivingMillis(context) + millis).apply()
    }

    fun addDistance(context: Context, metres: Float) {
        prefs(context).edit().putLong("total_mm", travelled(context) + (metres * 1000).toLong()).apply()
        val current = prefs(context).getLong("odometer_mm", -1L)
        if (current >= 0) {
            prefs(context).edit().putLong("odometer_mm", current + (metres * 1000 / if (Units.careMiles(context)) Units.MILE else 1f).toLong()).apply()
        }
    }
}
