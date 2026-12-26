package com.dayiroglu.ollo

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

class SettingsActivity : Activity() {
    private var page = R.id.menu_app_bar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        val portrait = resources.displayMetrics.run { heightPixels > widthPixels }
        if (portrait) {
            findViewById<LinearLayout>(R.id.root).orientation = LinearLayout.VERTICAL
            findViewById<View>(R.id.menu_scroll).layoutParams =
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        page = savedInstanceState?.getInt(PAGE) ?: intent.getIntExtra(PAGE, R.id.menu_app_bar)

        findViewById<View>(R.id.menu_back).setOnClickListener { finish() }
        findViewById<View>(R.id.menu_app_bar).setOnClickListener { open(R.id.menu_app_bar) }
        findViewById<View>(R.id.menu_maintenance).setOnClickListener { open(R.id.menu_maintenance) }
        findViewById<View>(R.id.menu_android).setOnClickListener {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }

        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        fun setBottom(bottom: Boolean) {
            prefs.edit().putBoolean(DOCK_BOTTOM, bottom).apply()
            open(R.id.menu_app_bar)
        }
        findViewById<View>(R.id.align_bottom).setOnClickListener { setBottom(true) }
        findViewById<View>(R.id.align_left).setOnClickListener { setBottom(false) }
        findViewById<View>(R.id.add).setOnClickListener { MaintenanceDialogs.add(this) { open(page) } }
        open(page)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(PAGE, page)
    }

    private fun open(id: Int) {
        page = id
        val appBar = id == R.id.menu_app_bar
        findViewById<View>(R.id.page_app_bar).visibility = if (appBar) View.VISIBLE else View.GONE
        findViewById<View>(R.id.page_maintenance).visibility = if (appBar) View.GONE else View.VISIBLE
        findViewById<TextView>(R.id.page_title).setText(if (appBar) R.string.app_bar else R.string.maintenance)
        findViewById<View>(R.id.menu_app_bar).isSelected = appBar
        findViewById<View>(R.id.menu_maintenance).isSelected = !appBar

        val bottom = getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(DOCK_BOTTOM, false)
        findViewById<View>(R.id.align_bottom).isSelected = bottom
        findViewById<View>(R.id.align_left).isSelected = !bottom

        Maintenance.show(findViewById(R.id.rows), Maintenance.load(this), true) { item ->
            MaintenanceDialogs.edit(this, item) { open(page) }
        }
    }

    companion object {
        const val PAGE = "page"
        const val PREFS = "settings"
        const val DOCK_BOTTOM = "dock_bottom"
    }
}
