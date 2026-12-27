package com.dayiroglu.ollo

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.PowerManager
import org.json.JSONArray
import org.json.JSONObject

data class Station(
    val name: String,
    val url: String,
    val frequency: String = "",
    val place: String = "",
    val tags: String = ""
)

/** Lives as long as the app process, so the radio keeps playing while other screens are open. */
object RadioPlayer {
    enum class State { STOPPED, CONNECTING, PLAYING, ERROR }

    var state = State.STOPPED
        private set
    var station: Station? = null
        private set
    var onChange: () -> Unit = {}

    /** True while the radio, not a music app, is what the driver listened to last. */
    var last = false

    val on get() = state == State.PLAYING || state == State.CONNECTING

    /** The favourite before (-1) or after (1) the current one. */
    fun step(context: Context, direction: Int) {
        val stations = favorites(context)
        if (stations.isEmpty()) return
        val current = stations.indexOfFirst { it.url == station?.url }
        val next = if (current < 0) 0 else Math.floorMod(current + direction, stations.size)
        play(context, stations[next])
    }
    private var player: MediaPlayer? = null
    private var audio: AudioManager? = null
    private var app: Context? = null

    private fun service(on: Boolean) {
        val context = app ?: return
        val intent = Intent(context, RadioService::class.java)
        try {
            if (on) context.startService(intent) else context.stopService(intent)
        } catch (e: Exception) {
            // The radio still plays while OllO is on screen.
        }
    }

    private val focus = AudioManager.OnAudioFocusChangeListener {
        if (it == AudioManager.AUDIOFOCUS_LOSS || it == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) stop()
    }

    @Suppress("DEPRECATION")
    fun play(context: Context, target: Station) {
        release()
        app = context.applicationContext
        service(true)
        station = target
        last = true
        audio = (context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager).also {
            it.requestAudioFocus(focus, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
        }
        state = State.CONNECTING
        try {
            player = MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
                setWakeMode(context.applicationContext, PowerManager.PARTIAL_WAKE_LOCK)
                setDataSource(target.url)
                setOnPreparedListener {
                    try {
                        it.start()
                        change(State.PLAYING)
                    } catch (e: Exception) {
                        change(State.ERROR)
                    }
                }
                setOnErrorListener { _, _, _ ->
                    change(State.ERROR)
                    true
                }
                prepareAsync()
            }
        } catch (e: Exception) {
            state = State.ERROR
        }
        if (state == State.ERROR) service(false)
        onChange()
    }

    fun stop() {
        release()
        change(State.STOPPED)
    }

    private fun change(new: State) {
        state = new
        if (new == State.STOPPED || new == State.ERROR) service(false)
        onChange()
    }

    @Suppress("DEPRECATION")
    private fun release() {
        player?.release()
        player = null
        audio?.abandonAudioFocus(focus)
    }

    /** Updates the details of the station that is on, without restarting it. */
    fun replace(target: Station) {
        if (station?.url == target.url) station = target
        onChange()
    }

    fun favorites(context: Context): List<Station> {
        val array = JSONArray(context.getSharedPreferences("radio", Context.MODE_PRIVATE).getString("favorites", "[]"))
        return (0 until array.length()).map {
            val item = array.getJSONObject(it)
            Station(
                item.getString("name"), item.getString("url"), item.optString("frequency"),
                item.optString("place"), item.optString("tags")
            )
        }
    }

    fun save(context: Context, stations: List<Station>) {
        val array = JSONArray()
        stations.forEach { array.put(
                JSONObject().put("name", it.name).put("url", it.url).put("frequency", it.frequency)
                    .put("place", it.place).put("tags", it.tags)
            ) }
        context.getSharedPreferences("radio", Context.MODE_PRIVATE).edit().putString("favorites", array.toString()).apply()
    }
}
