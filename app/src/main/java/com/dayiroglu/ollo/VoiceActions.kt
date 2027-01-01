package com.dayiroglu.ollo

import android.Manifest
import android.app.Activity
import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.MediaStore
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** What OllO answers or does for the commands beyond its cards and sound. */
class VoiceActions(
    private val activity: Activity,
    private val fuel: () -> FuelPage,
    /** Opens an address in OllO's own browser. */
    private val web: (String) -> Unit
) {
    private fun text(id: Int, vararg values: Any) = activity.getString(id, *values)

    private fun answer(value: String) = VoiceDialog.Outcome(value, answer = true) {}

    private fun launch(intent: Intent) {
        try {
            activity.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(activity, R.string.not_found, Toast.LENGTH_SHORT).show()
        } catch (e: SecurityException) {
            Toast.makeText(activity, R.string.not_found, Toast.LENGTH_SHORT).show()
        }
    }

    fun understand(spoken: String, language: String): VoiceDialog.Outcome? {
        VoiceChange.youtube(spoken, language)?.let { wanted ->
            return VoiceDialog.Outcome("YouTube  ·  $wanted", hold = 1200) {
                if (RadioPlayer.on) RadioPlayer.stop()
                web("https://m.youtube.com/results?search_query=" + Uri.encode(wanted))
            }
        }
        // Before the changes: "scene settings" must not switch the theme.
        VoiceChange.settingsPage(spoken, language)?.let { return settings(it) }
        VoiceChange.parse(spoken, language)?.let { return change(it) }
        val ask = VoiceMore.parse(spoken, language)
        // "Go to the map" or "call radio" name a part of OllO, not a place or a person.
        val own = ask != null && ask.value.isNotEmpty() && ask.value.split(' ').size <= 2 &&
            VoiceParser.parse(ask.value, language, emptyList(), false) != null
        return (if (ask != null && !own) run(ask) else null)
            ?: song(spoken, language, sure = true) ?: app(spoken, language) ?: song(spoken, language, sure = false)
    }

    private fun settings(page: Int): VoiceDialog.Outcome {
        val tabs = listOf(R.id.tab_look, R.id.tab_dock, R.id.tab_music, R.id.tab_vehicle, R.id.tab_obd, R.id.tab_about)
        return VoiceDialog.Outcome(text(R.string.btn_settings)) {
            launch(Intent(activity, SettingsActivity::class.java).putExtra(SettingsActivity.PAGE, tabs[page]))
        }
    }

    private fun change(change: VoiceChange.Change): VoiceDialog.Outcome {
        val prefs = Look.prefs(activity)
        fun outcome(words: String, action: () -> Unit) = VoiceDialog.Outcome(words, hold = 1600) {
            action()
            activity.recreate()
        }
        if (change.kind == VoiceChange.Kind.THEME) {
            val item = listOf(null, License.THREE, License.SCENE)[change.value]
            val name = text(listOf(R.string.theme_classic, R.string.theme_three, R.string.theme_scene)[change.value])
            if (item != null && !License.unlocked(activity, item)) return answer(name + ": " + text(R.string.theme_locked))
            return outcome(name) {
                Theme3D.choose(activity, item === License.THREE)
                Scene.choose(activity, item === License.SCENE)
            }
        }
        if (!License.unlocked(activity, License.SCENE)) {
            return answer(text(R.string.theme_scene) + ": " + text(R.string.theme_locked))
        }
        // The change is kept in any theme; the scene's name says where to look for it.
        val elsewhere = if (Scene.chosen(activity)) "" else "\n" + text(R.string.theme_scene)
        fun set(label: Int, value: String, key: String, choice: Int) =
            outcome(text(label) + "  ·  " + value + elsewhere) { prefs.edit().putInt(key, choice).apply() }
        val at = change.value
        return when (change.kind) {
            VoiceChange.Kind.COLOR -> set(R.string.scene_color, text(Scene.PAINTS[at].name), Scene.COLOR, at)
            VoiceChange.Kind.CAR -> {
                val kind = listOf(R.string.car_hatch, R.string.car_sedan, R.string.car_suv)[at]
                val found = Scene.CARS.indexOfFirst { it.kind == kind && it.number == change.number }
                    .takeIf { it >= 0 } ?: Scene.CARS.indexOfFirst { it.kind == kind }
                set(R.string.scene_car, Scene.CARS[found].name(activity), Scene.CAR, found)
            }
            VoiceChange.Kind.WEATHER -> {
                val skies = listOf(R.string.auto, R.string.off, R.string.w_cloudy, R.string.w_rain, R.string.w_snow, R.string.w_fog)
                set(R.string.scene_weather, text(skies[at]), Scene.WEATHER, at)
            }
            VoiceChange.Kind.TIME -> {
                val times = listOf(R.string.time_auto, R.string.time_day, R.string.time_dusk, R.string.time_night)
                set(R.string.scene_time, text(times[at]), Scene.TIME, at)
            }
            else -> set(R.string.scene_place, text(Scene.PLACES[at].name), Scene.PLACE, at)
        }
    }

    /**
     * "Play such a song": a title or a singer among OllO's own songs, else the sentence that
     * names a song is handed to the chosen music app to search. [sure] asks for a clear "play"
     * or "song"; "open" alone may also mean an app.
     */
    private fun song(spoken: String, language: String, sure: Boolean): VoiceDialog.Outcome? {
        val request = VoiceParser.request(spoken, language) ?: return null
        if (sure && !request.clear) return null
        val said = " " + VoiceParser.normalize(spoken, language) + " "
        fun named(name: String): Int {
            val words = VoiceParser.normalize(name.substringBefore('(').substringBefore('['), language)
            return if (words.length >= 3 && said.contains(" $words")) words.length else 0
        }
        val tracks = LocalPlayer.tracks
        val byTitle = tracks.maxByOrNull { named(it.title) }?.takeIf { named(it.title) > 0 }
        val track = byTitle ?: tracks.filter { named(it.artist) > 0 }.randomOrNull()
        if (track != null) {
            return VoiceDialog.Outcome(listOf(track.title, track.artist).filter { it.isNotEmpty() }.joinToString(" · ")) {
                LocalPlayer.play(activity, track)
            }
        }
        if (!request.song || request.words.length < 3) return null
        val player = activity.getSharedPreferences(SettingsActivity.PREFS, Activity.MODE_PRIVATE)
            .getString("player", null) ?: return null
        return VoiceDialog.Outcome("♪  " + request.words) {
            if (RadioPlayer.on) RadioPlayer.stop()
            launch(
                Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).setPackage(player)
                    .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
                    .putExtra(SearchManager.QUERY, request.words)
            )
        }
    }

    private fun run(ask: VoiceMore.Ask): VoiceDialog.Outcome? {
        val locale = Locale.getDefault()
        return when (ask.kind) {
            VoiceMore.Kind.TIME -> answer(DateFormat.getTimeFormat(activity).format(Date()))
            VoiceMore.Kind.DATE -> answer(java.text.SimpleDateFormat("d MMMM yyyy, EEEE", locale).format(Date()))
            VoiceMore.Kind.WEATHER -> answer(Weather.spoken(activity) ?: text(R.string.voice_no_weather))
            VoiceMore.Kind.SPEED -> {
                val speed = activity.findViewById<SpeedGaugeView>(R.id.gauge)?.speed
                answer(if (speed == null) text(R.string.voice_no_speed) else Units.speed(activity, speed.toString()))
            }
            VoiceMore.Kind.TRIP_RESET -> VoiceDialog.Outcome(text(R.string.voice_trip_reset), answer = true) {
                activity.findViewById<SpeedGaugeView>(R.id.gauge)?.resetTrip()
            }
            VoiceMore.Kind.TRIP -> {
                Tracker.rollOver(activity)
                val store = Tracker.store(activity)
                val km = (store.getFloat("meters", 0f) - store.getFloat("trip_from_meters", 0f)) / 1000
                val minutes = (store.getLong("millis", 0L) - store.getLong("trip_from_millis", 0L)) / 60_000
                val distance = String.format(locale, "%.1f %s", Units.trip(activity, km), Units.distance(activity))
                val time = String.format(locale, "%d:%02d", minutes / 60, minutes % 60)
                answer(text(R.string.voice_trip, distance, time))
            }
            VoiceMore.Kind.ODOMETER -> answer(Car.odometer(activity)
                ?.let { text(R.string.odometer) + ": " + String.format(locale, "%,d", it) + " " + Units.care(activity) }
                ?: text(R.string.odometer) + ": " + text(R.string.not_set))
            VoiceMore.Kind.RANGE -> answer(fuel().range()
                ?.let { text(R.string.remaining_range) + " " + Units.trip(activity, it.toFloat()).roundToInt() + " " + Units.distance(activity) }
                ?: text(R.string.voice_no_range))
            VoiceMore.Kind.CARE -> {
                val next = Maintenance.load(activity).sortedBy { it.remaining(activity) }.take(3)
                answer(if (next.isEmpty()) text(R.string.empty)
                    else next.joinToString("\n") { it.title(activity) + ": " + it.left(activity) })
            }
            VoiceMore.Kind.HELP -> answer(text(R.string.voice_help))
            VoiceMore.Kind.WIFI -> VoiceDialog.Outcome(text(R.string.btn_wifi)) { launch(Intent(Settings.ACTION_WIFI_SETTINGS)) }
            VoiceMore.Kind.BLUETOOTH -> VoiceDialog.Outcome(text(R.string.btn_bluetooth)) {
                launch(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            }
            VoiceMore.Kind.NAVIGATE -> VoiceDialog.Outcome(text(R.string.voice_nav, ask.value)) { navigate(ask.value) }
            VoiceMore.Kind.CALL -> call(ask.value)
        }
    }

    /** Hands the place to the chosen navigation app, or to whichever takes it. */
    private fun navigate(place: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(place)))
        val chosen = activity.getSharedPreferences(SettingsActivity.PREFS, Activity.MODE_PRIVATE).getString("nav", null)
        try {
            activity.startActivity(Intent(intent).setPackage(chosen))
        } catch (e: ActivityNotFoundException) {
            launch(intent)
        }
    }

    private fun call(who: String): VoiceDialog.Outcome? {
        if (activity.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            // Granting it opens the microphone again.
            return VoiceDialog.Outcome(text(R.string.voice_contacts)) {
                activity.requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), VoiceDialog.PERMISSION)
            }
        }
        val language = text(R.string.voice_language).substringBefore('-')
        val wanted = VoiceParser.normalize(who, language)
        var best: Pair<String, String>? = null
        var score = 0
        activity.contentResolver.query(Phone.CONTENT_URI, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER), null, null, null)?.use {
            while (it.moveToNext()) {
                val name = it.getString(0) ?: continue
                val number = it.getString(1) ?: continue
                val known = VoiceParser.normalize(name, language)
                val found = when {
                    known == wanted -> 3
                    known.startsWith("$wanted ") -> 2
                    // A word ending may stick to the name: "annemi" for "annem".
                    known.length >= 3 && wanted.startsWith(known) && wanted.length - known.length <= 3 -> 1
                    else -> 0
                }
                if (found > score) {
                    score = found
                    best = name to number
                }
            }
        }
        val (name, number) = best ?: return null
        // Held a little longer: there is time to close it if the wrong person was heard.
        return VoiceDialog.Outcome(text(R.string.voice_call, name) + "\n" + number, hold = 2500) {
            Dialer.call(activity, number)
        }
    }

    /** An installed app called by its name, such as "open YouTube". */
    private fun app(spoken: String, language: String): VoiceDialog.Outcome? {
        val manager = activity.packageManager
        val said = VoiceParser.normalize(spoken, language).replace(" ", "")
        val apps = manager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        var best: Pair<String, String>? = null
        var length = 0
        for (info in apps) {
            if (info.activityInfo.packageName == activity.packageName) continue
            val label = info.loadLabel(manager).toString()
            val words = VoiceParser.normalize(label, language)
            val joined = words.replace(" ", "")
            if (joined.length < 3 || joined.length <= length || !said.contains(joined)) continue
            // "Radio" or "Phone" alone mean OllO's own cards.
            if (' ' !in words && VoiceParser.parse(words, language, emptyList(), false) != null) continue
            length = joined.length
            best = label to info.activityInfo.packageName
        }
        val (label, name) = best ?: return null
        return VoiceDialog.Outcome(label) { manager.getLaunchIntentForPackage(name)?.let { launch(it) } }
    }
}
