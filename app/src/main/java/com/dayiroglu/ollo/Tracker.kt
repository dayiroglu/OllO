package com.dayiroglu.ollo

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The one GPS listener: adds up distance and time, whether or not the home screen is showing. */
object Tracker : LocationListener {
    /** Called with every fix, and with null when the signal is switched off. */
    var onUpdate: ((Location?) -> Unit)? = null
    private var context: Context? = null
    private var previous: Location? = null
    private var running = false

    fun allowed(context: Context) =
        context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun store(context: Context) = context.getSharedPreferences("trip", Context.MODE_PRIVATE)

    @SuppressLint("MissingPermission")
    fun start(from: Context) {
        if (running || !allowed(from)) return
        val manager = from.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        if (LocationManager.GPS_PROVIDER !in manager.allProviders) return
        context = from.applicationContext
        manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, this, Looper.getMainLooper())
        running = true
    }

    fun stop() {
        val from = context ?: return
        (from.getSystemService(Context.LOCATION_SERVICE) as LocationManager).removeUpdates(this)
        running = false
        previous = null
    }

    /** Starts today's figures from zero on a new day. */
    fun rollOver(context: Context) {
        val today = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        if (store(context).getString("day", null) != today) {
            store(context).edit().clear().putString("day", today).apply()
        }
    }

    override fun onLocationChanged(location: Location) {
        val from = context ?: return
        // Below about 4 km/h GPS noise looks like movement.
        val moving = location.hasSpeed() && location.speed > 1.2f
        val last = previous
        previous = location
        if (last != null && moving && location.accuracy <= 25f) {
            val elapsed = location.time - last.time
            if (elapsed in 1..10_000) {
                rollOver(from)
                val metres = last.distanceTo(location)
                Car.addDistance(from, metres)
                Car.addTime(from, elapsed)
                val store = store(from)
                store.edit()
                    .putFloat("meters", store.getFloat("meters", 0f) + metres)
                    .putLong("millis", store.getLong("millis", 0L) + elapsed)
                    .apply()
            }
        }
        onUpdate?.invoke(location)
    }

    // Android 6 to 10 call these, so they must exist.
    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    override fun onProviderEnabled(provider: String) = Unit
    override fun onProviderDisabled(provider: String) {
        onUpdate?.invoke(null)
    }
}
