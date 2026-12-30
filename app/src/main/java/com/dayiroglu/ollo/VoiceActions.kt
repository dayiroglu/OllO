package com.dayiroglu.ollo

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** What OllO answers or does for the commands beyond its cards and sound. */
class VoiceActions(private val activity: Activity, private val fuel: () -> FuelPage) {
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
        val ask = VoiceMore.parse(spoken, language)
        // "Go to the map" or "call radio" name a part of OllO, not a place or a person.
        val own = ask != null && ask.value.isNotEmpty() && ask.value.split(' ').size <= 2 &&
            VoiceParser.parse(ask.value, language, emptyList(), false) != null
        return (if (ask != null && !own) run(ask) else null) ?: app(spoken, language)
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
            val direct = activity.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
            launch(Intent(if (direct) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))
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
