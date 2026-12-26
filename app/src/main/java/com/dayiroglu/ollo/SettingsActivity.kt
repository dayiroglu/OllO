package com.dayiroglu.ollo

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Switch
import android.widget.TextView

class SettingsActivity : Activity() {
    private var page = R.id.tab_look
    private val prefs by lazy { getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    private val tabs = mapOf(
        R.id.tab_look to R.id.page_look,
        R.id.tab_care to R.id.page_care,
        R.id.tab_system to R.id.page_system
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        page = savedInstanceState?.getInt(PAGE) ?: intent.getIntExtra(PAGE, R.id.tab_look)

        click(R.id.back) { finish() }
        for (tab in tabs.keys) click(tab) { page = tab; refresh() }
        click(R.id.dock_left) { setDockBottom(false) }
        click(R.id.dock_bottom) { setDockBottom(true) }
        click(R.id.odometer_card) { MaintenanceDialogs.askOdometer(this) { refresh() } }
        click(R.id.add) { MaintenanceDialogs.add(this) { refresh() } }
        click(R.id.projection_card) { Projection.choose(this) { refresh() } }
        click(R.id.android_card) { startActivity(Intent(Settings.ACTION_SETTINGS)) }
        click(R.id.oil_switch) { toggleOil() }
        refresh()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(PAGE, page)
    }

    private fun click(id: Int, action: () -> Unit) = findViewById<View>(id).setOnClickListener { action() }

    private fun setDockBottom(bottom: Boolean) {
        prefs.edit().putBoolean(DOCK_BOTTOM, bottom).apply()
        refresh()
    }

    private fun toggleOil() {
        val oil = Maintenance.load(this).firstOrNull { it.type == Maintenance.OIL }
        if (oil == null) {
            MaintenanceDialogs.edit(this, Maintenance.OIL) { refresh() }
        } else {
            Maintenance.save(this, Maintenance.load(this).filter { it.type != Maintenance.OIL })
            refresh()
        }
    }

    private fun refresh() {
        for ((tab, content) in tabs) {
            findViewById<View>(tab).isSelected = tab == page
            findViewById<View>(content).visibility = if (tab == page) View.VISIBLE else View.GONE
        }
        val bottom = prefs.getBoolean(DOCK_BOTTOM, false)
        findViewById<View>(R.id.dock_left).isSelected = !bottom
        findViewById<View>(R.id.dock_bottom).isSelected = bottom

        findViewById<TextView>(R.id.odometer_value).text =
            Car.odometer(this)?.let { "$it km" } ?: getString(R.string.not_set)
        findViewById<TextView>(R.id.projection_value).text =
            Projection.label(this) ?: getString(R.string.not_set)

        val items = Maintenance.load(this)
        findViewById<Switch>(R.id.oil_switch).isChecked = items.any { it.type == Maintenance.OIL }
        showTiles(items)
    }

    /** Reminder cards in two columns, one on a narrow screen. */
    private fun showTiles(items: List<Maintenance>) {
        val grid = findViewById<GridLayout>(R.id.tiles)
        grid.removeAllViews()
        val metrics = resources.displayMetrics
        grid.columnCount = if (metrics.widthPixels > metrics.heightPixels) 2 else 1
        for (item in items) {
            val tile = LayoutInflater.from(this).inflate(R.layout.tile_maintenance, grid, false)
            val color = item.color(this)
            tile.findViewById<ImageView>(R.id.icon).apply {
                setImageResource(item.icon)
                imageTintList = ColorStateList.valueOf(color)
            }
            tile.findViewById<TextView>(R.id.title).text = item.title(this)
            tile.findViewById<TextView>(R.id.left).apply {
                text = item.left(this@SettingsActivity)
                setTextColor(color)
            }
            tile.findViewById<ProgressBar>(R.id.bar).apply {
                progress = (100 * item.remaining(this@SettingsActivity)).toInt()
                progressTintList = ColorStateList.valueOf(color)
            }
            tile.setOnClickListener { MaintenanceDialogs.edit(this, item) { refresh() } }
            grid.addView(tile, GridLayout.LayoutParams().apply {
                width = 0
                height = LinearLayout.LayoutParams.WRAP_CONTENT
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                val gap = (6 * metrics.density).toInt()
                setMargins(gap, gap, gap, gap)
            })
        }
    }

    companion object {
        const val PAGE = "page"
        const val PREFS = "settings"
        const val DOCK_BOTTOM = "dock_bottom"
    }
}
