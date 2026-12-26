package com.dayiroglu.ollo

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.media.AudioManager
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.text.format.DateFormat
import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.util.Date

/** Recent calls, favourites and a keypad. */
class PhonePage(private val activity: Activity) {
    private class Call(val name: String, val number: String, val type: Int, val date: Long)

    private val store = activity.getSharedPreferences("phone", Context.MODE_PRIVATE)
    private val audio = activity.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val list = activity.findViewById<LinearLayout>(R.id.calls)
    private val caller = activity.findViewById<CallerView>(R.id.caller)
    private val name = activity.findViewById<TextView>(R.id.caller_name)
    private val number = activity.findViewById<TextView>(R.id.caller_number)
    private var selected: String? = null
    private var selectedName: String? = null
    private var typed = ""
    private var showFavorites = false
    private var recent = emptyList<Call>()

    init {
        activity.findViewById<View>(R.id.call).setOnClickListener { call() }
        val car = activity.findViewById<View>(R.id.car_phone)
        car.setOnClickListener { Projection.open(activity, "car_phone") }
        car.setOnLongClickListener {
            Projection.choose(activity, "car_phone") { Projection.open(activity, "car_phone") }
            true
        }
        keys(activity.findViewById(R.id.keypad))
        // Tapping the typed number takes back a digit; holding it clears it.
        number.setOnClickListener {
            if (typed.isNotEmpty()) {
                typed = typed.dropLast(1)
                show()
            } else if (!allowed()) ask()
        }
        number.setOnLongClickListener {
            typed = ""
            show()
            true
        }
        activity.findViewById<View>(R.id.contacts).setOnClickListener { contacts() }
        activity.findViewById<View>(R.id.keyboard).setOnClickListener {
            val pad = activity.findViewById<View>(R.id.keypad)
            pad.visibility = if (pad.visibility == View.VISIBLE) View.INVISIBLE else View.VISIBLE
        }
        activity.findViewById<View>(R.id.favorites).setOnClickListener {
            showFavorites = !showFavorites
            show()
        }
        activity.findViewById<View>(R.id.mute).setOnClickListener {
            try {
                audio.isMicrophoneMute = !audio.isMicrophoneMute
            } catch (e: Exception) {
                // Some head units keep the microphone to themselves.
            }
            show()
        }
    }

    private fun keys(group: ViewGroup) {
        for (i in 0 until group.childCount) {
            val child = group.getChildAt(i)
            val digit = child.tag as? String
            if (digit != null) {
                child.setOnClickListener { type(digit) }
                if (digit == "0") child.setOnLongClickListener {
                    type("+")
                    true
                }
            } else if (child is ViewGroup) keys(child)
        }
    }

    private fun type(digit: String) {
        if (typed.length < 20) typed += digit
        show()
    }

    private fun allowed() =
        activity.checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED

    private fun ask() = activity.requestPermissions(
        arrayOf(Manifest.permission.READ_CALL_LOG, Manifest.permission.CALL_PHONE), 2
    )

    fun load() {
        recent = read()
        show()
    }

    private fun favorites(): Map<String, String> =
        store.getStringSet("favorites", emptySet()).orEmpty()
            .associate { it.substringBefore('\t') to it.substringAfter('\t') }

    private fun toggleFavorite(number: String, name: String) {
        val all = favorites().toMutableMap()
        if (all.remove(number) == null) all[number] = name
        store.edit().putStringSet("favorites", all.map { "${it.key}\t${it.value}" }.toSet()).apply()
        show()
    }

    private fun show() {
        val accent = Accent.color(activity)
        val favorites = favorites()
        val entries = if (showFavorites) {
            favorites.entries.sortedBy { it.value.lowercase() }
                .map { favorite -> Call(favorite.value, favorite.key, 0, 0L) }
        } else recent
        if (selected == null) entries.firstOrNull()?.let {
            selected = it.number
            selectedName = it.name
        }

        val title = activity.findViewById<TextView>(R.id.calls_title)
        title.setText(if (showFavorites) R.string.favorite_calls else R.string.recent_calls)
        title.setTextColor(accent)
        activity.findViewById<ImageView>(R.id.calls_icon).imageTintList = ColorStateList.valueOf(accent)

        list.removeAllViews()
        for (entry in entries) {
            val row = LayoutInflater.from(activity).inflate(R.layout.row_call, list, false)
            val on = typed.isEmpty() && entry.number == selected
            row.findViewById<TextView>(R.id.name).text = entry.name
            row.findViewById<TextView>(R.id.initials).text = initials(entry.name).ifEmpty { "#" }
            row.findViewById<TextView>(R.id.time).text = if (entry.date > 0) short(entry.date) else ""
            val kind = row.findViewById<ImageView>(R.id.kind)
            val (icon, tint) = when {
                entry.number in favorites -> R.drawable.ic_star to accent
                entry.type == CallLog.Calls.MISSED_TYPE -> R.drawable.ic_call_missed to LOW_RED
                entry.type == CallLog.Calls.OUTGOING_TYPE -> R.drawable.ic_call_out to activity.getColor(R.color.muted)
                else -> R.drawable.ic_call_in to GREEN
            }
            kind.setImageResource(icon)
            kind.imageTintList = ColorStateList.valueOf(tint)
            row.background = Accent.row(activity)
            row.isSelected = on
            row.setOnClickListener {
                selected = entry.number
                selectedName = entry.name
                typed = ""
                show()
            }
            // Holding a row adds it to the favourites, or takes it out.
            row.setOnLongClickListener {
                toggleFavorite(entry.number, entry.name)
                true
            }
            list.addView(row)
        }

        val target = typed.ifEmpty { selected.orEmpty() }
        val known = recent.firstOrNull { it.number == target }
        val label = known?.name ?: favorites[target] ?: selectedName.takeIf { typed.isEmpty() }
        val named = label != null && label != target
        caller.letter = if (typed.isNotEmpty()) typed.takeLast(1) else initials(label.orEmpty()).ifEmpty { target.take(1) }
        number.text = when {
            target.isNotEmpty() -> target
            !allowed() -> activity.getString(R.string.allow_calls)
            else -> activity.getString(R.string.no_calls)
        }
        number.textSize = if (target.isEmpty()) 14f else 27f
        name.text = if (target.isEmpty()) "" else
            (if (named) label!! else activity.getString(R.string.unknown_number)) +
                if (known != null) "  •  " + activity.getString(R.string.call_history) else ""
        val last = activity.findViewById<TextView>(R.id.last_call)
        last.text = known?.let { activity.getString(R.string.last_call, long(it.date)) }.orEmpty()
        activity.findViewById<View>(R.id.last_icon).visibility = if (known == null) View.GONE else View.VISIBLE

        activity.findViewById<ImageButton>(R.id.mute).imageTintList =
            ColorStateList.valueOf(if (audio.isMicrophoneMute) LOW_RED else activity.getColor(R.color.text))
    }

    /** Two letters for a name, nothing for a bare number. */
    private fun initials(name: String) = name.split(' ')
        .mapNotNull { word -> word.firstOrNull { it.isLetter() } }
        .take(2).joinToString("").uppercase()

    private fun time(date: Long) = DateFormat.getTimeFormat(activity).format(Date(date))

    private fun yesterday(date: Long) = DateUtils.isToday(date + DateUtils.DAY_IN_MILLIS)

    private fun short(date: Long) = when {
        DateUtils.isToday(date) -> time(date)
        yesterday(date) -> activity.getString(R.string.yesterday)
        else -> DateUtils.formatDateTime(
            activity, date, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_NO_YEAR
        )
    }

    private fun long(date: Long) = when {
        DateUtils.isToday(date) -> activity.getString(R.string.today_label) + ", " + time(date)
        yesterday(date) -> activity.getString(R.string.yesterday) + ", " + time(date)
        else -> short(date) + ", " + time(date)
    }

    private fun read(): List<Call> {
        if (!allowed()) return emptyList()
        val calls = LinkedHashMap<String, Call>()
        try {
            val columns = arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE, CallLog.Calls.DATE)
            activity.contentResolver.query(CallLog.Calls.CONTENT_URI, columns, null, null, CallLog.Calls.DATE + " DESC")
                ?.use {
                    while (calls.size < 20 && it.moveToNext()) {
                        val number = it.getString(0).orEmpty()
                        if (number.isEmpty() || number in calls) continue
                        val name = it.getString(1).orEmpty().ifEmpty { number }
                        calls[number] = Call(name, number, it.getInt(2), it.getLong(3))
                    }
                }
        } catch (e: Exception) {
            // Some head units have no call log at all.
        }
        return calls.values.toList()
    }

    /** The system's own picker, which hands over just the chosen number. */
    private fun contacts() {
        try {
            activity.startActivityForResult(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI), PICK_CONTACT)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(activity, R.string.not_found, Toast.LENGTH_SHORT).show()
        }
    }

    fun picked(uri: Uri) {
        try {
            activity.contentResolver.query(uri, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER), null, null, null)?.use {
                if (it.moveToFirst()) {
                    selectedName = it.getString(0)
                    selected = it.getString(1)
                    typed = ""
                }
            }
        } catch (e: Exception) {
            // The contact could not be read.
        }
        show()
    }

    private fun call() {
        val target = typed.ifEmpty { selected.orEmpty() }.takeIf { it.isNotEmpty() }?.let { Uri.fromParts("tel", it, null) }
        val direct = activity.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        val action = if (target != null && direct) Intent.ACTION_CALL else Intent.ACTION_DIAL
        try {
            activity.startActivity(Intent(action, target))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(activity, R.string.not_found, Toast.LENGTH_SHORT).show()
        } catch (e: SecurityException) {
            Toast.makeText(activity, R.string.not_found, Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        const val PICK_CONTACT = 3
        private const val GREEN = 0xFF2BBC5F.toInt()
    }
}
