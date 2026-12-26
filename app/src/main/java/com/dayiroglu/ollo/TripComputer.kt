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
    private val signalLost = Runnable { gauge.speed = null }

    fun hasPermission() = Tracker.allowed(context)

    fun start() {
        show()
        Tracker.onUpdate = { update(it) }
        Tracker.start(context)
    }

    fun stop() {
        Tracker.onUpdate = null
        if (!TripService.running) Tracker.stop()
        gauge.removeCallbacks(signalLost)
        gauge.speed = null
    }

    private fun update(location: Location?) {
        gauge.removeCallbacks(signalLost)
        if (location == null) {
            gauge.speed = null
            return
        }
        onFix(location)
        val speed = if (location.hasSpeed()) location.speed else 0f
        gauge.speed = if (speed > 1.2f) (speed * 3.6f).roundToInt() else 0
        gauge.postDelayed(signalLost, 5000)
        show()
    }

    private fun show() {
        Tracker.rollOver(context)
        val store = Tracker.store(context)
        val minutes = store.getLong("millis", 0L) / 60_000
        label.text = String.format(
            Locale.getDefault(), "%.1f km · %d:%02d",
            store.getFloat("meters", 0f) / 1000, minutes / 60, minutes % 60
        )
    }
}
