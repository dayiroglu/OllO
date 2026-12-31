package com.dayiroglu.ollo

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Space
import android.widget.Toast

/** The app bar buttons: how many there are and what each one opens. */
object Dock {
    const val MIN = 4
    const val MAX = 10
    private const val SIDE = "side_button"

    /** Something OllO can do; [page] is the cockpit page it shows, or -1. */
    class Function(val id: String, val label: Int, val icon: Int, val page: Int = -1)

    val FUNCTIONS = listOf(
        Function("home", R.string.btn_home, R.drawable.ic_home, 0),
        Function("music", R.string.btn_music, R.drawable.ic_music, 1),
        Function("radio", R.string.btn_radio, R.drawable.ic_radio, 2),
        Function("phone", R.string.btn_phone, R.drawable.ic_phone, 3),
        Function("fuel", R.string.btn_fuel, R.drawable.ic_fuel, 4),
        Function("web", R.string.btn_web, R.drawable.ic_globe, 5),
        Function("map", R.string.btn_map, R.drawable.ic_map, 6),
        Function("navigation", R.string.fn_navigation, R.drawable.ic_nav),
        Function("android_auto", R.string.fn_android_auto, R.drawable.ic_car),
        Function("carplay", R.string.fn_carplay, R.drawable.ic_carplay),
        Function("camera", R.string.fn_camera, R.drawable.ic_camera),
        Function("files", R.string.fn_files, R.drawable.ic_folder),
        Function("bluetooth", R.string.btn_bluetooth, R.drawable.ic_bluetooth),
        Function("wifi", R.string.btn_wifi, R.drawable.ic_wifi),
        Function("voice", R.string.btn_voice, R.drawable.ic_mic),
        Function("settings", R.string.btn_settings, R.drawable.ic_gear),
        Function("apps", R.string.btn_apps, R.drawable.ic_apps)
    )

    private val DEFAULTS = listOf("home", "music", "radio", "phone", "fuel", "web", "map", "apps", "settings", "bluetooth")

    private fun prefs(context: Context) = Look.prefs(context)

    fun count(context: Context) = prefs(context).getInt("dock_count", 8).coerceIn(MIN, MAX)

    fun setCount(context: Context, count: Int) = prefs(context).edit().putInt("dock_count", count).apply()

    private fun action(context: Context, slot: Int) =
        prefs(context).getString("dock_$slot", null) ?: "fn:${DEFAULTS[slot]}"

    /** The package of an assigned app that is still installed. */
    private fun app(context: Context, slot: Int): String? {
        val action = action(context, slot)
        if (!action.startsWith("app:")) return null
        val name = action.removePrefix("app:")
        return name.takeIf { context.packageManager.getLaunchIntentForPackage(it) != null }
    }

    private fun function(context: Context, slot: Int): Function {
        val id = action(context, slot).removePrefix("fn:")
        return FUNCTIONS.firstOrNull { it.id == id } ?: FUNCTIONS.first { it.id == DEFAULTS[slot] }
    }

    private fun appName(context: Context, app: String): String = try {
        val manager = context.packageManager
        manager.getApplicationLabel(manager.getApplicationInfo(app, 0)).toString()
    } catch (e: PackageManager.NameNotFoundException) {
        app
    }

    /** What the button opens, as words. */
    fun target(context: Context, slot: Int) = app(context, slot)?.let { appName(context, it) }
        ?: context.getString(function(context, slot).label)

    fun name(context: Context, slot: Int) =
        prefs(context).getString("dock_name_$slot", null) ?: target(context, slot)

    fun isApp(context: Context, slot: Int) = app(context, slot) != null

    fun signature(context: Context) =
        (0 until count(context)).joinToString { action(context, it) + name(context, it) } + sideAction(context)

    private fun glyph(context: Context, icon: Int): Drawable =
        context.getDrawable(icon)!!.mutate().apply { setTint(context.getColor(R.color.text)) }

    /** The icon of a function in a list: coloured, as on the dock, in the Colorful and Scene themes. */
    private fun listed(context: Context, function: Function): Drawable {
        val colored = if (Theme3D.on) Theme3D.icon(function.id) else 0
        return if (colored != 0) context.getDrawable(colored)!! else glyph(context, function.icon)
    }

    /** Fills the bar of the home screen. */
    fun build(activity: Activity, bar: LinearLayout, open: (Function) -> Unit, changed: () -> Unit) {
        val landscape = activity.resources.configuration.orientation ==
            android.content.res.Configuration.ORIENTATION_LANDSCAPE
        // Along the top and along the bottom it is the same wide bar.
        val bottom = landscape && SettingsActivity.dockSide(activity) in setOf("top", "bottom")
        val side = landscape && !bottom
        val count = count(activity)
        val size = when {
            // The road takes the left of the scene theme, so its bar is tighter.
            bottom && Scene.chosen(activity) && count > 8 -> 46
            bottom -> 54
            side -> if (count > 9) 36 else 41
            else -> if (count > 8) 38 else 41
        }
        val density = activity.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        bar.removeAllViews()
        for (slot in 0 until count) {
            val button = ImageButton(activity).apply {
                setBackgroundResource(R.drawable.side_button)
                scaleType = ImageView.ScaleType.FIT_CENTER
                val app = app(activity, slot)
                if (app != null) {
                    setImageDrawable(activity.packageManager.getApplicationIcon(app))
                    val pad = dp(size / 6)
                    setPadding(pad, pad, pad, pad)
                } else {
                    setImageResource(function(activity, slot).icon)
                    tag = function(activity, slot)
                    imageTintList = ColorStateList.valueOf(activity.getColor(R.color.text))
                    val pad = dp(size * 27 / 100)
                    setPadding(pad, pad, pad, pad)
                }
                contentDescription = name(activity, slot)
                setOnClickListener {
                    val chosen = app(activity, slot)
                    if (chosen == null) open(function(activity, slot))
                    else start(activity, activity.packageManager.getLaunchIntentForPackage(chosen))
                }
                setOnLongClickListener {
                    menu(activity, slot, changed)
                    true
                }
            }
            // On the side the free height is shared between the buttons.
            if (side && slot > 0) bar.addView(Space(activity), LinearLayout.LayoutParams(1, 0, 1f))
            bar.addView(button, LinearLayout.LayoutParams(dp(size), dp(size)).apply {
                if (bottom) marginEnd = dp(
                    if (slot == count - 1) 12 else if (!Scene.chosen(activity)) 18 else if (count > 8) 8 else 12
                )
                if (!landscape) marginStart = dp(4)
            })
        }
    }

    private fun start(activity: Activity, intent: Intent?) {
        try {
            activity.startActivity(intent!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Toast.makeText(activity, R.string.not_found, Toast.LENGTH_SHORT).show()
        }
    }

    fun assistant(activity: Activity) = start(activity, Intent(Intent.ACTION_VOICE_COMMAND))

    /** Runs a function that is not a cockpit page. */
    fun run(activity: Activity, function: Function) {
        when (function.id) {
            "navigation" -> Projection.open(activity, "nav")
            "android_auto" -> Projection.open(activity)
            "carplay" -> Projection.open(activity, "carplay")
            "camera" -> start(activity, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
            "files" -> start(
                activity,
                if (Build.VERSION.SDK_INT >= 29) Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_FILES)
                else Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)
            )
            "bluetooth" -> start(activity, Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            "wifi" -> start(activity, Intent(Settings.ACTION_WIFI_SETTINGS))
            "voice" -> (activity as? MainActivity)?.listen() ?: assistant(activity)
            "settings" -> start(activity, Intent(activity, SettingsActivity::class.java))
            "apps" -> start(activity, Intent(activity, AppsActivity::class.java))
        }
    }

    private fun title(context: Context, slot: Int) =
        context.getString(R.string.dock_button, slot + 1) + "  ·  " + name(context, slot)

    fun menu(activity: Activity, slot: Int, changed: () -> Unit) {
        val items = listOf(
            activity.getString(R.string.dock_change),
            activity.getString(R.string.dock_rename),
            activity.getString(R.string.dock_reset, activity.getString(FUNCTIONS.first { it.id == DEFAULTS[slot] }.label))
        )
        ListDialog.show(activity, title(activity, slot), items, null) {
            when (it) {
                0 -> chooseApp(
                    activity, activity.getString(R.string.dock_opens, slot + 1),
                    activity.getString(R.string.dock_function_of, slot + 1)
                ) { action ->
                    assign(activity, slot, action)
                    changed()
                }
                1 -> rename(activity, slot, changed)
                else -> {
                    prefs(activity).edit().remove("dock_$slot").remove("dock_name_$slot").apply()
                    changed()
                }
            }
        }
    }

    private fun assign(context: Context, slot: Int, action: String) =
        prefs(context).edit().putString("dock_$slot", action).remove("dock_name_$slot").apply()

    private fun chooseApp(activity: Activity, title: String, functionTitle: String, assign: (String) -> Unit) {
        val manager = activity.packageManager
        val apps = manager
            .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .filter { it.activityInfo.packageName != activity.packageName }
            .distinctBy { it.activityInfo.packageName }
            .map { Triple(it.activityInfo.packageName, it.loadLabel(manager).toString(), it) }
            .sortedBy { it.second.lowercase() }
        val names = listOf("★  " + activity.getString(R.string.dock_functions)) + apps.map { it.second }
        val icons = listOf(listed(activity, FUNCTIONS.first { it.id == "apps" })) + apps.map { it.third.loadIcon(manager) }
        ListDialog.show(activity, title, names, icons) {
            if (it == 0) chooseFunction(activity, functionTitle, assign) else assign("app:" + apps[it - 1].first)
        }
    }

    private fun chooseFunction(activity: Activity, title: String, assign: (String) -> Unit) {
        ListDialog.show(
            activity, title,
            FUNCTIONS.map { activity.getString(it.label) }, FUNCTIONS.map { listed(activity, it) }
        ) { assign("fn:" + FUNCTIONS[it].id) }
    }

    // The round button beside the dock. Until something is chosen it opens Android Auto or CarPlay.

    private fun sideAction(context: Context) = prefs(context).getString(SIDE, null)

    private fun sideApp(context: Context): String? = sideAction(context)?.takeIf { it.startsWith("app:") }
        ?.removePrefix("app:")?.takeIf { context.packageManager.getLaunchIntentForPackage(it) != null }

    private fun sideFunction(context: Context): Function? =
        sideAction(context)?.removePrefix("fn:")?.let { id -> FUNCTIONS.firstOrNull { it.id == id } }

    fun sideIsApp(context: Context) = sideApp(context) != null

    fun sideName(context: Context): String = sideApp(context)?.let { appName(context, it) }
        ?: context.getString(sideFunction(context)?.label ?: R.string.fn_android_auto)

    /** Draws the side button: its app, its function or the arrow it began with. */
    fun side(activity: Activity, button: ImageButton) {
        val app = sideApp(activity)
        val function = sideFunction(activity)
        val colored = if (Theme3D.on && function != null) Theme3D.icon(function.id) else 0
        button.contentDescription = sideName(activity)
        when {
            app != null -> button.setImageDrawable(activity.packageManager.getApplicationIcon(app))
            colored != 0 -> button.setImageResource(colored)
            else -> button.setImageResource(function?.icon ?: R.drawable.ic_nav)
        }
        button.imageTintList =
            if (app != null || colored != 0) null else ColorStateList.valueOf(Accent.color(activity))
    }

    fun openSide(activity: Activity, open: (Function) -> Unit) {
        val app = sideApp(activity)
        val function = sideFunction(activity)
        when {
            app != null -> start(activity, activity.packageManager.getLaunchIntentForPackage(app))
            function != null -> open(function)
            else -> Projection.open(activity)
        }
    }

    fun sideMenu(activity: Activity, changed: () -> Unit) {
        val title = activity.getString(R.string.side_button)
        val items = listOf(
            activity.getString(R.string.dock_change),
            activity.getString(R.string.dock_reset, activity.getString(R.string.fn_android_auto))
        )
        ListDialog.show(activity, title + "  ·  " + sideName(activity), items, null) {
            if (it == 0) chooseApp(activity, title, title) { action ->
                prefs(activity).edit().putString(SIDE, action).apply()
                changed()
            } else {
                prefs(activity).edit().remove(SIDE).apply()
                changed()
            }
        }
    }

    private fun rename(activity: Activity, slot: Int, changed: () -> Unit) {
        val input = EditText(activity).apply {
            isSingleLine = true
            setText(name(activity, slot))
            selectAll()
        }
        AlertDialog.Builder(activity)
            .setTitle(R.string.dock_rename)
            .setView(input)
            .setPositiveButton(R.string.save) { _, _ ->
                val name = input.text.toString().trim()
                val edit = prefs(activity).edit()
                if (name.isEmpty()) edit.remove("dock_name_$slot") else edit.putString("dock_name_$slot", name)
                edit.apply()
                changed()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
