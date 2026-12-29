package com.dayiroglu.ollo

import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.SystemClock
import android.view.Gravity
import android.view.KeyEvent
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.xmlpull.v1.XmlPullParser

/**
 * The buttons on the steering wheel. Head units report them as ordinary keys or as a MEDIA_BUTTON broadcast;
 * both arrive here, and the driver can teach which key does what.
 */
object SteeringKeys {
    enum class Action(val label: Int) {
        NEXT(R.string.swc_next), PREVIOUS(R.string.swc_previous), PLAY(R.string.swc_play),
        PAGE_NEXT(R.string.swc_page_next), PAGE_PREVIOUS(R.string.swc_page_previous), VOICE(R.string.swc_voice)
    }

    /** While the settings window is open the keys are only shown and learned. */
    var learning = false
        private set

    private fun store(context: Context) = context.getSharedPreferences("swc", Context.MODE_PRIVATE)

    private fun keyOf(context: Context, action: Action) = store(context).getInt(action.name, 0)

    /** What a key does: the taught action first, else the plain media keys do what they say. */
    fun action(context: Context, code: Int): Action? =
        Action.values().firstOrNull { keyOf(context, it) == code } ?: when (code) {
            KeyEvent.KEYCODE_MEDIA_NEXT -> Action.NEXT
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> Action.PREVIOUS
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE -> Action.PLAY
            else -> null
        }

    fun register(context: Context, receiver: BroadcastReceiver, filter: IntentFilter) {
        // The car's own app sends these, so the receiver has to be open to other apps.
        if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        else context.registerReceiver(receiver, filter)
    }

    @Suppress("DEPRECATION")
    fun key(intent: Intent): KeyEvent? = intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)

    private fun name(context: Context, code: Int) =
        if (code == 0) context.getString(R.string.swc_none)
        else KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_")

    fun show(activity: Activity) {
        fun dp(value: Int) = (value * activity.resources.displayMetrics.density).toInt()
        fun text(size: Float, color: Int) = TextView(activity).apply {
            textSize = size
            setTextColor(activity.getColor(color))
        }
        val box = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(8))
        }
        val last = text(16f, R.color.text).apply { text = activity.getString(R.string.swc_last, "—") }
        box.addView(last)
        box.addView(text(12f, R.color.muted).apply { setText(R.string.swc_help) })

        var waiting: Action? = null
        val rows = mutableMapOf<Action, TextView>()
        fun fill() = rows.forEach { (action, row) ->
            val value = if (waiting == action) activity.getString(R.string.swc_press)
            else name(activity, keyOf(activity, action))
            row.text = activity.getString(action.label) + "   ›   " + value
            row.setTextColor(if (waiting == action) Accent.color(activity) else activity.getColor(R.color.text))
        }
        for (action in Action.values()) {
            val row = text(15f, R.color.text).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), 0, dp(12), 0)
                setBackgroundResource(R.drawable.card)
                setOnClickListener {
                    waiting = action
                    fill()
                }
            }
            rows[action] = row
            box.addView(row, LinearLayout.LayoutParams(-1, dp(44)).apply { topMargin = dp(6) })
        }
        fill()
        val log = StringBuilder()
        val events = text(11f, R.color.muted).apply { setText(R.string.swc_listening) }
        box.addView(events, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })

        fun learn(event: KeyEvent): Boolean {
            val code = event.keyCode
            if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_HOME || code == KeyEvent.KEYCODE_POWER) return false
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                last.text = activity.getString(R.string.swc_last, "${name(activity, code)}  ($code)")
                waiting?.let {
                    store(activity).edit().apply {
                        // One key does one thing.
                        Action.values().filter { other -> keyOf(activity, other) == code }.forEach { other -> remove(other.name) }
                        putInt(it.name, code)
                    }.apply()
                    waiting = null
                    fill()
                }
            }
            return true
        }

        // Some cars announce the wheel with a broadcast of their own; it is listed here to be copied.
        val listener = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                key(intent)?.let { learn(it) }
                val line = StringBuilder(intent.action.orEmpty())
                try {
                    intent.extras?.let { extras ->
                        for (entry in extras.keySet()) {
                            @Suppress("DEPRECATION") val value = extras.get(entry)
                            line.append("  ").append(entry).append('=')
                                .append(if (value is IntArray) value.contentToString() else value.toString())
                        }
                    }
                } catch (e: Exception) {
                    // Another app's own kind of extra cannot be read; the action is enough.
                }
                log.insert(0, "$line\n")
                if (log.length > 1500) log.setLength(1500)
                events.text = log
            }
        }
        var found = emptyList<String>()
        var open = true
        var registered = false
        learning = true
        Thread {
            val actions = actions(activity.applicationContext)
            events.post {
                if (!open) return@post
                found = actions
                val filter = IntentFilter(Intent.ACTION_MEDIA_BUTTON)
                actions.forEach { filter.addAction(it) }
                try {
                    register(activity, listener, filter)
                    registered = true
                    events.text = activity.getString(R.string.swc_listening_to, actions.size)
                } catch (e: Exception) {
                    events.text = e.message
                }
            }
        }.start()

        val dialog = AlertDialog.Builder(activity)
            .setTitle(R.string.swc_title)
            .setView(ScrollView(activity).apply { addView(box) })
            .setPositiveButton(R.string.save, null)
            .setNeutralButton(R.string.swc_copy) { _, _ ->
                val clipboard = activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(
                    ClipData.newPlainText("swc", "${last.text}\nLOG:\n$log\nACTIONS:\n${found.joinToString("\n")}")
                )
                Toast.makeText(activity, R.string.swc_copied, Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.swc_clear) { _, _ -> store(activity).edit().clear().apply() }
            .create()
        dialog.setOnKeyListener { _, _, event -> learn(event) }
        dialog.setOnDismissListener {
            open = false
            learning = false
            if (registered) activity.unregisterReceiver(listener)
        }
        dialog.show()
    }

    /** Broadcasts other apps listen for whose names speak of keys or the wheel. */
    private fun actions(context: Context): List<String> {
        val found = sortedSetOf<String>()
        val wanted = Regex("key|swc|steer|wheel|mcu|button|remote|knob|panel", RegexOption.IGNORE_CASE)
        val android = "http://schemas.android.com/apk/res/android"
        val packages = try {
            context.packageManager.getInstalledPackages(0)
        } catch (e: Exception) {
            emptyList()
        }
        for (info in packages) {
            if (info.packageName == context.packageName) continue
            try {
                val xml = context.createPackageContext(info.packageName, 0).assets
                    .openXmlResourceParser("AndroidManifest.xml")
                var event = xml.next()
                while (event != XmlPullParser.END_DOCUMENT) {
                    if (event == XmlPullParser.START_TAG && xml.name == "action") {
                        val action = xml.getAttributeValue(android, "name")
                        if (action != null && wanted.containsMatchIn(action) && found.size < 400 &&
                            !action.startsWith("android.intent.action.MAIN") && !action.startsWith("android.permission")
                        ) found.add(action)
                    }
                    event = xml.next()
                }
                xml.close()
            } catch (e: Exception) {
                // Some packages cannot be opened.
            }
        }
        return found.toList()
    }
}
