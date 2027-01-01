package com.dayiroglu.ollo

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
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
import android.widget.Toast

class SettingsActivity : Activity() {
    private var page = R.id.tab_look
    private val prefs by lazy { getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    private val tabs = mapOf(
        R.id.tab_look to R.id.page_look,
        R.id.tab_dock to R.id.page_dock,
        R.id.tab_music to R.id.page_drive,
        R.id.tab_vehicle to R.id.page_vehicle,
        R.id.tab_obd to R.id.page_obd,
        R.id.tab_about to R.id.page_about
    )

    private val obd by lazy { ObdSettings(this) { refresh() } }

    override fun onStart() {
        super.onStart()
        obd.start()
    }

    override fun onStop() {
        obd.stop()
        super.onStop()
    }

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Look.wrap(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        page = savedInstanceState?.getInt(PAGE) ?: intent.getIntExtra(PAGE, R.id.tab_look)

        click(R.id.back) { finish() }
        for (tab in tabs.keys) click(tab) { page = tab; refresh() }
        for ((id, side) in DOCK_TILES) click(id) { setDockSide(side) }
        click(R.id.odometer_card) { MaintenanceDialogs.askOdometer(this) { refresh() } }
        click(R.id.add) { MaintenanceDialogs.add(this) { refresh() } }
        click(R.id.projection_card) { Projection.choose(this) { refresh() } }
        click(R.id.android_card) { startActivity(Intent(Settings.ACTION_SETTINGS)) }
        click(R.id.oil_switch) { toggleOil() }
        refresh()
        // Coming from the upkeep card: that part is further down the vehicle page.
        if (savedInstanceState == null && intent.getBooleanExtra(UPKEEP, false)) {
            val upkeep = findViewById<View>(R.id.odometer_card)
            upkeep.post {
                val scroll = findViewById<View>(R.id.page_vehicle).parent.parent as android.widget.ScrollView
                scroll.scrollTo(0, (upkeep.top - 40 * resources.displayMetrics.density).toInt())
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(PAGE, page)
    }

    private fun click(id: Int, action: () -> Unit) = findViewById<View>(id).setOnClickListener { action() }

    private fun setDockSide(side: String) {
        if (side != "bottom" && Scene.chosen(this)) {
            android.widget.Toast.makeText(this, R.string.scene_bar, android.widget.Toast.LENGTH_LONG).show()
        }
        prefs.edit().putString(DOCK_SIDE, side).apply()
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
        findViewById<TextView>(R.id.odometer_value).text =
            Car.odometer(this)?.let { "$it ${Units.care(this)}" } ?: getString(R.string.not_set)
        findViewById<TextView>(R.id.projection_value).text =
            Projection.label(this) ?: getString(R.string.not_set)

        val items = Maintenance.load(this)
        findViewById<Switch>(R.id.oil_switch).isChecked = items.any { it.type == Maintenance.OIL }
        showTiles(items)
        showLook()
        showDock()
        showDrawer()
        paint()
        showMusic()
        showWeather()
        showMap()
        showVehicle()
        showAbout()
        showSystem()
        obd.show(rows(R.id.page_obd))
    }

    private fun showLook() {
        ThemePicker.show(this)
        val rows = rows(R.id.page_look_more)
        fun put(key: String, value: Int) {
            prefs.edit().putInt(key, value).apply()
            recreate()
        }
        // The colours stand right under the themes they belong with.
        rows.colors(R.string.accent, R.string.accent_hint, prefs.getInt(Accent.KEY, 0)) { put(Accent.KEY, it) }
        val on = Look.cards(this)
        rows.value(R.string.card_settings, R.string.card_settings_hint, "${on.count { it }}/${on.size}") {
            CardDialog.show(this) { refresh() }
        }
        // Classic changes its cards plainly.
        if (Theme3D.chosen(this) || Scene.chosen(this)) {
            rows.choice(R.string.card_motion, R.string.card_motion_hint, Look.MOTIONS, Look.motion(this)) {
                Look.setMotion(this, it)
                refresh()
            }
        }
        rows.toggle(R.string.welcome, R.string.welcome_hint, Welcome.enabled(this)) {
            prefs.edit().putBoolean(Welcome.KEY, it).apply()
        }
        rows.toggle(R.string.status_icons, R.string.status_icons_hint, prefs.getBoolean(Look.ICONS, true)) {
            prefs.edit().putBoolean(Look.ICONS, it).apply()
        }
        rows.choice(R.string.clock_format, R.string.clock_format_hint,
            listOf(R.string.auto, R.string.hours_12, R.string.hours_24), prefs.getInt(Look.CLOCK, 0)) { put(Look.CLOCK, it) }
        val languages = listOf(getString(R.string.system), "English", "Türkçe", "Español", "हिन्दी", "Русский", "Français", "Deutsch", "العربية", "Italiano")
        rows.choiceOf(R.string.language, R.string.language_hint, languages,
            Look.LANGUAGES.indexOf(Look.language(this)).coerceAtLeast(0)) {
            prefs.edit().putString(Look.LANGUAGE, Look.LANGUAGES[it]).apply()
            recreate()
        }
        rows.choice(R.string.theme_mode, R.string.theme_mode_hint,
            listOf(R.string.dark, R.string.light, R.string.auto, R.string.system), Look.mode(this)) { put(Look.MODE, it) }
        rows.choice(R.string.text_size, R.string.text_size_hint,
            listOf(R.string.size_s, R.string.size_m, R.string.size_l, R.string.size_xl), prefs.getInt(Look.TEXT, 1)) { put(Look.TEXT, it) }
    }

    private fun showDrawer() {
        val rows = rows(R.id.page_apps)
        rows.heading(R.string.drawer)
        val columns = prefs.getInt(AppsActivity.COLUMNS, 0)
        val counts = listOf(0, 4, 5, 6, 7, 8)
        rows.choiceOf(R.string.columns, R.string.columns_hint,
            counts.map { if (it == 0) getString(R.string.auto) else "$it" }, counts.indexOf(columns)) {
            prefs.edit().putInt(AppsActivity.COLUMNS, counts[it]).apply()
            refresh()
        }
        rows.choice(R.string.icon_size, R.string.icon_size_hint,
            listOf(R.string.icon_small, R.string.icon_normal, R.string.icon_large), prefs.getInt(AppsActivity.ICON, 1)) {
            prefs.edit().putInt(AppsActivity.ICON, it).apply()
            refresh()
        }
    }

    private fun showDock() {
        val rows = rows(R.id.page_dock_more)
        val count = Dock.count(this)
        rows.value(R.string.dock_count, R.string.dock_count_hint, "$count") {
            val choices = (Dock.MIN..Dock.MAX).toList()
            ListDialog.show(this, R.string.dock_count, choices.map { if (it == count) "$it  ✓" else "$it" }) {
                Dock.setCount(this, choices[it])
                refresh()
            }
        }
        rows.heading(R.string.dock_assign)
        rows.startGroup()
        rows.item(
            getString(R.string.side_button),
            getString(if (Dock.sideIsApp(this)) R.string.dock_is_app else R.string.dock_is_function, Dock.sideName(this))
        ) { Dock.sideMenu(this) { refresh() } }
        for (slot in 0 until count) {
            val line = if (Dock.isApp(this, slot)) R.string.dock_is_app else R.string.dock_is_function
            rows.item(
                getString(R.string.dock_button, slot + 1) + "  ·  " + Dock.name(this, slot),
                getString(line, Dock.target(this, slot))
            ) { Dock.menu(this, slot) { refresh() } }
        }
        rows.endGroup()
    }

    /** The highlight colour on the fixed parts of this screen. */
    private fun paint() {
        val accent = Accent.color(this)
        for (tab in tabs.keys) findViewById<View>(tab).apply {
            background = SettingsRows.tab(this@SettingsActivity)
            isSelected = tab == page
        }
        val fill = getColor(R.color.card_fill)
        for ((id, side) in DOCK_TILES) findViewById<View>(id).apply {
            background = Accent.selectable(
                context,
                Accent.shape(context, fill, 18f, getColor(R.color.line_card), 2f),
                Accent.shape(context, Accent.mix(context, fill, 0.14f), 18f, accent, 2f)
            )
            isSelected = side == dockSide(context)
        }
        for (id in intArrayOf(R.id.preview_left, R.id.preview_bottom, R.id.preview_right, R.id.preview_top)) {
            findViewById<View>(id).setBackgroundColor(accent)
        }
        findViewById<TextView>(R.id.odometer_value).setTextColor(accent)
        findViewById<TextView>(R.id.projection_value).setTextColor(accent)
        findViewById<TextView>(R.id.add).setTextColor(accent)
    }

    private fun showVehicle() {
        val rows = rows(R.id.page_vehicle_rows)
        fun put(key: String, value: Int) {
            prefs.edit().putInt(key, value).apply()
            refresh()
        }
        fun name(title: Int, hint: Int, key: String) {
            val current = Units.text(this, key)
            rows.value(title, hint, current) {
                val input = android.widget.EditText(this).apply {
                    isSingleLine = true
                    filters = arrayOf(android.text.InputFilter.LengthFilter(24))
                    setText(current)
                }
                AlertDialog.Builder(this)
                    .setTitle(title)
                    .setView(input)
                    .setPositiveButton(R.string.save) { _, _ ->
                        prefs.edit().putString(key, input.text.toString().trim()).apply()
                        refresh()
                    }
                    .setNegativeButton(R.string.cancel, null)
                    .show()
            }
        }
        rows.heading(R.string.section_info)
        rows.startGroup()
        name(R.string.your_name, R.string.your_name_hint, Units.DRIVER)
        name(R.string.car_name, 0, Units.CAR)
        name(R.string.car_tag, R.string.car_tag_hint, Units.TAG)
        rows.endGroup()

        rows.heading(R.string.section_units)
        rows.startGroup()
        rows.segmented(R.string.unit_speed, listOf(getString(R.string.auto), "km/h", "mph"),
            prefs.getInt(Units.SPEED, 0), R.string.unit_speed_hint) { put(Units.SPEED, it) }
        rows.segmented(R.string.unit_care, listOf(getString(R.string.same_as_speed), "km", "mi"),
            prefs.getInt(Units.CARE, 0), R.string.unit_care_hint) { put(Units.CARE, it) }
        fun signed(value: Int) = if (value == 0) getString(R.string.map_none) else if (value > 0) "+$value" else "$value"
        val offsets = (-10..10).toList()
        rows.value(R.string.speed_fix, R.string.speed_fix_hint, signed(Units.offset(this))) {
            ListDialog.show(this, R.string.speed_fix, offsets.map { signed(it) }) { put(Units.OFFSET, offsets[it]) }
        }
        val limits = listOf(0) + (30..180 step 10)
        fun limit(value: Int) = if (value == 0) getString(R.string.warn_off) else Units.speed(this, "$value")
        rows.value(R.string.speed_warn, R.string.speed_warn_hint, limit(Units.limit(this))) {
            ListDialog.show(this, R.string.speed_warn, limits.map { limit(it) }) { put(Units.LIMIT, limits[it]) }
        }
        rows.endGroup()

        rows.item(getString(R.string.swc_title), getString(R.string.swc_hint)) { SteeringKeys.show(this) }

        rows.toggle(R.string.background_km, R.string.background_km_hint, prefs.getBoolean(TripService.KEY, true)) {
            prefs.edit().putBoolean(TripService.KEY, it).apply()
            TripService.sync(this)
        }
    }

    private fun showAbout() {
        val rows = rows(R.id.page_about_rows)
        val project = "https://github.com/dayiroglu/OllO"
        rows.startGroup()
        rows.header(R.drawable.ic_launcher, R.string.app_name, R.string.app_tagline)
        rows.value(R.string.official_download, R.string.official_download_hint, "") { browse("$project/releases/latest") }
        @Suppress("DEPRECATION")
        val code = packageManager.getPackageInfo(packageName, 0).versionCode
        rows.value(R.string.app_version, 0, "${Updater.version(this)} ($code)", null)
        rows.value(R.string.check_update, R.string.check_update_hint, getString(R.string.search)) { Updater.check(this) }
        rows.value(R.string.crash_log, R.string.crash_log_hint, getString(R.string.view)) { showCrashLog() }
        rows.endGroup()

        rows.heading(R.string.community)
        rows.startGroup()
        rows.value(R.string.star, R.string.star_hint, "★") { browse(project) }
        rows.value(R.string.report, R.string.report_hint, "") { browse("$project/issues") }
        rows.value(R.string.source_code, R.string.source_hint, "") { browse(project) }
        rows.value(R.string.data_sources, R.string.data_sources_hint, "", null)
        rows.endGroup()
    }

    private fun showSystem() {
        val rows = rows(R.id.page_system_rows)
        rows.startGroup()
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val current = packageManager.resolveActivity(home, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
        val isHome = current?.activityInfo?.packageName == packageName
        rows.value(R.string.default_home, R.string.default_home_hint, getString(if (isHome) R.string.on else R.string.off)) {
            try {
                startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
            } catch (e: Exception) {
                // Without that screen, pressing "home" offers the choice.
                startActivity(home)
            }
        }
        rows.value(R.string.backup, R.string.backup_hint, "") { saveBackup() }
        rows.value(R.string.restore, R.string.restore_hint, "") { loadBackup() }
        rows.value(R.string.restart, R.string.restart_hint, "") { restart() }
        rows.endGroup()
    }

    /** Starts OllO afresh: a new task on the home screen, and the old process ends. */
    private fun restart() {
        startActivity(Intent.makeRestartActivityTask(android.content.ComponentName(this, MainActivity::class.java)))
        Runtime.getRuntime().exit(0)
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    private fun saveBackup() {
        try {
            val pick = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/json").putExtra(Intent.EXTRA_TITLE, Backup.NAME)
            startActivityForResult(pick, BACKUP_SAVE)
        } catch (e: Exception) {
            if (mayUseStorage(BACKUP_SAVE)) saveToFolder()
        }
    }

    private fun loadBackup() {
        try {
            val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
            startActivityForResult(pick, BACKUP_LOAD)
        } catch (e: Exception) {
            if (mayUseStorage(BACKUP_LOAD)) loadFromFolder()
        }
    }

    /** For head units with no file picker. False while the permission is being asked. */
    private fun mayUseStorage(request: Int): Boolean {
        val permission = android.Manifest.permission.WRITE_EXTERNAL_STORAGE
        if (android.os.Build.VERSION.SDK_INT > 29 ||
            checkSelfPermission(permission) == android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return true
        requestPermissions(arrayOf(permission), request)
        return false
    }

    private fun backupFiles() = listOfNotNull(
        android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS),
        getExternalFilesDir(null)
    ).map { java.io.File(it, Backup.NAME) }

    private fun saveToFolder() {
        for (file in backupFiles()) {
            try {
                file.writeText(Backup.write(this))
                return toast(getString(R.string.backup_done) + "\n" + file.path)
            } catch (e: Exception) {
                // Try the app's own folder.
            }
        }
        toast(getString(R.string.backup_failed))
    }

    private fun loadFromFolder() {
        val text = backupFiles().firstNotNullOfOrNull { file ->
            try {
                file.readText()
            } catch (e: Exception) {
                null
            }
        }
        if (text == null) toast(getString(R.string.restore_failed)) else confirmRestore(text)
    }

    private fun confirmRestore(text: String) {
        AlertDialog.Builder(this)
            .setTitle(R.string.restore)
            .setMessage(R.string.restore_confirm)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                if (!Backup.restore(this, text)) toast(getString(R.string.restore_failed))
                else {
                    // Start over, so that every screen reads the restored values.
                    startActivity(Intent(this, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun browse(address: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address)))
        } catch (e: Exception) {
            Toast.makeText(this, R.string.not_found, Toast.LENGTH_SHORT).show()
        }
    }

    private fun showCrashLog() {
        val log = CrashLog.read(this)
        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.crash_log)
            .setMessage(log.ifEmpty { getString(R.string.no_crash) })
            .setNegativeButton(R.string.close, null)
        if (log.isNotEmpty()) {
            dialog.setPositiveButton(R.string.copy) { _, _ ->
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("OllO", log))
            }
            dialog.setNeutralButton(R.string.delete) { _, _ -> CrashLog.clear(this) }
        }
        dialog.show()
    }

    // Coming back from a system screen may have changed what is shown.
    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun rows(id: Int): SettingsRows {
        val page = findViewById<LinearLayout>(id)
        page.removeAllViews()
        return SettingsRows(this, page)
    }

    private fun showMusic() {
        val rows = rows(R.id.page_music_settings)
        rows.heading(R.string.tab_music)
        rows.toggle(R.string.resume_play, R.string.resume_play_hint, prefs.getBoolean(Autoplay.KEY, false)) {
            prefs.edit().putBoolean(Autoplay.KEY, it).apply()
        }
        rows.choice(R.string.music_card, R.string.music_card_hint, listOf(R.string.card_records, R.string.card_player),
            if (prefs.getBoolean(MusicPage.OWN_CARD, false)) 1 else 0) {
            prefs.edit().putBoolean(MusicPage.OWN_CARD, it == 1).apply()
            refresh()
        }
        val none = getString(R.string.not_set)
        rows.value(R.string.music_app, R.string.music_app_hint, Projection.label(this, "player") ?: none) {
            Projection.choose(this, "player") { refresh() }
        }
        val listening = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
            ?.contains(packageName) == true
        rows.value(R.string.media_access, R.string.media_access_hint, getString(if (listening) R.string.on else R.string.off)) {
            try {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            } catch (e: Exception) {
                // Some head units do not ship this settings screen.
            }
        }
        rows.toggle(R.string.online_covers, R.string.online_covers_hint, prefs.getBoolean(Covers.KEY, false)) {
            prefs.edit().putBoolean(Covers.KEY, it).apply()
        }
        rows.value(R.string.clear_covers, R.string.clear_covers_hint, "") {
            Covers.clear(this)
            Toast.makeText(this, R.string.done, Toast.LENGTH_SHORT).show()
        }
    }

    private fun showMap() {
        val rows = rows(R.id.page_map_settings)
        rows.heading(R.string.tab_map)
        fun put(key: String, value: Int) {
            prefs.edit().putInt(key, value).apply()
            refresh()
        }
        rows.choice(R.string.map_direction, R.string.map_direction_hint,
            listOf(R.string.north_up, R.string.heading_up), prefs.getInt(MapPage.HEADING, 1)) { put(MapPage.HEADING, it) }
        rows.choice(R.string.map_view, R.string.map_view_hint,
            listOf(R.string.view_2d, R.string.view_3d), prefs.getInt(MapPage.TILT, 1)) { put(MapPage.TILT, it) }
        rows.choice(R.string.speed_zoom, R.string.speed_zoom_hint,
            listOf(R.string.auto, R.string.always, R.string.never), prefs.getInt(MapPage.ZOOM, 0)) { put(MapPage.ZOOM, it) }
        rows.choice(R.string.car_position, R.string.car_position_hint,
            listOf(R.string.middle, R.string.lower), prefs.getInt(MapPage.LOW, 0)) { put(MapPage.LOW, it) }
        rows.toggle(R.string.street_name, R.string.street_name_hint, prefs.getInt(MapPage.STREET, 1) == 1) {
            prefs.edit().putInt(MapPage.STREET, if (it) 1 else 0).apply()
        }
        rows.toggle(R.string.live_map, R.string.live_map_hint, prefs.getInt(MapPage.LIVE, 1) == 1) {
            prefs.edit().putInt(MapPage.LIVE, if (it) 1 else 0).apply()
        }
        rows.value(R.string.nav_app, R.string.nav_app_hint, Projection.label(this, "nav") ?: getString(R.string.auto)) {
            AlertDialog.Builder(this)
                .setTitle(R.string.nav_app)
                .setPositiveButton(R.string.choose_app) { _, _ -> Projection.choose(this, "nav") { refresh() } }
                .setNeutralButton(R.string.auto) { _, _ ->
                    prefs.edit().remove("nav").apply()
                    refresh()
                }
                .show()
        }
        showOffline(rows)
    }

    private val progress = Runnable { if (page == R.id.tab_music) refresh() }

    private fun showOffline(rows: SettingsRows) {
        val percent = OfflineMaps.progress(this)
        rows.heading(R.string.offline_map)
        rows.startGroup()
        rows.value(R.string.map_file, R.string.map_file_hint, OfflineMaps.name(this) ?: getString(R.string.map_none)) {
            val permission = android.Manifest.permission.READ_EXTERNAL_STORAGE
            if (android.os.Build.VERSION.SDK_INT <= 29 &&
                checkSelfPermission(permission) != android.content.pm.PackageManager.PERMISSION_GRANTED
            ) requestPermissions(arrayOf(permission), STORAGE) else chooseMap()
        }
        rows.value(R.string.map_download, R.string.map_download_hint, percent?.let { "$it%" } ?: "") {
            if (percent == null) browseMaps("") else AlertDialog.Builder(this)
                .setMessage(R.string.map_cancel)
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    OfflineMaps.cancel(this)
                    refresh()
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
        }
        rows.value(R.string.map_where, R.string.map_where_hint, "") {
            val address = "https://" + OfflineMaps.SERVER
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address)))
            } catch (e: Exception) {
                Toast.makeText(this, address, Toast.LENGTH_LONG).show()
            }
        }
        rows.endGroup()
        val list = findViewById<View>(R.id.page_map_settings)
        list.removeCallbacks(progress)
        if (percent != null) list.postDelayed(progress, 2000)
    }

    private fun chooseMap() {
        val files = OfflineMaps.files(this)
        val names = listOf(getString(R.string.map_none)) +
            files.map { "${it.name}  ·  ${it.length() / 1_000_000} MB" } + getString(R.string.map_browse)
        ListDialog.show(this, R.string.map_file, names) {
            when {
                it == 0 -> OfflineMaps.choose(this, null, null)
                it <= files.size -> OfflineMaps.choose(this, files[it - 1].path, files[it - 1].name)
                else -> try {
                    val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                    startActivityForResult(pick, MAP_FILE)
                } catch (e: Exception) {
                    Toast.makeText(this, R.string.not_found, Toast.LENGTH_SHORT).show()
                }
            }
            refresh()
        }
    }

    /** Walks the folders of the download server until a map is picked. */
    private fun browseMaps(folder: String) {
        Toast.makeText(this, R.string.map_loading, Toast.LENGTH_SHORT).show()
        Thread {
            val entries = try {
                OfflineMaps.list(applicationContext, folder)
            } catch (e: Exception) {
                emptyList()
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (entries.isEmpty()) {
                    Toast.makeText(this, R.string.net_error, Toast.LENGTH_SHORT).show()
                    return@runOnUiThread
                }
                val names = entries.map { entry ->
                    val name = entry.link.removeSuffix("/").removeSuffix(".map").split('-')
                        .joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
                    if (entry.link.endsWith("/")) "$name  ›" else "$name  ·  ${entry.size}"
                }
                ListDialog.show(this, R.string.map_download, names) {
                    val link = folder + entries[it].link
                    if (link.endsWith("/")) browseMaps(link) else {
                        OfflineMaps.download(this, link)
                        refresh()
                    }
                }
            }
        }.start()
    }

    override fun onRequestPermissionsResult(request: Int, permissions: Array<out String>, results: IntArray) {
        if (request == ObdSettings.PERMISSION) {
            if (results.firstOrNull() == android.content.pm.PackageManager.PERMISSION_GRANTED) obd.chooseDevice()
            return
        }
        val granted = results.firstOrNull() == android.content.pm.PackageManager.PERMISSION_GRANTED
        when (request) {
            STORAGE -> chooseMap()
            // Without the permission the app's own folder still works.
            BACKUP_SAVE -> saveToFolder()
            BACKUP_LOAD -> if (granted) loadFromFolder() else toast(getString(R.string.restore_failed))
        }
    }

    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        if (request == ThemePicker.PICK_KEY) {
            if (result == RESULT_OK) data?.data?.let { ThemePicker.picked(this, it) }
            return
        }
        val uri = data?.data
        if (result == RESULT_OK && uri != null && request == BACKUP_SAVE) {
            try {
                contentResolver.openOutputStream(uri)!!.use { it.write(Backup.write(this).toByteArray()) }
                toast(getString(R.string.backup_done))
            } catch (e: Exception) {
                toast(getString(R.string.backup_failed))
            }
            return
        }
        if (result == RESULT_OK && uri != null && request == BACKUP_LOAD) {
            val text = try {
                contentResolver.openInputStream(uri)!!.use { it.bufferedReader().readText() }
            } catch (e: Exception) {
                null
            }
            if (text == null) toast(getString(R.string.restore_failed)) else confirmRestore(text)
            return
        }
        if (request != MAP_FILE || result != RESULT_OK || uri == null) return
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: SecurityException) {
            // Readable until the device restarts.
        }
        val name = contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: uri.lastPathSegment ?: "map"
        if (name.endsWith(".map", true)) OfflineMaps.choose(this, uri.toString(), name)
        else Toast.makeText(this, R.string.map_bad, Toast.LENGTH_LONG).show()
        refresh()
    }

    private fun showWeather() {
        val rows = rows(R.id.page_weather_settings)
        rows.heading(R.string.weather)
        rows.startGroup()
        rows.toggle(R.string.weather_show, R.string.weather_show_hint, Weather.enabled(this)) {
            prefs.edit().putBoolean(Weather.SHOW, it).apply()
        }
        rows.segmented(R.string.weather_unit, listOf("°C", "°F"), if (Weather.fahrenheit(this)) 1 else 0) {
            prefs.edit().putBoolean(Weather.FAHRENHEIT, it == 1).apply()
            refresh()
        }
        rows.value(R.string.weather_city, R.string.weather_city_hint, Weather.cityLabel(this)) {
            CityDialog.show(this) { refresh() }
        }
        rows.endGroup()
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
        private const val STORAGE = 31
        private const val MAP_FILE = 32
        private const val BACKUP_SAVE = 33
        private const val BACKUP_LOAD = 34
        const val PAGE = "page"
        const val PREFS = "settings"
        const val UPKEEP = "upkeep"
        private const val DOCK_SIDE = "dock_side"
        private val DOCK_TILES = listOf(
            R.id.dock_left to "left", R.id.dock_right to "right", R.id.dock_top to "top", R.id.dock_bottom to "bottom"
        )

        /** Where the app bar sits in landscape; "dock_bottom" is what earlier versions saved. */
        fun dockSide(context: Context): String = if (Scene.chosen(context) &&
            context.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        ) "bottom" else Look.prefs(context).getString(DOCK_SIDE, null)
            ?: if (Look.prefs(context).getBoolean("dock_bottom", false)) "bottom" else "left"
    }
}
