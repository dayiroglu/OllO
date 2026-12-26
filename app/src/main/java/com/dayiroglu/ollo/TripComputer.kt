package com.dayiroglu.ollo

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Shows GPS speed and keeps today's distance and driving time while the home screen is visible. */
class TripComputer(
    private val context: Context,
    private val gauge: SpeedGaugeView,
    private val label: TextView
) : LocationListener {
    private val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private val store = context.getSharedPreferences("trip", Context.MODE_PRIVATE)
    private var previous: Location? = null
    var onFix: (Location) -> Unit = {}
    private val signalLost = Runnable { gauge.speed = null }

    fun hasPermission() =
        context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun start() {
        show()
        if (!hasPermission() || LocationManager.GPS_PROVIDER !in manager.allProviders) return
        manager.removeUpdates(this)
        manager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, this)
    }

    fun stop() {
        manager.removeUpdates(this)
        gauge.removeCallbacks(signalLost)
        gauge.speed = null
        previous = null
    }

    override fun onLocationChanged(location: Location) {
        onFix(location)
        val speed = if (location.hasSpeed()) location.speed else 0f
        // Below about 4 km/h GPS noise looks like movement.
        val moving = speed > 1.2f
        gauge.speed = if (moving) (speed * 3.6f).roundToInt() else 0
        gauge.removeCallbacks(signalLost)
        gauge.postDelayed(signalLost, 5000)

        val last = previous
        previous = location
        if (last == null || !moving || location.accuracy > 25f) return
        val elapsed = location.time - last.time
        if (elapsed <= 0 || elapsed > 10_000) return
        rollOver()
        Car.addDistance(context, last.distanceTo(location))
        store.edit()
            .putFloat("meters", store.getFloat("meters", 0f) + last.distanceTo(location))
            .putLong("millis", store.getLong("millis", 0L) + elapsed)
            .apply()
        show()
    }

    /** Starts from zero on a new day. */
    private fun rollOver() {
        val today = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
        if (store.getString("day", null) != today) {
            store.edit().clear().putString("day", today).apply()
        }
    }

    private fun show() {
        rollOver()
        val minutes = store.getLong("millis", 0L) / 60_000
        label.text = String.format(
            Locale.getDefault(), "%.1f km · %d:%02d",
            store.getFloat("meters", 0f) / 1000, minutes / 60, minutes % 60
        )
    }

    // Android 6 to 10 call these, so they must exist.
    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    override fun onProviderEnabled(provider: String) = Unit
    override fun onProviderDisabled(provider: String) {
        gauge.speed = null
    }
}
