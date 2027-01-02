package com.dayiroglu.ollo

import android.Manifest
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.view.KeyEvent
import android.os.SystemClock
import android.content.IntentFilter
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.content.res.Configuration
import android.os.Bundle
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import android.widget.LinearLayout
import android.widget.FrameLayout
import android.view.Gravity
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.TextClock
import android.widget.ImageButton
import android.widget.Toast

class MainActivity : Activity() {
    private companion object {
        const val HOME = 0
        const val MUSIC = 1
        const val RADIO = 2
        const val PHONE = 3
        const val FUEL = 4
        const val BROWSER = 5
        const val MAP = 6
    }

    private lateinit var trip: TripComputer
    private lateinit var obdStrip: ObdStrip
    private lateinit var pager: CockpitPager
    private lateinit var music: MusicPage
    private lateinit var radio: RadioPage
    private lateinit var phone: PhonePage
    private lateinit var fuel: FuelPage
    private lateinit var browser: BrowserPage
    private lateinit var map: MapPage
    private var expanded = false
    private var sliding: ValueAnimator? = null
    private var fullHeight = 0
    private var fullMargin = 0
    private var look = ""
    private var light = false

    /** The map is made a little after the start, ahead of its card. */
    private val mapAhead = Runnable { map.preload() }

    // Checks once a minute; Weather itself decides whether a new forecast is due.
    private val weatherTick = object : Runnable {
        override fun run() {
            Weather.refresh(this@MainActivity) { Weather.show(this@MainActivity) }
            // Automatic mode changes over at sunrise and sunset.
            if (Look.mode(this@MainActivity) == Look.AUTO && Look.isLight(this@MainActivity) != light) recreate()
            pager.postDelayed(this, 60_000)
        }
    }
    override fun attachBaseContext(base: Context) = super.attachBaseContext(Look.wrap(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A screen made from nothing, not again for a new look: the gauge greets, even if the process lived on.
        if (savedInstanceState == null) SpeedGaugeView.greeted = false
        Autoplay.start(this)
        look = Look.signature(this)
        Theme3D.start(this)
        light = Look.isLight(this)
        val dockSide = SettingsActivity.dockSide(this)
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val wide = dockSide == "top" || dockSide == "bottom"
        setContentView(if (wide && landscape) R.layout.activity_main_bottom else R.layout.activity_main)
        if (landscape && dockSide == "right") moveDockRight()
        if (landscape && dockSide == "top") moveDockTop()
        obdStrip = ObdStrip(this)
        ThemeSwitch.install(this)
        if (Scene.on) Scene.install(this)
        if (Theme3D.on) {
            Theme3D.weatherCard(this)
            Theme3D.shape(this)
        }
        findViewById<View>(R.id.card_maintenance).setOnClickListener {
            MaintenanceDialogs.details(this) { showMaintenance() }
        }
        findViewById<View>(R.id.card_weather).setOnClickListener { Weather.details(this) }
        findViewById<View>(R.id.weather_chip).setOnClickListener { Weather.details(this) }

        pager = findViewById(R.id.pager)
        val dots = findViewById<DotsView>(R.id.dots)
        val cards = Look.cards(this)
        pager.enabled = cards
        // The ways of changing cards belong to the Colorful and Scene themes.
        pager.motion = if (Theme3D.on) Look.motion(this) else 0
        pager.onPeek = { if (it == MAP) map.wide() }
        dots.count = cards.count { it }
        music = MusicPage(this) {
            Accent.paint(this)
            radio.redraw()
            phone.load()
            fuel.show()
            map.restyle()
        }
        radio = RadioPage(this)
        phone = PhonePage(this)
        fuel = FuelPage(this)
        browser = BrowserPage(this)
        map = MapPage(this)
        map.room = {
            val cards = lowerCards()
            if (!landscape || expanded || sliding?.isStarted == true || cards.height == 0) null
            else cards.height + (cards.layoutParams as ViewGroup.MarginLayoutParams).bottomMargin
        }
        pager.onPage = {
            dots.selected = cards.take(it).count { on -> on }
            // The map and the browser have the pull button where the dots are.
            dots.visibility = if (it >= BROWSER) View.INVISIBLE else View.VISIBLE
            Theme3D.page(this, it)
            expand(false, animate = false)
            fuel.active = it == FUEL
            fuel.show()
            when (it) {
                PHONE -> phone.load()
                BROWSER -> browser.open()
                MAP -> {
                    map.open(asked = true)
                    map.approach()
                }
            }
        }
        setUpPull(R.id.pull_browser)
        setUpPull(R.id.pull_map)
        Accent.alarm = false
        applyLook()
        SteeringKeys.register(this, steering, IntentFilter(Intent.ACTION_MEDIA_BUTTON).apply { priority = 1000 })
        val saved = savedInstanceState?.getInt("page") ?: 0
        pager.show(if (cards.getOrElse(saved) { false }) saved else pager.first(), animate = false)
        if (Weather.enabled(this)) {
            Weather.show(this)
        } else {
            findViewById<View>(R.id.card_weather).visibility = View.GONE
            (findViewById<View>(R.id.weather_chip).parent as View).visibility = View.GONE
        }
        trip = TripComputer(this, findViewById(R.id.gauge), findViewById(R.id.trip))
        val clock = findViewById<AnalogClockView?>(R.id.clock)
        trip.onFix = {
            map.move(it)
            clock?.fix(it)
        }
        trip.onSpeeding = { warnSpeed(it) }
        showNames()
        if (!trip.hasPermission()) {
            requestPermissions(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 1
            )
        }

        val openFunction: (Dock.Function) -> Unit = { function ->
            if (function.page >= 0) pager.show(function.page) else Dock.run(this, function)
        }
        findViewById<ImageButton>(R.id.btn_nav).apply {
            Dock.side(this@MainActivity, this)
            setOnClickListener { Dock.openSide(this@MainActivity, openFunction) }
            setOnLongClickListener {
                Dock.sideMenu(this@MainActivity) { recreate() }
                true
            }
        }
        Dock.build(this, findViewById(R.id.dock), openFunction) { recreate() }
        if (Theme3D.on) {
            Theme3D.paint(this)
            Theme3D.page(this, pager.page)
        }
        open(R.id.btn_wifi, Intent(Settings.ACTION_WIFI_SETTINGS))
        open(R.id.btn_bluetooth, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        findViewById<View>(R.id.btn_voice)?.apply {
            setOnClickListener { listen() }
            // The phone's own assistant stays one long press away.
            setOnLongClickListener {
                Dock.assistant(this@MainActivity)
                true
            }
        }
        open(R.id.btn_settings, Intent(this, SettingsActivity::class.java))

        val theme = findViewById<ImageButton>(R.id.btn_theme)
        theme.setImageResource(if (Look.isLight(this)) R.drawable.ic_moon else R.drawable.ic_sun)
        theme.setOnClickListener {
            Look.toggle(this)
            recreate()
        }
        // Last, so they lie over everything else.
        Welcome.show(this)
        ThemeSwitch.reveal(this)
    }

    /** The side layout with its bar on the other side; the margins are mirrored too. */
    private fun moveDockRight() {
        val content = findViewById<View>(R.id.cluster).parent as LinearLayout
        val root = content.parent as LinearLayout
        val bar = root.getChildAt(0)
        root.removeView(bar)
        root.addView(bar)
        val cluster = findViewById<View>(R.id.cluster)
        (cluster.layoutParams as ViewGroup.MarginLayoutParams).apply {
            marginStart = marginEnd
            marginEnd = 0
        }
        val cards = (findViewById<View>(R.id.card_maintenance).parent as View).parent as View
        cards.setPaddingRelative(cards.paddingEnd, cards.paddingTop, 0, cards.paddingBottom)
    }

    /** The bottom layout with its bar above everything else. */
    private fun moveDockTop() {
        val bar = findViewById<View>(R.id.dock).parent as View
        val root = bar.parent as LinearLayout
        root.removeView(bar)
        (bar.layoutParams as ViewGroup.MarginLayoutParams).topMargin = 0
        root.addView(bar, 0)
        val dp = resources.displayMetrics.density
        root.setPaddingRelative(root.paddingStart, (8 * dp).toInt(), root.paddingEnd, root.paddingBottom)
    }

    private fun applyLook() {
        val prefs = Look.prefs(this)
        val clock = findViewById<TextClock>(R.id.top_clock)
        when (prefs.getInt(Look.CLOCK, 0)) {
            1 -> {
                clock.format12Hour = "h:mm a"
                clock.format24Hour = "h:mm a"
            }
            2 -> {
                clock.format12Hour = "HH:mm"
                clock.format24Hour = "HH:mm"
            }
        }
        val icons = if (prefs.getBoolean(Look.ICONS, true)) View.VISIBLE else View.GONE
        findViewById<View>(R.id.btn_wifi).visibility = icons
        findViewById<View>(R.id.btn_bluetooth).visibility = icons
        Accent.paint(this)
    }

    /** The greeting and the car above the date of the home page. */
    private fun showNames() {
        if (HomeMiddle.greet(this)) return
        val column = findViewById<View>(R.id.sunrise).parent.parent as LinearLayout
        fun add(index: Int, value: String, size: Float, color: Int) = column.addView(TextView(this).apply {
            text = value
            textSize = size
            maxLines = 1
            includeFontPadding = false
            setTextColor(getColor(color))
            setPadding(0, 0, 0, (6 * resources.displayMetrics.density).toInt())
        }, index, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        var index = 0
        val driver = Units.text(this, Units.DRIVER)
        if (driver.isNotEmpty()) add(index++, getString(R.string.greeting, driver), 15f, R.color.text)
        val car = listOf(Units.text(this, Units.CAR), Units.text(this, Units.TAG)).filter { it.isNotEmpty() }
        if (car.isNotEmpty()) add(index, car.joinToString("  ·  "), 11f, R.color.muted)
    }

    private var speedBanner: TextView? = null

    /** A red notice over every page and a red cockpit border while over the limit. */
    private fun warnSpeed(speed: Int?) {
        if (speed == null) {
            speedBanner?.visibility = View.GONE
        } else {
            val banner = speedBanner ?: TextView(this).apply {
                val dp = resources.displayMetrics.density
                textSize = 18f
                setTextColor(-1)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                background = Accent.shape(this@MainActivity, LOW_RED, 30f)
                setPadding((22 * dp).toInt(), (8 * dp).toInt(), (22 * dp).toInt(), (8 * dp).toInt())
                val place = FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
                place.topMargin = (12 * dp).toInt()
                addContentView(this, place)
                speedBanner = this
            }
            banner.text = getString(R.string.speed_over, Units.speed(this, speed.toString()))
            banner.visibility = View.VISIBLE
        }
        if (Accent.speeding != (speed != null)) {
            Accent.speeding = speed != null
            Accent.cluster(this)
        }
    }

    private fun showMaintenance() {
        val rows = findViewById<LinearLayout>(R.id.maintenance_rows)
        val items = Maintenance.load(this).take(2)
        if (Theme3D.on) Theme3D.maintenance(rows, items) else Maintenance.show(rows, items, false)
    }

    override fun onResume() {
        super.onResume()
        if (look != Look.signature(this)) recreate() else showMaintenance()
    }

    private var shown = false
    /** When the screen was switched off with OllO in front, else 0. */
    private var sleptAt = 0L
    private var steeringAt = 0L

    /** Wheel buttons that arrive as a broadcast, also while another app is in front. */
    private val steering = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (SteeringKeys.learning) return
            val event = SteeringKeys.key(intent) ?: return
            if (event.action != KeyEvent.ACTION_DOWN) return
            // In the background only OllO's own sound is ours to steer; another app has its own keys.
            if (!shown && !RadioPlayer.on && !LocalPlayer.playing) return
            steer(SteeringKeys.action(context, event.keyCode) ?: return)
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val action = SteeringKeys.action(this, event.keyCode) ?: return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) steer(action)
        return true
    }

    private fun steer(action: SteeringKeys.Action) {
        // The same press can come both as a key and as a broadcast.
        val now = SystemClock.uptimeMillis()
        if (now - steeringAt < 400) return
        steeringAt = now
        val radioFirst = !LocalPlayer.playing && (RadioPlayer.on || RadioPlayer.last || pager.page == RADIO)
        fun step(direction: Int) = if (radioFirst) RadioPlayer.step(this, direction) else music.next(direction)
        when (action) {
            SteeringKeys.Action.NEXT -> step(1)
            SteeringKeys.Action.PREVIOUS -> step(-1)
            SteeringKeys.Action.PLAY -> {
                val station = RadioPlayer.station ?: RadioPlayer.favorites(this).firstOrNull()
                if (RadioPlayer.on) RadioPlayer.stop()
                else if (radioFirst && station != null) RadioPlayer.play(this, station)
                else music.toggle()
            }
            SteeringKeys.Action.PAGE_NEXT -> pager.step(1)
            SteeringKeys.Action.PAGE_PREVIOUS -> pager.step(-1)
            SteeringKeys.Action.VOICE -> if (shown) listen()
        }
    }

    override fun onStart() {
        super.onStart()
        shown = true
        // A head unit often only sleeps with the ignition off; waking it is a start for the driver.
        if (sleptAt > 0 && SystemClock.elapsedRealtime() - sleptAt > 60_000) {
            SpeedGaugeView.greeted = false
            findViewById<SpeedGaugeView>(R.id.gauge)?.greetAgain()
        }
        sleptAt = 0
        trip.start()
        TripService.sync(this)
        Obd.watch(this, this) { state ->
            obdStrip.show(state)
            trip.obd(state.speed.takeIf { Look.prefs(this).getInt(Obd.SPEED, 0) == 1 })
        }
        music.start()
        radio.start()
        fuel.show()
        if (LocalPlayer.tracks.isEmpty() && LocalPlayer.allowed(this)) LocalPlayer.load(this)
        if (pager.page == PHONE) phone.load()
        // May have been changed in the settings.
        pager.motion = if (Theme3D.on) Look.motion(this) else 0
        browser.resume()
        map.resume()
        if (Look.cards(this)[MAP]) pager.postDelayed(mapAhead, 2000)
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
        pager.show(pager.first())
    }

    override fun onStop() {
        shown = false
        val power = getSystemService(POWER_SERVICE) as android.os.PowerManager
        if (!power.isInteractive) sleptAt = SystemClock.elapsedRealtime()
        Obd.unwatch(this)
        music.stop()
        radio.stop()
        browser.pause()
        map.pause()
        pager.removeCallbacks(mapAhead)
        pager.removeCallbacks(weatherTick)
        trip.stop()
        super.onStop()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == PhonePage.PICK_CONTACT && resultCode == RESULT_OK) data?.data?.let { phone.picked(it) }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        trip.start()
        TripService.sync(this)
        if (requestCode == MusicPage.PERMISSION) LocalPlayer.load(this)
        if (requestCode == 2) phone.load()
        if (requestCode == VoiceDialog.PERMISSION && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) listen()
    }

    override fun onDestroy() {
        unregisterReceiver(steering)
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

    private fun lowerCards() = (findViewById<View>(R.id.card_maintenance).parent as View).parent as View

    /** Slides the cards away (or back) and flips the arrows. */
    private fun expand(value: Boolean, animate: Boolean = true) {
        if (value == expanded) return
        expanded = value
        val cards = lowerCards()
        val params = cards.layoutParams as ViewGroup.MarginLayoutParams
        sliding?.cancel()
        if (fullHeight == 0) {
            fullHeight = cards.height
            fullMargin = params.bottomMargin
        }
        val duration = if (animate) 320L else 0L
        for (id in intArrayOf(R.id.pull_browser, R.id.pull_map)) {
            findViewById<View>(id).animate().rotation(if (value) 180f else 0f).setDuration(duration).start()
        }
        fun set(share: Float) {
            params.height = (fullHeight * share).toInt()
            params.bottomMargin = (fullMargin * share).toInt()
            cards.alpha = share
            cards.layoutParams = params
            map.stretch(share)
        }
        fun finish() {
            cards.post {
                browser.release()
            }
            set(1f)
            map.stretch(if (expanded) 0f else 1f)
            params.height = ViewGroup.LayoutParams.WRAP_CONTENT
            cards.alpha = 1f
            cards.visibility = if (expanded) View.GONE else View.VISIBLE
            cards.layoutParams = params
        }
        if (!animate) return finish()
        val from = if (cards.visibility == View.VISIBLE) params.height.takeIf { it >= 0 } ?: fullHeight else 0
        // The most the cockpit still has to gain, or has gained.
        val extra = if (cards.visibility == View.VISIBLE) cards.height + params.bottomMargin else 0
        // The map is already as large as it will get and must not be touched.
        if (pager.page != MAP) browser.hold(extra)
        val start = from.toFloat() / fullHeight
        // Coming back, the cards must not be seen at full size before they begin to rise.
        set(start)
        cards.visibility = View.VISIBLE
        sliding = ValueAnimator.ofFloat(start, if (value) 0f else 1f).apply {
            this.duration = duration
            // The web page draws its new size before anything moves; the map has nothing to redraw.
            startDelay = if (pager.page == MAP) 0L else 90L
            interpolator = DecelerateInterpolator()
            addUpdateListener { set(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                private var cancelled = false
                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }
                override fun onAnimationEnd(animation: Animator) {
                    if (!cancelled) finish()
                }
            })
            start()
        }
    }

    fun listen() = VoiceDialog(this) { understand(it) }.show()

    /** The action a sentence asks for, or null when it means nothing here. */
    private fun understand(spoken: String): VoiceDialog.Outcome? {
        val language = getString(R.string.voice_language).substringBefore('-')
        val stations = RadioPlayer.favorites(this)
        val radio = RadioPlayer.on || RadioPlayer.last
        VoiceActions(this, { fuel }) { url ->
            if (Look.cards(this)[BROWSER]) {
                pager.show(BROWSER)
                browser.show(url)
            } else toast(R.string.voice_card_off)
        }.understand(spoken, language)?.let { return it }
        val command = VoiceParser.parse(spoken, language, stations.map { it.name }, radio) ?: return null
        fun done(label: Int, action: () -> Unit) = VoiceDialog.Outcome(getString(label), action = action)
        fun card(index: Int) = VoiceDialog.Outcome(getString(Look.CARDS[index])) {
            if (Look.cards(this)[index]) pager.show(index) else toast(R.string.voice_card_off)
        }
        fun openCard(index: Int) {
            if (Look.cards(this)[index]) pager.show(index)
        }
        fun station(index: Int) = VoiceDialog.Outcome(stations[index].name) {
            openCard(RADIO)
            RadioPlayer.play(this, stations[index])
        }
        fun tune(direction: Int) = done(R.string.card_radio) {
            openCard(RADIO)
            RadioPlayer.step(this, direction)
        }
        fun volume(change: Int, label: Int) = done(label) {
            val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (change == AudioManager.ADJUST_RAISE) audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
            val times = if (change == AudioManager.ADJUST_MUTE) 1 else 2
            repeat(times) { audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, change, AudioManager.FLAG_SHOW_UI) }
        }
        fun look(mode: Int) = done(R.string.voice_done) {
            Look.prefs(this).edit().putInt(Look.MODE, mode).apply()
            recreate()
        }
        return when (command.action) {
            VoiceParser.Action.HOME -> card(HOME)
            VoiceParser.Action.MUSIC -> card(MUSIC)
            VoiceParser.Action.RADIO -> card(RADIO)
            VoiceParser.Action.PHONE -> card(PHONE)
            VoiceParser.Action.FUEL -> card(FUEL)
            VoiceParser.Action.BROWSER -> card(BROWSER)
            VoiceParser.Action.MAP -> card(MAP)
            VoiceParser.Action.SETTINGS -> done(R.string.btn_settings) { startActivity(Intent(this, SettingsActivity::class.java)) }
            VoiceParser.Action.APPS -> done(R.string.btn_apps) { startActivity(Intent(this, AppsActivity::class.java)) }
            VoiceParser.Action.RADIO_PLAY -> done(R.string.card_radio) {
                openCard(RADIO)
                val last = RadioPlayer.station ?: stations.firstOrNull()
                if (last != null && !RadioPlayer.on) RadioPlayer.play(this, last)
            }
            VoiceParser.Action.RADIO_STOP -> done(R.string.voice_done) { RadioPlayer.stop() }
            VoiceParser.Action.STATION -> station(command.value.toInt())
            VoiceParser.Action.RADIO_NEXT -> tune(1)
            VoiceParser.Action.RADIO_PREVIOUS -> tune(-1)
            VoiceParser.Action.NEXT -> if (radio) tune(1) else done(R.string.card_music) { music.next(1) }
            VoiceParser.Action.PREVIOUS -> if (radio) tune(-1) else done(R.string.card_music) { music.next(-1) }
            VoiceParser.Action.MUSIC_NEXT -> done(R.string.card_music) { music.next(1) }
            VoiceParser.Action.MUSIC_PREVIOUS -> done(R.string.card_music) { music.next(-1) }
            VoiceParser.Action.MUSIC_PLAY -> done(R.string.card_music) {
                openCard(MUSIC)
                music.resume()
            }
            VoiceParser.Action.MUSIC_STOP -> done(R.string.voice_done) { music.pause() }
            VoiceParser.Action.STOP -> done(R.string.voice_done) { if (RadioPlayer.on) RadioPlayer.stop() else music.pause() }
            VoiceParser.Action.VOLUME_UP -> volume(AudioManager.ADJUST_RAISE, R.string.voice_volume_up)
            VoiceParser.Action.VOLUME_DOWN -> volume(AudioManager.ADJUST_LOWER, R.string.voice_volume_down)
            VoiceParser.Action.MUTE -> volume(AudioManager.ADJUST_MUTE, R.string.voice_mute)
            VoiceParser.Action.NIGHT -> look(Look.DARK)
            VoiceParser.Action.DAY -> look(Look.LIGHT)
            VoiceParser.Action.SONG -> {
                val track = LocalPlayer.tracks.firstOrNull {
                    VoiceParser.normalize(it.title, language).contains(command.value)
                } ?: return null
                VoiceDialog.Outcome(track.title) {
                    openCard(MUSIC)
                    LocalPlayer.play(this, track)
                }
            }
        }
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
