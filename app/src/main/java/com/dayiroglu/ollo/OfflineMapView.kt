package com.dayiroglu.ollo

import android.app.Activity
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.location.Location
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.Rotation
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.util.AndroidUtil
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.layer.overlay.Marker
import org.mapsforge.map.layer.renderer.TileRendererLayer
import org.mapsforge.map.reader.MapFile
import org.mapsforge.map.rendertheme.internal.MapsforgeThemes

/** The map drawn from a .map file, with no internet. Throws if the file cannot be read. */
class OfflineMapView(private val activity: Activity, private val source: String, start: Location?) {
    private val prefs = activity.getSharedPreferences(SettingsActivity.PREFS, Activity.MODE_PRIVATE)
    private val map: MapFile
    val view: MapView
    /** Drawn over the map: the credit and the zoom buttons. */
    val overlays = ArrayList<View>()
    private val car: Marker
    private var touched = 0L
    private var anchor = 0.5f
    /** The zoom to come back to while the map approaches, else null. */
    private var rest: Int? = null
    private val landing = ArrayList<Runnable>()

    fun wide() {
        landing.forEach { view.removeCallbacks(it) }
        landing.clear()
        val to = rest ?: view.model.mapViewPosition.zoomLevel.toInt()
        rest = to
        view.setZoomLevel((to - STEPS).coerceAtLeast(2).toByte())
    }

    /** Comes down level by level, each one eased by the map itself. */
    fun approach() {
        wide()
        val to = rest ?: return
        for (i in 1..STEPS) {
            val step = Runnable {
                view.model.mapViewPosition.setZoomLevel((to - STEPS + i).coerceAtLeast(2).toByte(), true)
                if (i == STEPS) rest = null
            }
            landing.add(step)
            view.postDelayed(step, 300L + i * 280L)
        }
    }

    init {
        if (prefs.getInt(MapPage.LOW, 0) == 1) anchor = 0.7f
        AndroidGraphicFactory.createInstance(activity.application)
        val stream = OfflineMaps.open(activity, source) ?: throw IllegalStateException()
        map = MapFile(stream)
        view = MapView(activity)
        view.isClickable = true
        view.mapScaleBar.isVisible = false
        view.setBuiltInZoomControls(false)
        view.model.frameBufferModel.overdrawFactor = 1.5
        val light = Look.isLight(activity)
        val cache = AndroidUtil.createTileCache(
            activity, "offline-$light-${source.hashCode()}", view.model.displayModel.tileSize,
            1f, view.model.frameBufferModel.overdrawFactor
        )
        val layer = TileRendererLayer(cache, map, view.model.mapViewPosition, AndroidGraphicFactory.INSTANCE)
        layer.setXmlRenderTheme(if (light) MapsforgeThemes.DEFAULT else MapsforgeThemes.DARK)
        view.layerManager.layers.add(layer)

        val dot = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Accent.color(activity))
            setStroke(dp(3), Color.WHITE)
            setSize(dp(22), dp(22))
        }
        val here = start?.let { LatLong(it.latitude, it.longitude) }
        val inside = here != null && map.boundingBox().contains(here)
        val center = if (inside) here!! else map.startPosition()
        car = Marker(here ?: center, AndroidGraphicFactory.convertToBitmap(dot), 0, 0)
        view.layerManager.layers.add(car)
        view.setCenter(center)
        view.setZoomLevel((if (inside) 16 else 9).toByte())
        view.setMapViewCenterY(anchor)
        // After a drag the map stays put for a while before following the car again.
        view.setOnTouchListener { _, _ ->
            touched = SystemClock.uptimeMillis()
            false
        }
        overlays.add(credit())
        overlays.add(button("+", -dp(24)) { view.model.mapViewPosition.zoomIn() })
        overlays.add(button("\u2212", dp(24)) { view.model.mapViewPosition.zoomOut() })
    }

    /** Only the upper [narrow] pixels of the [full] height show; the car is centred in those. */
    fun hide(narrow: Int, full: Int) {
        anchor = (if (prefs.getInt(MapPage.LOW, 0) == 1) 0.7f else 0.5f) * narrow / full
        view.setMapViewCenterY(anchor)
    }

    private fun dp(value: Int) = (value * activity.resources.displayMetrics.density).toInt()

    private fun credit() = TextView(activity).apply {
        setText(R.string.osm_credit)
        textSize = 9f
        setTextColor(activity.getColor(R.color.muted))
        layoutParams = FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.START).apply {
            leftMargin = activity.resources.displayMetrics.widthPixels / 8
            bottomMargin = dp(8)
        }
    }

    private fun button(sign: String, offset: Int, click: () -> Unit) = TextView(activity).apply {
        text = sign
        textSize = 20f
        gravity = Gravity.CENTER
        setTextColor(activity.getColor(R.color.text))
        setBackgroundResource(R.drawable.round_button)
        layoutParams = FrameLayout.LayoutParams(dp(40), dp(40), Gravity.END or Gravity.CENTER_VERTICAL).apply {
            marginEnd = dp(28)
            topMargin = offset.coerceAtLeast(0) * 2
            bottomMargin = (-offset).coerceAtLeast(0) * 2
        }
        setOnClickListener {
            touched = SystemClock.uptimeMillis()
            click()
        }
    }

    fun move(location: Location) {
        val here = LatLong(location.latitude, location.longitude)
        car.latLong = here
        val speed = location.speed * 3.6f
        if (SystemClock.uptimeMillis() - touched > 8000 && map.boundingBox().contains(here)) {
            view.setCenter(here)
            val auto = when {
                speed < 40 -> 17
                speed < 80 -> 16
                else -> 15
            }
            val zoom = prefs.getInt(MapPage.ZOOM, 0)
            if (rest == null && (zoom == 1 || (zoom == 0 && speed > 10))) view.setZoomLevel(auto.toByte())
            val turn = prefs.getInt(MapPage.HEADING, 1) == 1
            if (!turn) {
                view.rotate(Rotation(0f, view.width * 0.5f, view.height * anchor))
            } else if (location.hasBearing() && location.speed > 1.5f) {
                view.rotate(Rotation(-location.bearing, view.width * 0.5f, view.height * anchor))
            }
        }
        view.layerManager.redrawLayers()
    }

    fun destroy() {
        landing.forEach { view.removeCallbacks(it) }
        view.destroyAll()
        map.close()
    }

    private companion object {
        const val STEPS = 5
    }
}
