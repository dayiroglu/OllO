package com.dayiroglu.ollo

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.media.audiofx.AudioEffect
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.LayoutInflater
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import java.net.URLEncoder
import java.util.Locale

/** Internet radio: favourites, and search in the radio-browser.info directory. */
class RadioPage(private val activity: Activity) {
    private val list = activity.findViewById<LinearLayout>(R.id.stations)
    private val name = activity.findViewById<TextView>(R.id.station)
    private val play = activity.findViewById<ImageButton>(R.id.radio_play)
    private val wave = activity.findViewById<WaveView>(R.id.wave)
    private val tuner = activity.findViewById<TunerView>(R.id.tuner)
    private val scroll = activity.findViewById<ScrollView>(R.id.station_scroll)
    private var shown: String? = null

    init {
        activity.findViewById<View>(R.id.add_radio).setOnClickListener { askName() }
        activity.findViewById<View>(R.id.radio_prev).setOnClickListener { step(-1) }
        activity.findViewById<View>(R.id.radio_next).setOnClickListener { step(1) }
        play.setOnClickListener {
            val state = RadioPlayer.state
            val station = current()
            when {
                state == RadioPlayer.State.PLAYING || state == RadioPlayer.State.CONNECTING -> RadioPlayer.stop()
                station != null -> RadioPlayer.play(activity, station)
                else -> askName()
            }
        }
        tuner.setOnClickListener { current()?.let { askFrequency(it) } }
        // The head unit's own FM/AM tuner is a vendor app; the driver picks it once.
        val fm = activity.findViewById<View>(R.id.tool_fm)
        fm.setOnClickListener { Projection.open(activity, "fm_radio") }
        fm.setOnLongClickListener {
            Projection.choose(activity, "fm_radio") { Projection.open(activity, "fm_radio") }
            true
        }
        activity.findViewById<View>(R.id.tool_rds).setOnClickListener {
            Look.prefs(activity).edit().putBoolean(RDS, !rds()).apply()
            show()
        }
        activity.findViewById<View>(R.id.tool_news).setOnClickListener {
            search("tag=news&countrycode=" + Locale.getDefault().country)
        }
        activity.findViewById<View>(R.id.tool_sound).setOnClickListener {
            try {
                activity.startActivityForResult(Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL), 4)
            } catch (e: Exception) {
                Toast.makeText(activity, R.string.not_found, Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun start() {
        RadioPlayer.onChange = { show() }
        show()
    }

    fun redraw() = show()

    fun stop() {
        RadioPlayer.onChange = {}
    }

    private fun rds() = Look.prefs(activity).getBoolean(RDS, true)

    private fun current() = RadioPlayer.station ?: RadioPlayer.favorites(activity).firstOrNull()

    private fun step(direction: Int) {
        val stations = RadioPlayer.favorites(activity)
        if (stations.isEmpty()) return
        val current = stations.indexOfFirst { it.url == RadioPlayer.station?.url }
        val next = if (current < 0) 0 else Math.floorMod(current + direction, stations.size)
        RadioPlayer.play(activity, stations[next])
    }

    /** Internet stations rarely say their FM frequency, but many have it in the name. */
    private fun frequency(station: Station): String? =
        station.frequency.ifEmpty { null }
            ?: FM.find(station.name)?.value?.replace(',', '.')

    private fun show() {
        val state = RadioPlayer.state
        val station = current()
        val accent = Accent.color(activity)
        name.text = station?.name ?: activity.getString(R.string.pick_radio)

        val frequency = station?.let { frequency(it) }
        val band = if (frequency != null) "FM $frequency MHz" else if (station != null) "Internet" else ""
        text(R.id.station_info, listOf(band, station?.place.orEmpty()).filter { it.isNotEmpty() }.joinToString("  •  "))
        val info = activity.findViewById<ImageView>(R.id.info_icon)
        info.imageTintList = ColorStateList.valueOf(accent)
        info.visibility = if (station == null) View.GONE else View.VISIBLE
        text(R.id.station_live, when {
            station == null -> ""
            state == RadioPlayer.State.CONNECTING -> activity.getString(R.string.connecting)
            state == RadioPlayer.State.ERROR -> activity.getString(R.string.play_error)
            else -> activity.getString(R.string.live)
        })
        text(R.id.station_tags, station?.tags.orEmpty())
        val details = if (rds()) View.VISIBLE else View.INVISIBLE
        activity.findViewById<View>(R.id.station_tags).visibility = details
        tuner.frequency = frequency

        val active = state == RadioPlayer.State.PLAYING || state == RadioPlayer.State.CONNECTING
        play.setImageResource(if (active) R.drawable.ic_pause else R.drawable.ic_play)
        wave.playing = state == RadioPlayer.State.PLAYING
        wave.invalidate()

        list.removeAllViews()
        RadioPlayer.favorites(activity).forEach { favorite ->
            val row = LayoutInflater.from(activity).inflate(R.layout.row_station, list, false)
            val selected = favorite.url == station?.url
            val letter = row.findViewById<TextView>(R.id.letter)
            letter.text = favorite.name.take(1).uppercase()
            if (selected) letter.background = Accent.shape(activity, accent, 99f)
            val label = SpannableStringBuilder(favorite.name)
            frequency(favorite)?.let {
                val from = label.length
                label.append("  •  $it MHz")
                label.setSpan(ForegroundColorSpan(activity.getColor(R.color.muted)), from, label.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            row.findViewById<TextView>(R.id.name).text = label
            row.background = Accent.row(activity)
            row.isSelected = selected
            row.setOnClickListener { RadioPlayer.play(activity, favorite) }
            row.setOnLongClickListener {
                menu(favorite)
                true
            }
            list.addView(row)
        }
        if (station?.url != shown) {
            shown = station?.url
            reveal()
        }
    }

    /** A station that moved past the edge of the list comes to the top of it. */
    private fun reveal() {
        list.post {
            val row = (0 until list.childCount).map { list.getChildAt(it) }.firstOrNull { it.isSelected } ?: return@post
            if (row.top >= scroll.scrollY && row.bottom <= scroll.scrollY + scroll.height) return@post
            // Room below the last rows, so any of them can reach the top.
            list.setPadding(0, 0, 0, (scroll.height - row.height).coerceAtLeast(0))
            list.post { scroll.smoothScrollTo(0, row.top) }
        }
    }

    private fun text(id: Int, value: String) {
        activity.findViewById<TextView>(id).text = value
    }

    private fun menu(station: Station) {
        val items = listOf(activity.getString(R.string.set_frequency), activity.getString(R.string.delete))
        AlertDialog.Builder(activity)
            .setTitle(station.name)
            .setItems(items.toTypedArray()) { _, which ->
                if (which == 0) askFrequency(station) else {
                    RadioPlayer.save(activity, RadioPlayer.favorites(activity).filter { it.url != station.url })
                    show()
                }
            }
            .show()
    }

    private fun askFrequency(station: Station) {
        val input = EditText(activity).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            isSingleLine = true
            hint = "MHz"
            setText(frequency(station).orEmpty())
        }
        AlertDialog.Builder(activity)
            .setTitle(R.string.set_frequency)
            .setView(input)
            .setPositiveButton(R.string.save) { _, _ ->
                val changed = station.copy(frequency = input.text.toString().trim().replace(',', '.'))
                RadioPlayer.save(activity, RadioPlayer.favorites(activity).map { if (it.url == station.url) changed else it })
                RadioPlayer.replace(changed)
                show()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun askName() {
        val input = EditText(activity).apply {
            setHint(R.string.radio_name)
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        }
        fun go() {
            val query = input.text.toString().trim()
            if (query.isNotEmpty()) search("name=" + URLEncoder.encode(query, "UTF-8"))
        }
        val dialog = AlertDialog.Builder(activity)
            .setTitle(R.string.radio_name)
            .setView(input)
            .setPositiveButton(R.string.search) { _, _ -> go() }
            .setNegativeButton(R.string.cancel, null)
            .create()
        input.setOnEditorActionListener { _, _, _ ->
            dialog.dismiss()
            go()
            true
        }
        dialog.show()
    }

    private fun search(query: String) {
        val context = activity.applicationContext
        Thread {
            val path = "/json/stations/search?limit=40&hidebroken=true&order=clickcount&reverse=true&$query"
            var found: List<Pair<String, Station>>? = null
            for (server in listOf("de1", "de2", "fi1")) {
                try {
                    val array = JSONArray(Http.get(context, "https://$server.api.radio-browser.info$path"))
                    found = (0 until array.length()).map {
                        val item = array.getJSONObject(it)
                        val country = item.optString("countrycode")
                        val station = Station(
                            item.getString("name").trim(),
                            item.getString("url_resolved"),
                            place = item.optString("state").ifEmpty { country },
                            tags = item.optString("tags").split(',').filter { t -> t.isNotBlank() }.take(3).joinToString(" · ")
                        )
                        val info = listOf(country, item.optString("codec")).filter { t -> t.isNotEmpty() }
                        "${station.name}  ·  ${info.joinToString(" ")}" to station
                    }.filter { it.second.url.isNotEmpty() }
                    break
                } catch (e: Exception) {
                    // Try the next mirror.
                }
            }
            activity.runOnUiThread { results(found) }
        }.start()
    }

    private fun results(found: List<Pair<String, Station>>?) {
        if (activity.isDestroyed || activity.isFinishing) return
        if (found.isNullOrEmpty()) {
            val message = if (found == null) R.string.net_error else R.string.no_result
            Toast.makeText(activity, message, Toast.LENGTH_SHORT).show()
            return
        }
        ListDialog.show(activity, R.string.pick_radio, found.map { it.first }) {
            val station = found[it].second
            val favorites = RadioPlayer.favorites(activity)
            if (favorites.none { f -> f.url == station.url }) RadioPlayer.save(activity, favorites + station)
            RadioPlayer.play(activity, station)
            show()
        }
    }

    private companion object {
        const val RDS = "radio_rds"
        val FM = Regex("(?<![\\d.,])(8[7-9]|9\\d|10[0-8])[.,]\\d(?!\\d)")
    }
}
