package com.dayiroglu.ollo

import android.app.Activity
import android.app.AlertDialog
import android.view.LayoutInflater
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import java.net.URLEncoder

/** Internet radio: favourites, and search by name in the radio-browser.info directory. */
class RadioPage(private val activity: Activity) {
    private val list = activity.findViewById<LinearLayout>(R.id.stations)
    private val name = activity.findViewById<TextView>(R.id.station)
    private val play = activity.findViewById<ImageButton>(R.id.radio_play)
    private val wave = activity.findViewById<WaveView>(R.id.wave)

    init {
        activity.findViewById<View>(R.id.add_radio).setOnClickListener { askName() }
        activity.findViewById<View>(R.id.radio_prev).setOnClickListener { step(-1) }
        activity.findViewById<View>(R.id.radio_next).setOnClickListener { step(1) }
        play.setOnClickListener {
            val state = RadioPlayer.state
            val station = RadioPlayer.station ?: RadioPlayer.favorites(activity).firstOrNull()
            when {
                state == RadioPlayer.State.PLAYING || state == RadioPlayer.State.CONNECTING -> RadioPlayer.stop()
                station != null -> RadioPlayer.play(activity, station)
                else -> askName()
            }
        }
    }

    fun start() {
        RadioPlayer.onChange = { show() }
        show()
    }

    fun stop() {
        RadioPlayer.onChange = {}
    }

    private fun step(direction: Int) {
        val stations = RadioPlayer.favorites(activity)
        if (stations.isEmpty()) return
        val current = stations.indexOfFirst { it == RadioPlayer.station }
        val next = if (current < 0) 0 else Math.floorMod(current + direction, stations.size)
        RadioPlayer.play(activity, stations[next])
    }

    private fun show() {
        val state = RadioPlayer.state
        name.text = when (state) {
            RadioPlayer.State.CONNECTING -> activity.getString(R.string.connecting)
            RadioPlayer.State.ERROR -> activity.getString(R.string.play_error)
            else -> RadioPlayer.station?.name ?: activity.getString(R.string.pick_radio)
        }
        val active = state == RadioPlayer.State.PLAYING || state == RadioPlayer.State.CONNECTING
        play.setImageResource(if (active) R.drawable.ic_pause else R.drawable.ic_play)
        wave.playing = state == RadioPlayer.State.PLAYING

        list.removeAllViews()
        // The rows follow the curve of the cockpit.
        val curve = intArrayOf(20, 6, 0, 2, 12, 30)
        val density = activity.resources.displayMetrics.density
        RadioPlayer.favorites(activity).forEachIndexed { index, station ->
            val row = LayoutInflater.from(activity).inflate(R.layout.row_station, list, false)
            row.findViewById<TextView>(R.id.letter).text = station.name.take(1).uppercase()
            row.findViewById<TextView>(R.id.name).text = station.name
            row.isSelected = station == RadioPlayer.station
            (row.layoutParams as LinearLayout.LayoutParams).marginStart = (curve[index % curve.size] * density).toInt()
            row.setOnClickListener { RadioPlayer.play(activity, station) }
            row.setOnLongClickListener {
                AlertDialog.Builder(activity)
                    .setTitle(station.name)
                    .setPositiveButton(R.string.delete) { _, _ ->
                        RadioPlayer.save(activity, RadioPlayer.favorites(activity) - station)
                        show()
                    }
                    .setNegativeButton(R.string.cancel, null)
                    .show()
                true
            }
            list.addView(row)
        }
    }

    private fun askName() {
        val input = EditText(activity).apply {
            setHint(R.string.radio_name)
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        }
        val dialog = AlertDialog.Builder(activity)
            .setTitle(R.string.radio_name)
            .setView(input)
            .setPositiveButton(R.string.search) { _, _ -> search(input.text.toString().trim()) }
            .setNegativeButton(R.string.cancel, null)
            .create()
        input.setOnEditorActionListener { _, _, _ ->
            dialog.dismiss()
            search(input.text.toString().trim())
            true
        }
        dialog.show()
    }

    private fun search(query: String) {
        if (query.isEmpty()) return
        val context = activity.applicationContext
        Thread {
            val path = "/json/stations/search?limit=40&hidebroken=true&order=clickcount&reverse=true&name=" +
                URLEncoder.encode(query, "UTF-8")
            var found: List<Pair<String, Station>>? = null
            for (server in listOf("de1", "de2", "fi1")) {
                try {
                    val array = JSONArray(Http.get(context, "https://$server.api.radio-browser.info$path"))
                    found = (0 until array.length()).map {
                        val item = array.getJSONObject(it)
                        val station = Station(item.getString("name").trim(), item.getString("url_resolved"))
                        val info = listOf(item.optString("countrycode"), item.optString("codec")).filter { t -> t.isNotEmpty() }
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
            if (station !in favorites) RadioPlayer.save(activity, favorites + station)
            RadioPlayer.play(activity, station)
            show()
        }
    }
}
