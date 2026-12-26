package com.dayiroglu.ollo

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var trip: TripComputer
    private var dockBottom = false
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        dockBottom = readDockBottom()
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        setContentView(if (dockBottom && landscape) R.layout.activity_main_bottom else R.layout.activity_main)
        findViewById<View>(R.id.card_maintenance).setOnClickListener {
            MaintenanceDialogs.details(this) { showMaintenance() }
        }
        findViewById<View>(R.id.card_weather).setOnClickListener { toast(R.string.coming_soon) }
        trip = TripComputer(this, findViewById(R.id.gauge), findViewById(R.id.trip))
        if (!trip.hasPermission()) {
            requestPermissions(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 1
            )
        }

        open(R.id.btn_nav, Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0")))
        open(R.id.btn_calendar, category(Intent.CATEGORY_APP_CALENDAR))
        open(R.id.btn_music, category(Intent.CATEGORY_APP_MUSIC))
        open(R.id.btn_phone, Intent(Intent.ACTION_DIAL))
        open(R.id.btn_map, category(Intent.CATEGORY_APP_MAPS))
        open(R.id.btn_web, category(Intent.CATEGORY_APP_BROWSER))
        open(R.id.btn_apps, Intent(this, AppsActivity::class.java))
        open(R.id.btn_wifi, Intent(Settings.ACTION_WIFI_SETTINGS))
        open(R.id.btn_bluetooth, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        open(R.id.btn_voice, Intent(Intent.ACTION_VOICE_COMMAND))
        open(R.id.btn_settings, Intent(this, SettingsActivity::class.java))

        // Not built yet.
        for (id in intArrayOf(R.id.btn_radio, R.id.btn_fuel, R.id.btn_theme)) {
            findViewById<View>(id)?.setOnClickListener { toast(R.string.coming_soon) }
        }
    }

    private fun readDockBottom() = getSharedPreferences(SettingsActivity.PREFS, Context.MODE_PRIVATE)
        .getBoolean(SettingsActivity.DOCK_BOTTOM, false)

    private fun showMaintenance() =
        Maintenance.show(findViewById(R.id.maintenance_rows), Maintenance.load(this).take(2), false)

    override fun onResume() {
        super.onResume()
        if (dockBottom != readDockBottom()) recreate() else showMaintenance()
    }

    override fun onStart() {
        super.onStart()
        trip.start()
    }

    override fun onStop() {
        trip.stop()
        super.onStop()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        trip.start()
    }

    private fun category(name: String) = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, name)

    private fun open(id: Int, intent: Intent) {
        findViewById<View>(id)?.setOnClickListener {
            try {
                startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: ActivityNotFoundException) {
                toast(R.string.not_found)
            } catch (e: SecurityException) {
                toast(R.string.not_found)
            }
        }
    }

    private fun toast(message: Int) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    // A home screen has nowhere to go back to.
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = Unit

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    // These flags work on Android 6 through current releases.
    @Suppress("DEPRECATION")
    private fun hideSystemBars() {
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            or View.SYSTEM_UI_FLAG_FULLSCREEN
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
    }
}
