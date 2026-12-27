package com.dayiroglu.ollo

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent

/** Goes on with the radio or the music when OllO starts, if the driver asked for it. */
object Autoplay {
    const val KEY = "resume_play"
    private const val SOURCE = "last_source"
    private const val STATION = "last_station"
    private var done = false
    private val handler = Handler(Looper.getMainLooper())

    fun radio(context: Context, url: String) =
        Look.prefs(context).edit().putString(SOURCE, "radio").putString(STATION, url).apply()

    fun music(context: Context) {
        if (Look.prefs(context).getString(SOURCE, null) != "music") {
            Look.prefs(context).edit().putString(SOURCE, "music").apply()
        }
    }

    fun local(context: Context) = Look.prefs(context).edit().putString(SOURCE, "local").apply()

    /** Once per start of the app, not each time the home screen is rebuilt. */
    fun start(from: Context) {
        if (done) return
        done = true
        val context = from.applicationContext
        val prefs = Look.prefs(context)
        if (!prefs.getBoolean(KEY, false)) return
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        when (prefs.getString(SOURCE, null)) {
            "radio" -> {
                val url = prefs.getString(STATION, null)
                val station = RadioPlayer.favorites(context).firstOrNull { it.url == url } ?: return
                handler.postDelayed({
                    if (!RadioPlayer.on && !audio.isMusicActive) {
                        RadioPlayer.play(context, station)
                        retry(context, station, 24)
                    }
                }, 3000)
            }
            "local" -> handler.postDelayed({
                if (!audio.isMusicActive) LocalPlayer.restore(context)
            }, 3000)
            "music" -> handler.postDelayed({
                if (!audio.isMusicActive) {
                    audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY))
                    audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY))
                }
            }, 6000)
        }
    }

    /** Right after the ignition there is often no network yet: try again for two minutes. */
    private fun retry(context: Context, station: Station, times: Int) {
        if (times == 0) return
        handler.postDelayed({
            // Stopped or changed by the driver, or already playing: nothing more to do.
            if (RadioPlayer.station?.url == station.url) when (RadioPlayer.state) {
                RadioPlayer.State.ERROR -> {
                    RadioPlayer.play(context, station)
                    retry(context, station, times - 1)
                }
                RadioPlayer.State.CONNECTING -> retry(context, station, times - 1)
                else -> Unit
            }
        }, 5000)
    }
}
