package com.dayiroglu.ollo

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.widget.ImageButton
import android.widget.TextView

/** Controls whatever music app is playing. */
class MusicPage(private val activity: Activity) {
    private val audio = activity.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val sessions = activity.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private val play = activity.findViewById<ImageButton>(R.id.music_play)
    private val title = activity.findViewById<TextView>(R.id.song_title)
    private val artist = activity.findViewById<TextView>(R.id.song_artist)
    private val disc = activity.findViewById<DiscView>(R.id.disc)
    private var allowed = false

    private val tick = object : Runnable {
        override fun run() {
            update()
            play.postDelayed(this, 1000)
        }
    }

    init {
        activity.findViewById<View>(R.id.music_prev).setOnClickListener { key(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
        play.setOnClickListener { key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
        activity.findViewById<View>(R.id.music_next).setOnClickListener { key(KeyEvent.KEYCODE_MEDIA_NEXT) }
        activity.findViewById<View>(R.id.song).setOnClickListener {
            if (!allowed) {
                try {
                    activity.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                } catch (e: Exception) {
                    // Some head units do not ship this settings screen.
                }
            }
        }
    }

    fun start() {
        play.removeCallbacks(tick)
        tick.run()
    }

    fun stop() {
        play.removeCallbacks(tick)
    }

    private fun key(code: Int) {
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        play.postDelayed({ update() }, 300)
    }

    private fun controller(): MediaController? = try {
        val list = sessions.getActiveSessions(ComponentName(activity, MediaAccessService::class.java))
        allowed = true
        list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: list.firstOrNull()
    } catch (e: SecurityException) {
        allowed = false
        null
    }

    private fun update() {
        val controller = controller()
        val data = controller?.metadata
        val song = data?.getString(MediaMetadata.METADATA_KEY_TITLE)
        title.text = song ?: activity.getString(R.string.nothing_playing)
        artist.text = when {
            !allowed -> activity.getString(R.string.allow_media)
            song != null -> data.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: ""
            else -> activity.getString(R.string.music_sources)
        }
        disc.art = data?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: data?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        val playing = controller?.playbackState?.state == PlaybackState.STATE_PLAYING || audio.isMusicActive
        play.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
    }
}
