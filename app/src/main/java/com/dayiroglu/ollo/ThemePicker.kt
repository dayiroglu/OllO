package com.dayiroglu.ollo

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.text.InputFilter
import android.view.View
import android.view.Window
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** The looks with their pictures, and the unlocking of the paid ones. */
object ThemePicker {
    const val PICK_KEY = 35
    private var dialog: Dialog? = null

    fun show(activity: Activity) {
        val three = Theme3D.chosen(activity)
        val scene = Scene.chosen(activity)
        card(activity, R.id.theme_classic_card, !three && !scene)
        card(activity, R.id.theme_three_card, three)
        card(activity, R.id.theme_scene_card, scene)
        status(activity, R.id.theme_classic_status, !three && !scene, R.string.theme_free)
        paid(activity, License.THREE, three, R.id.theme_three_card, R.id.theme_three_status, R.id.theme_donate)
        paid(activity, License.SCENE, scene, R.id.theme_scene_card, R.id.theme_scene_status, R.id.theme_scene_donate)
        activity.findViewById<View>(R.id.theme_classic_card).setOnClickListener { pick(activity, null) }
        options(activity, scene)
    }

    /** The settings of the scene in a window of their own, opened from the car on the home screen. */
    fun quick(activity: Activity) {
        val window = Dialog(activity)
        window.requestWindowFeature(Window.FEATURE_NO_TITLE)
        window.setContentView(R.layout.dialog_scene)
        window.window?.setBackgroundDrawableResource(R.drawable.dialog)
        var changed = false
        fun fill() {
            rows(activity, { window.findViewById(it) }) {
                changed = true
                fill()
            }
        }
        fill()
        window.findViewById<View>(R.id.ok).apply {
            background = Accent.shape(activity, Accent.color(activity), 30f)
            setOnClickListener { window.dismiss() }
        }
        // The road is built again only once, when the window closes.
        window.setOnDismissListener { if (changed && !activity.isFinishing) activity.recreate() }
        window.show()
        val screen = activity.resources.displayMetrics
        window.window?.setLayout(minOf(screen.widthPixels * 0.9f, 520 * screen.density).toInt(), -2)
    }

    private fun status(activity: Activity, id: Int, selected: Boolean, other: Int) {
        activity.findViewById<TextView>(id).apply {
            setText(if (selected) R.string.theme_selected else other)
            setTextColor(if (selected) Accent.color(activity) else activity.getColor(R.color.muted))
        }
    }

    private fun paid(activity: Activity, item: License.Item, selected: Boolean, card: Int, label: Int, button: Int) {
        val unlocked = License.unlocked(activity, item)
        status(activity, label, selected, if (unlocked) R.string.theme_unlocked else R.string.theme_locked)
        val donate = activity.findViewById<View>(button)
        donate.visibility = if (unlocked) View.GONE else View.VISIBLE
        donate.background = Accent.shape(activity, Accent.color(activity), 22f)
        donate.setOnClickListener { unlock(activity, item) }
        activity.findViewById<View>(card).setOnClickListener {
            if (unlocked) pick(activity, item) else unlock(activity, item)
        }
    }

    /** What the scene theme can be changed to. */
    private fun options(activity: Activity, shown: Boolean) {
        // On landscape the column keeps its place, so the three cards do not change size.
        val wide = activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        activity.findViewById<View>(R.id.scene_options).visibility =
            if (shown) View.VISIBLE else if (wide) View.INVISIBLE else View.GONE
        if (shown) rows(activity, { activity.findViewById(it) }) { show(activity) }
    }

    /** Fills the six rows found by [find]; [changed] is called after a choice. */
    private fun rows(activity: Activity, find: (Int) -> TextView, changed: () -> Unit) {
        fun row(id: Int, label: Int, value: String, action: () -> Unit) {
            find(id).apply {
                text = activity.getString(label) + "  ·  " + value
                background = Accent.shape(activity, activity.getColor(R.color.card_fill), 14f, activity.getColor(R.color.line_card), 1f)
                setOnClickListener { action() }
            }
        }
        fun choose(label: Int, key: String, names: List<Int>) {
            ListDialog.show(activity, label, names.map { activity.getString(it) }) {
                Look.prefs(activity).edit().putInt(key, it).apply()
                changed()
            }
        }
        val times = listOf(R.string.time_auto, R.string.time_day, R.string.time_dusk, R.string.time_night)
        row(R.id.scene_place, R.string.scene_place, activity.getString(Scene.place(activity).name)) {
            choose(R.string.scene_place, Scene.PLACE, Scene.PLACES.map { it.name })
        }
        row(R.id.scene_car, R.string.scene_car, Scene.car(activity).name(activity)) {
            // The choice is stored as a place in CARS, so newer cars are added at its end and sorted here.
            val kinds = listOf(R.string.car_hatch, R.string.car_sedan, R.string.car_suv)
            val order = Scene.CARS.indices.sortedWith(compareBy({ kinds.indexOf(Scene.CARS[it].kind) }, { Scene.CARS[it].number }))
            ListDialog.show(activity, R.string.scene_car, order.map { Scene.CARS[it].name(activity) }) {
                Look.prefs(activity).edit().putInt(Scene.CAR, order[it]).apply()
                changed()
            }
        }
        row(R.id.scene_color, R.string.scene_color, activity.getString(Scene.paint(activity).name)) {
            choose(R.string.scene_color, Scene.COLOR, Scene.PAINTS.map { it.name })
        }
        row(R.id.scene_time, R.string.scene_time, activity.getString(times[Scene.timeChoice(activity)])) {
            choose(R.string.scene_time, Scene.TIME, times)
        }
        val skies = listOf(R.string.auto, R.string.off, R.string.w_cloudy, R.string.w_rain, R.string.w_snow, R.string.w_fog)
        row(R.id.scene_weather, R.string.scene_weather, activity.getString(skies[Scene.weatherChoice(activity)])) {
            choose(R.string.scene_weather, Scene.WEATHER, skies)
        }
        row(R.id.scene_plate, R.string.scene_plate, Scene.plate(activity).ifEmpty { "—" }) { askPlate(activity, changed) }
    }

    private fun askPlate(activity: Activity, changed: () -> Unit) {
        val input = EditText(activity).apply {
            isSingleLine = true
            filters = arrayOf(InputFilter.LengthFilter(12), InputFilter.AllCaps())
            setText(Scene.plate(activity))
            selectAll()
        }
        AlertDialog.Builder(activity)
            .setTitle(R.string.scene_plate)
            .setView(input)
            .setPositiveButton(R.string.save) { _, _ ->
                Look.prefs(activity).edit().putString(Scene.PLATE, input.text.toString().trim()).apply()
                changed()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun card(activity: Activity, id: Int, selected: Boolean) {
        activity.findViewById<LinearLayout>(id).background = Accent.shape(
            activity, activity.getColor(R.color.card_fill), 20f,
            if (selected) Accent.color(activity) else activity.getColor(R.color.line_card), if (selected) 2.5f else 1f
        )
    }

    /** Null is the classic look; only one look is on at a time. */
    private fun pick(activity: Activity, item: License.Item?) {
        Theme3D.choose(activity, item === License.THREE)
        Scene.choose(activity, item === License.SCENE)
        show(activity)
    }

    private fun unlock(activity: Activity, item: License.Item) {
        val window = Dialog(activity)
        window.requestWindowFeature(Window.FEATURE_NO_TITLE)
        window.setContentView(R.layout.dialog_unlock)
        window.findViewById<TextView>(R.id.unlock_title)
            .setText(if (item === License.SCENE) R.string.unlock_title_scene else R.string.unlock_title)
        window.window?.setBackgroundDrawableResource(R.drawable.dialog)
        val code = License.code(activity)
        window.findViewById<TextView>(R.id.unlock_code).apply {
            text = code
            setOnClickListener {
                (activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                    .setPrimaryClip(ClipData.newPlainText("OllO", code))
                Toast.makeText(activity, R.string.copied, Toast.LENGTH_SHORT).show()
            }
        }
        val input = window.findViewById<EditText>(R.id.unlock_key)
        window.findViewById<View>(R.id.unlock_open).apply {
            background = Accent.shape(activity, Accent.color(activity), 22f)
            setOnClickListener { use(activity, input.text.toString()) }
        }
        window.findViewById<View>(R.id.unlock_file).setOnClickListener {
            try {
                activity.startActivityForResult(
                    Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), PICK_KEY
                )
            } catch (e: Exception) {
                Toast.makeText(activity, R.string.not_found, Toast.LENGTH_SHORT).show()
            }
        }
        dialog = window
        window.setOnDismissListener { dialog = null }
        window.show()
    }

    /** A key kept in a small file, for head units where typing it is a chore. */
    fun picked(activity: Activity, uri: Uri) {
        val text = try {
            activity.contentResolver.openInputStream(uri)?.use {
                val buffer = ByteArray(512)
                val length = it.read(buffer)
                String(buffer, 0, length.coerceAtLeast(0))
            }
        } catch (e: Exception) {
            null
        }
        use(activity, text.orEmpty())
    }

    private fun use(activity: Activity, key: String) {
        val item = License.unlock(activity, key)
        if (item == null) {
            Toast.makeText(activity, R.string.unlock_bad, Toast.LENGTH_LONG).show()
            return
        }
        dialog?.dismiss()
        Toast.makeText(activity, R.string.unlock_done, Toast.LENGTH_LONG).show()
        pick(activity, item)
    }
}
