package com.dayiroglu.ollo

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.PowerManager
import org.json.JSONArray
import org.json.JSONObject

data class Station(val name: String, val url: String)

/** Lives as long as the app process, so the radio keeps playing while other screens are open. */
object RadioPlayer {
    enum class State { STOPPED, CONNECTING, PLAYING, ERROR }

    var state = State.STOPPED
        private set
    var station: Station? = null
        private set
    var onChange: () -> Unit = {}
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

    fun favorites(context: Context): List<Station> {
        val array = JSONArray(context.getSharedPreferences("radio", Context.MODE_PRIVATE).getString("favorites", "[]"))
        return (0 until array.length()).map {
            val item = array.getJSONObject(it)
            Station(item.getString("name"), item.getString("url"))
        }
    }

    fun save(context: Context, stations: List<Station>) {
        val array = JSONArray()
        stations.forEach { array.put(JSONObject().put("name", it.name).put("url", it.url)) }
        context.getSharedPreferences("radio", Context.MODE_PRIVATE).edit().putString("favorites", array.toString()).apply()
    }
}
