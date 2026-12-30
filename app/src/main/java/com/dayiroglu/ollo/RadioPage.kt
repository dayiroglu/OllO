package com.dayiroglu.ollo

import android.app.Activity
import android.app.AlertDialog
import android.content.res.ColorStateList
import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import java.net.URLEncoder

/** Internet radio: favourites, and search in the radio-browser.info directory. */
class RadioPage(private val activity: Activity) {
    private val list = activity.findViewById<ArcListView>(R.id.stations)
    private val name = activity.findViewById<TextView>(R.id.station)
    private val play = activity.findViewById<ImageButton>(R.id.radio_play)
    private val wave = activity.findViewById<WaveView>(R.id.wave)
    private val tuner = activity.findViewById<TunerView>(R.id.tuner)

    init {
        list.large = true
        list.follow = true
        list.onPick = { index ->
            RadioPlayer.listed(activity).getOrNull(index)?.let { RadioPlayer.play(activity, it) }
        }
        list.onHold = { index -> RadioPlayer.listed(activity).getOrNull(index)?.let { menu(it) } }
        // Holding the name in the middle does the same for the station it names.
        name.setOnLongClickListener {
            val station = current()?.let { shown -> RadioPlayer.favorites(activity).firstOrNull { it.url == shown.url } }
            station?.let { menu(it) }
            station != null
        }
        activity.findViewById<View>(R.id.radio_starred).setOnClickListener {
            RadioPlayer.showOnlyStarred(activity, !RadioPlayer.onlyStarred(activity))
            show()
        }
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
    }

    fun start() {
        RadioPlayer.onChange = { show() }
        show()
    }

    fun redraw() = show()

    fun stop() {
        RadioPlayer.onChange = {}
    }

    private fun current() = RadioPlayer.station ?: RadioPlayer.favorites(activity).firstOrNull()

    private fun step(direction: Int) = RadioPlayer.step(activity, direction)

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
        tuner.frequency = frequency

        val active = state == RadioPlayer.State.PLAYING || state == RadioPlayer.State.CONNECTING
        play.setImageResource(if (active) R.drawable.ic_pause else R.drawable.ic_play)
        wave.playing = state == RadioPlayer.State.PLAYING
        wave.invalidate()

        val only = RadioPlayer.onlyStarred(activity)
        activity.findViewById<TextView>(R.id.radio_starred).apply {
            text = "★ " + activity.getString(R.string.favorite_list)
            background = Accent.shape(activity, if (only) accent else Accent.mix(activity, activity.getColor(R.color.well), 0.16f), 999f)
            setTextColor(if (only) -1 else accent)
        }

        val stations = RadioPlayer.listed(activity)
        list.show(
            stations.map { if (it.favorite && !only) "★ " + it.name else it.name },
            stations.indexOfFirst { it.url == station?.url },
            if (only) activity.getString(R.string.radio_no_starred) else "",
            stations.map { saved -> frequency(saved)?.let { "  •  $it MHz" }.orEmpty() }
        )
    }

    private fun text(id: Int, value: String) {
        activity.findViewById<TextView>(id).text = value
    }

    private fun menu(station: Station) {
        val items = listOf(
            activity.getString(if (station.favorite) R.string.radio_unstar else R.string.radio_star),
            activity.getString(R.string.set_frequency), activity.getString(R.string.delete)
        )
        AlertDialog.Builder(activity)
            .setTitle(station.name)
            .setItems(items.toTypedArray()) { _, which ->
                val all = RadioPlayer.favorites(activity)
                when (which) {
                    0 -> {
                        val changed = station.copy(favorite = !station.favorite)
                        RadioPlayer.save(activity, all.map { if (it.url == station.url) changed else it })
                        RadioPlayer.replace(changed)
                        show()
                    }
                    1 -> askFrequency(station)
                    else -> {
                        RadioPlayer.save(activity, all.filter { it.url != station.url })
                        show()
                    }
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
            val saved = RadioPlayer.favorites(activity).firstOrNull { f -> f.url == station.url } ?: station
            if (!saved.favorite) RadioPlayer.showOnlyStarred(activity, false)
            RadioPlayer.play(activity, saved)
            show()
        }
    }

    private companion object {
        val FM = Regex("(?<![\\d.,])(8[7-9]|9\\d|10[0-8])[.,]\\d(?!\\d)")
    }
}
