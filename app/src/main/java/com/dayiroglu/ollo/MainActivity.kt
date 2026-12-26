package com.dayiroglu.ollo

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.Toast

class MainActivity : Activity() {
    private companion object {
        const val PHONE = 3
        const val FUEL = 4
        const val BROWSER = 5
        const val MAP = 6
    }

    private lateinit var trip: TripComputer
    private var dockBottom = false
    private lateinit var pager: CockpitPager
    private lateinit var music: MusicPage
    private lateinit var radio: RadioPage
    private lateinit var phone: PhonePage
    private lateinit var fuel: FuelPage
    private lateinit var browser: BrowserPage
    private lateinit var map: MapPage
    private var expanded = false

    // Checks once a minute; Weather itself decides whether a new forecast is due.
    private val weatherTick = object : Runnable {
        override fun run() {
            Weather.refresh(this@MainActivity) { Weather.show(this@MainActivity) }
            pager.postDelayed(this, 60_000)
        }
    }
    override fun attachBaseContext(base: Context) {
        val configuration = Configuration(base.resources.configuration)
        configuration.fontScale = configuration.fontScale.coerceAtMost(1.1f)
        super.attachBaseContext(base.createConfigurationContext(configuration))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        dockBottom = readDockBottom()
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        setContentView(if (dockBottom && landscape) R.layout.activity_main_bottom else R.layout.activity_main)
        findViewById<View>(R.id.card_maintenance).setOnClickListener {
            MaintenanceDialogs.details(this) { showMaintenance() }
        }
        findViewById<View>(R.id.card_weather).setOnClickListener { Weather.details(this) }
        findViewById<View>(R.id.weather_chip).setOnClickListener { Weather.details(this) }

        pager = findViewById(R.id.pager)
        val dots = findViewById<DotsView>(R.id.dots)
        dots.count = pager.childCount
        music = MusicPage(this)
        radio = RadioPage(this)
        phone = PhonePage(this)
        fuel = FuelPage(this)
        browser = BrowserPage(this)
        map = MapPage(this)
        pager.onPage = {
            dots.selected = it
            // The map and the browser have the pull button where the dots are.
            dots.visibility = if (it >= BROWSER) View.INVISIBLE else View.VISIBLE
            expand(false)
            when (it) {
                PHONE -> phone.load()
                FUEL -> fuel.show()
                BROWSER -> browser.open()
                MAP -> map.open()
            }
        }
        setUpPull(R.id.pull_browser)
        setUpPull(R.id.pull_map)
        pager.show(savedInstanceState?.getInt("page") ?: 0, animate = false)
        findViewById<View>(R.id.btn_music).setOnClickListener { pager.show(1) }
        findViewById<View>(R.id.btn_radio).setOnClickListener { pager.show(2) }
        findViewById<View>(R.id.btn_phone).setOnClickListener { pager.show(PHONE) }
        findViewById<View>(R.id.btn_fuel).setOnClickListener { pager.show(FUEL) }
        findViewById<View>(R.id.btn_web).setOnClickListener { pager.show(BROWSER) }
        findViewById<View>(R.id.btn_map).setOnClickListener { pager.show(MAP) }
        Weather.show(this)
        trip = TripComputer(this, findViewById(R.id.gauge), findViewById(R.id.trip))
        trip.onFix = { map.move(it) }
        if (!trip.hasPermission()) {
            requestPermissions(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 1
            )
        }

        findViewById<View>(R.id.btn_nav).setOnClickListener { Projection.open(this) }
        open(R.id.btn_calendar, category(Intent.CATEGORY_APP_CALENDAR))
        open(R.id.btn_apps, Intent(this, AppsActivity::class.java))
        open(R.id.btn_wifi, Intent(Settings.ACTION_WIFI_SETTINGS))
        open(R.id.btn_bluetooth, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        open(R.id.btn_voice, Intent(Intent.ACTION_VOICE_COMMAND))
        open(R.id.btn_settings, Intent(this, SettingsActivity::class.java))

        // Not built yet.
        for (id in intArrayOf(R.id.btn_theme)) {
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
        music.start()
        radio.start()
        fuel.show()
        if (pager.page == PHONE) phone.load()
        browser.resume()
        map.resume()
        pager.removeCallbacks(weatherTick)
        // Give GPS a moment to deliver a first position.
        pager.postDelayed(weatherTick, 3000)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("page", pager.page)
    }

    // Home pressed while already home: back to the first page.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pager.show(0)
    }

    override fun onStop() {
        music.stop()
        radio.stop()
        browser.pause()
        map.pause()
        pager.removeCallbacks(weatherTick)
        trip.stop()
        super.onStop()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        trip.start()
        if (requestCode == 2) phone.load()
    }

    override fun onDestroy() {
        browser.destroy()
        map.destroy()
        super.onDestroy()
    }

    /** Tap or drag the button: the cockpit grows over the cards, and back. */
    @SuppressLint("ClickableViewAccessibility")
    private fun setUpPull(id: Int) {
        val button = findViewById<View>(id)
        if (resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE) {
            button.visibility = View.GONE
            return
        }
        var downY = 0f
        button.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> downY = event.rawY
                MotionEvent.ACTION_UP -> {
                    val moved = event.rawY - downY
                    val slop = ViewConfiguration.get(this).scaledTouchSlop
                    if (moved > slop) expand(true) else if (moved < -slop) expand(false) else view.performClick()
                }
            }
            true
        }
        button.setOnClickListener { expand(!expanded) }
    }

    private fun expand(value: Boolean) {
        expanded = value
        val cards = findViewById<View>(R.id.card_maintenance).parent as View
        (cards.parent as View).visibility = if (value) View.GONE else View.VISIBLE
        findViewById<View>(R.id.pull_browser).rotation = if (value) 180f else 0f
        findViewById<View>(R.id.pull_map).rotation = if (value) 180f else 0f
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
