package com.dayiroglu.ollo

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.view.Gravity
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.TextView
import org.json.JSONObject

/** OpenStreetMap drawn by assets/map.html; made when the page is first opened. */
class MapPage(private val activity: Activity) {
    private val frame = activity.findViewById<FrameLayout>(R.id.map_frame)
    private var web: WebView? = null
    private var last: Location? = null

    init {
        Web.round(frame)
    }

    private val prefs = activity.getSharedPreferences(SettingsActivity.PREFS, Activity.MODE_PRIVATE)
    private var wanted = false

    private fun live() = prefs.getInt(LIVE, 1) == 1

    private fun options() = JSONObject()
        .put("accent", String.format("#%06X", 0xFFFFFF and Accent.color(activity)))
        .put("light", Look.isLight(activity))
        .put("heading", prefs.getInt(HEADING, 1) == 1)
        .put("tilt", prefs.getInt(TILT, 1) == 1)
        .put("zoom", prefs.getInt(ZOOM, 0))
        .put("low", prefs.getInt(LOW, 0) == 1)
        .put("street", prefs.getInt(STREET, 1) == 1)

    fun open() {
        wanted = true
        if (web != null) return
        if (!live()) {
            frame.removeAllViews()
            frame.addView(TextView(activity).apply {
                setText(R.string.live_map_off)
                gravity = Gravity.CENTER
                setTextColor(activity.getColor(R.color.muted))
            })
            return
        }
        val view = Web.create(activity) ?: return
        web = view
        view.settings.userAgentString = view.settings.userAgentString + " OllO car launcher"
        view.addJavascriptInterface(Bridge(), "ollo")
        frame.removeAllViews()
        frame.addView(view)
        val words = JSONObject()
            .put("search", activity.getString(R.string.directions))
            .put("none", activity.getString(R.string.no_place))
            .put("offline", activity.getString(R.string.net_error))
            .put("go", activity.getString(R.string.start_nav))
            .put("credit", activity.getString(R.string.osm_credit))
            .put("minutes", activity.getString(R.string.minutes))
        val start = last ?: lastKnown()
        last = start
        val first = start?.let { "[${it.longitude},${it.latitude}]" } ?: "null"
        val html = activity.assets.open("map.html").bufferedReader().use { it.readText() }
            .replace("/*WORDS*/null", words.toString())
            .replace("/*START*/null", first)
            .replace("/*OPTIONS*/null", options().toString())
        view.loadDataWithBaseURL("https://ollo.invalid/", html, "text/html", "utf-8", null)
    }

    private fun lastKnown(): Location? = try {
        val manager = activity.getSystemService(Activity.LOCATION_SERVICE) as LocationManager
        manager.getProviders(true).mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.time }
    } catch (e: SecurityException) {
        null
    }

    fun move(location: Location) {
        last = location
        val bearing = if (location.hasBearing() && location.speed > 1.5f) location.bearing.toString() else "null"
        val speed = location.speed * 3.6f
        web?.evaluateJavascript("window.move&&move(${location.longitude},${location.latitude},$bearing,$speed)", null)
    }

    fun restyle() {
        web?.evaluateJavascript("window.apply&&apply(${options()})", null)
    }

    /** Picks up settings changed meanwhile. */
    fun resume() {
        if (!live() && web != null) {
            destroy()
            web = null
        }
        if (wanted && web == null) open()
        web?.onResume()
        web?.evaluateJavascript("window.apply&&apply(${options()})", null)
    }
    fun pause() = web?.onPause()
    fun destroy() {
        frame.removeAllViews()
        web?.destroy()
    }

    companion object {
        const val HEADING = "map_heading"
        const val TILT = "map_tilt"
        const val ZOOM = "map_zoom"
        const val LOW = "map_low"
        const val STREET = "map_street"
        const val LIVE = "map_live"
    }

    private inner class Bridge {
        /** Hands the destination to the navigation app of the device. */
        @JavascriptInterface
        fun navigate(latitude: Double, longitude: Double) = activity.runOnUiThread {
            try {
                val target = Uri.parse("geo:$latitude,$longitude?q=$latitude,$longitude")
                val intent = Intent(Intent.ACTION_VIEW, target)
                val chosen = prefs.getString("nav", null)
                try {
                    activity.startActivity(Intent(intent).setPackage(chosen))
                } catch (e: ActivityNotFoundException) {
                    // The chosen app cannot take a destination.
                    activity.startActivity(intent)
                }
            } catch (e: ActivityNotFoundException) {
                android.widget.Toast.makeText(activity, R.string.not_found, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
}
