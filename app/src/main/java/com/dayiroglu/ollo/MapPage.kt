package com.dayiroglu.ollo

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject

/** OpenStreetMap drawn by assets/map.html; made when the page is first opened. */
class MapPage(private val activity: Activity) {
    private val frame = activity.findViewById<FrameLayout>(R.id.map_frame)
    private var web: WebView? = null
    private var offline: OfflineMapView? = null
    /** The map file the page was made for. */
    private var source: String? = null
    private var last: Location? = null
    /** The page could not load its parts, so it is made again next time. */
    private var broken = false

    private fun animated() = prefs.getInt(REVEAL, 1) == 1

    /** Takes the map far out while it is not yet looked at. */
    fun wide() {
        if (!animated()) return
        web?.evaluateJavascript("window.wide&&wide()", null)
        offline?.wide()
    }

    /** Comes from a wide view down to the car. */
    fun approach() {
        if (!animated()) return
        // A page still loading ignores this; it was told in its options.
        web?.evaluateJavascript("window.approach&&approach()", null)
        offline?.approach()
    }

    /** Makes the map before it is asked for, so that its card opens with the map already there. */
    fun preload() {
        if (shown() != null || !live()) return
        val network = activity.getSystemService(Activity.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        @Suppress("DEPRECATION")
        val online = network.activeNetworkInfo?.isConnected == true
        if (online || OfflineMaps.chosen(activity) != null) open()
    }

    /**
     * The part of the map that the lower cards hide, in pixels. The map is always as tall
     * as the large cockpit, so widening it only draws the curtain back.
     */
    private var hidden = 0
    /** Height of the narrow cockpit. */
    private var narrow = 0

    /** Answers what the cards take up while the cockpit is narrow, else null. */
    var room: () -> Int? = { null }

    init {
        Web.round(frame)
        frame.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            keepInPlace()
            frame.post { fit() }
        }
    }

    private fun fit() {
        val view = shown() ?: return
        val extra = room() ?: return
        if (frame.height == 0) return
        val height = frame.height + extra
        if (view.layoutParams.height == height && hidden == extra) return
        narrow = frame.height
        hidden = extra
        view.layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, height)
        offline?.hide(narrow, height)
        keepInPlace()
        restyle()
    }

    /** The native parts over the offline map stay where they were while the cockpit is wider. */
    private fun keepInPlace() {
        val overlays = offline?.overlays ?: return
        if (narrow == 0) return
        val grown = (frame.height - narrow).coerceAtLeast(0).toFloat()
        overlays.forEach {
            val gravity = (it.layoutParams as FrameLayout.LayoutParams).gravity and Gravity.VERTICAL_GRAVITY_MASK
            it.translationY = if (gravity == Gravity.BOTTOM) -grown else -grown / 2
        }
    }

    /**
     * The drawn map grows very slightly while the cockpit opens and draws back while it closes;
     * [share] is how much of the lower cards shows. Nothing is drawn again for this.
     */
    fun stretch(share: Float) {
        val view = shown() ?: return
        // Around the middle of the narrow cockpit, so the car stays where it is.
        view.pivotX = view.width / 2f
        view.pivotY = narrow / 2f
        val scale = 1f + STRETCH * (1f - share.coerceIn(0f, 1f))
        view.scaleX = scale
        view.scaleY = scale
    }

    private fun shown(): View? = web ?: offline?.view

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
        .put("hidden", (hidden / activity.resources.displayMetrics.density).toDouble())

    /** [asked] when the card is being opened, not made ahead. */
    fun open(asked: Boolean = false) {
        wanted = true
        if (broken) destroy()
        if (shown() != null) return
        hidden = 0
        frame.post { fit() }
        source = OfflineMaps.chosen(activity)
        if (!live()) {
            frame.removeAllViews()
            frame.addView(TextView(activity).apply {
                setText(R.string.live_map_off)
                gravity = Gravity.CENTER
                setTextColor(activity.getColor(R.color.muted))
            })
            return
        }
        source?.let { if (openOffline(it)) return }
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
            .replace("/*OPTIONS*/null", options().put("intro", asked && animated()).toString())
        view.loadDataWithBaseURL("https://ollo.invalid/", html, "text/html", "utf-8", null)
    }

    private fun openOffline(file: String): Boolean = try {
        val start = last ?: lastKnown()
        last = start
        val made = OfflineMapView(activity, file, start)
        offline = made
        frame.removeAllViews()
        frame.addView(made.view, FrameLayout.LayoutParams(-1, -1))
        made.overlays.forEach { frame.addView(it) }
        true
    } catch (e: Exception) {
        Toast.makeText(activity, R.string.map_bad, Toast.LENGTH_LONG).show()
        false
    }

    private fun lastKnown(): Location? = try {
        val manager = activity.getSystemService(Activity.LOCATION_SERVICE) as LocationManager
        manager.getProviders(true).mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.time }
    } catch (e: SecurityException) {
        null
    }

    fun move(location: Location) {
        last = location
        offline?.move(location)
        val bearing = if (location.hasBearing() && location.speed > 1.5f) location.bearing.toString() else "null"
        val speed = location.speed * 3.6f
        web?.evaluateJavascript("window.move&&move(${location.longitude},${location.latitude},$bearing,$speed)", null)
    }

    fun restyle() {
        web?.evaluateJavascript("window.apply&&apply(${options()})", null)
    }

    /** Picks up settings changed meanwhile. */
    fun resume() {
        OfflineMaps.progress(activity)
        // Another file or different options: the offline map is simply made again.
        if (!live() || offline != null || source != OfflineMaps.chosen(activity)) destroy()
        if (wanted) open()
        web?.onResume()
        web?.evaluateJavascript("window.apply&&apply(${options()})", null)
    }
    fun pause() = web?.onPause()
    fun destroy() {
        broken = false
        hidden = 0
        narrow = 0
        frame.removeAllViews()
        web?.destroy()
        web = null
        offline?.destroy()
        offline = null
    }

    companion object {
        private const val STRETCH = 0.025f
        const val HEADING = "map_heading"
        const val TILT = "map_tilt"
        const val ZOOM = "map_zoom"
        const val LOW = "map_low"
        const val STREET = "map_street"
        const val LIVE = "map_live"
        const val REVEAL = "map_reveal"
    }

    private inner class Bridge {
        @JavascriptInterface
        fun failed() = activity.runOnUiThread { broken = true }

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
