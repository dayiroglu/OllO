package com.dayiroglu.ollo

import android.content.Context
import java.util.Locale

/** The vehicle settings: units, speedometer correction and the names shown on the home screen. */
object Units {
    const val SPEED = "speed_unit"
    const val CARE = "care_unit"
    const val OFFSET = "speed_offset"
    const val LIMIT = "speed_limit"
    const val DRIVER = "driver_name"
    const val CAR = "car_name"
    const val TAG = "car_tag"
    const val MILE = 1.609344f

    /** Speed and trip distances in miles. */
    fun mph(context: Context) = when (Look.prefs(context).getInt(SPEED, 0)) {
        1 -> false
        2 -> true
        else -> Locale.getDefault().country in setOf("US", "GB")
    }

    /** The unit of the car's own odometer, for upkeep. */
    fun careMiles(context: Context) = when (Look.prefs(context).getInt(CARE, 0)) {
        1 -> false
        2 -> true
        else -> mph(context)
    }

    fun distance(context: Context) = if (mph(context)) "mi" else "km"
    fun care(context: Context) = if (careMiles(context)) "mi" else "km"

    /** Kilometres in the unit of speed and trips. */
    fun trip(context: Context, km: Float) = if (mph(context)) km / MILE else km

    fun speed(context: Context, value: String) =
        if (mph(context)) "$value mph" else context.getString(R.string.speed_value, value)

    fun offset(context: Context) = Look.prefs(context).getInt(OFFSET, 0)

    /** In the unit on screen; 0 while the warning is off. */
    fun limit(context: Context) = Look.prefs(context).getInt(LIMIT, 0)

    fun text(context: Context, key: String) = Look.prefs(context).getString(key, "").orEmpty()

    fun signature(context: Context) = listOf(
        mph(context), careMiles(context), offset(context), limit(context),
        text(context, DRIVER), text(context, CAR), text(context, TAG)
    ).joinToString()
}
