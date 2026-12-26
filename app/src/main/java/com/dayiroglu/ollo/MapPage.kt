package com.dayiroglu.ollo

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.widget.FrameLayout
import org.json.JSONObject

/** OpenStreetMap drawn by assets/map.html; made when the page is first opened. */
class MapPage(private val activity: Activity) {
    private val frame = activity.findViewById<FrameLayout>(R.id.map_frame)
    private var web: WebView? = null
    private var last: Location? = null

    init {
        Web.round(frame)
    }

    fun open() {
        if (web != null) return
        val view = Web.create(activity) ?: return
        web = view
        view.settings.userAgentString = view.settings.userAgentString + " OllO car launcher"
        view.addJavascriptInterface(Bridge(), "ollo")
        frame.addView(view)
        val words = JSONObject()
            .put("search", activity.getString(R.string.directions))
            .put("none", activity.getString(R.string.no_place))
            .put("offline", activity.getString(R.string.net_error))
            .put("go", activity.getString(R.string.start_nav))
            .put("credit", activity.getString(R.string.osm_credit))
        val start = last ?: lastKnown()
        last = start
        val first = start?.let { "[${it.longitude},${it.latitude}]" } ?: "null"
        val html = activity.assets.open("map.html").bufferedReader().use { it.readText() }
            .replace("/*WORDS*/null", words.toString())
            .replace("/*START*/null", first)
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
        web?.evaluateJavascript("window.move&&move(${location.longitude},${location.latitude},$bearing)", null)
    }

    fun resume() = web?.onResume()
    fun pause() = web?.onPause()
    fun destroy() {
        frame.removeAllViews()
        web?.destroy()
    }

    private inner class Bridge {
        /** Hands the destination to the navigation app of the device. */
        @JavascriptInterface
        fun navigate(latitude: Double, longitude: Double) = activity.runOnUiThread {
            try {
                val target = Uri.parse("geo:$latitude,$longitude?q=$latitude,$longitude")
                activity.startActivity(Intent(Intent.ACTION_VIEW, target))
            } catch (e: ActivityNotFoundException) {
                android.widget.Toast.makeText(activity, R.string.not_found, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
}
