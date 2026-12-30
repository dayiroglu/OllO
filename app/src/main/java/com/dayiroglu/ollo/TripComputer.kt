package com.dayiroglu.ollo

import android.content.Context
import android.location.Location
import android.widget.TextView
import java.util.Locale
import kotlin.math.roundToInt

/** Shows GPS speed and today's distance and driving time on the home screen. */
class TripComputer(
    private val context: Context,
    private val gauge: SpeedGaugeView,
    private val label: TextView
) {
    var onFix: (Location) -> Unit = {}
    /** Called with the speed while it is at or over the warning limit, else with null. */
    var onSpeeding: (Int?) -> Unit = {}
    private val signalLost = Runnable { speed(null) }
    private var gps: Int? = null
    private var car: Int? = null

    /** The car's own speed in km/h; while it is there it stands in for the GPS. */
    fun obd(kmh: Int?) {
        car = kmh?.let { Units.trip(context, it.toFloat()).roundToInt() }
        show(car ?: gps)
    }

    private fun speed(value: Int?) {
        gps = value
        show(car ?: value)
    }

    private fun show(value: Int?) {
        gauge.speed = value
        val limit = Units.limit(context)
        val over = value?.takeIf { limit > 0 && it >= limit }
        gauge.warning = over != null
        onSpeeding(over)
    }

    fun hasPermission() = Tracker.allowed(context)

    fun start() {
        show()
        Tracker.onUpdate = { update(it) }
        Tracker.start(context)
    }

    fun stop() {
        car = null
        Tracker.onUpdate = null
        if (!TripService.running) Tracker.stop()
        gauge.removeCallbacks(signalLost)
        speed(null)
    }

    private fun update(location: Location?) {
        gauge.removeCallbacks(signalLost)
        if (location == null) {
            speed(null)
            return
        }
        onFix(location)
        val raw = if (location.hasSpeed()) location.speed else 0f
        val shown = (Units.trip(context, raw * 3.6f).roundToInt() + Units.offset(context)).coerceAtLeast(0)
        speed(if (raw > 1.2f) shown else 0)
        gauge.postDelayed(signalLost, 5000)
        show()
    }

    private fun show() {
        Tracker.rollOver(context)
        val store = Tracker.store(context)
        val minutes = store.getLong("millis", 0L) / 60_000
        label.text = String.format(
            Locale.getDefault(), "%.1f %s · %d:%02d",
            Units.trip(context, store.getFloat("meters", 0f) / 1000), Units.distance(context), minutes / 60, minutes % 60
        )
    }
}
