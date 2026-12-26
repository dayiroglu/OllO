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
class MusicPage(private val activity: Activity, private val recolor: () -> Unit) {
    private val audio = activity.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val sessions = activity.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private val play = activity.findViewById<ImageButton>(R.id.music_play)
    private val title = activity.findViewById<TextView>(R.id.song_title)
    private val artist = activity.findViewById<TextView>(R.id.song_artist)
    private val disc = activity.findViewById<DiscView>(R.id.disc)
    private val dial = activity.findViewById<DiscView?>(R.id.dial)
    private var allowed = false
    private var colored: android.graphics.Bitmap? = null

    private val tick = object : Runnable {
        override fun run() {
            update()
            play.postDelayed(this, 1000)
        }
    }

    init {
        activity.findViewById<View>(R.id.music_middle).setOnClickListener { choosePlayer() }
        activity.findViewById<View>(R.id.music_prev).setOnClickListener { key(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
        play.setOnClickListener {
            // With nothing to control yet, open the player the driver picked.
            val chosen = chosenPlayer()
            if (controller() == null && !audio.isMusicActive && chosen != null) launch(chosen)
            else key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        }
        activity.findViewById<View>(R.id.music_next).setOnClickListener { key(KeyEvent.KEYCODE_MEDIA_NEXT) }
        activity.findViewById<View>(R.id.song).setOnClickListener {
            if (allowed) {
                choosePlayer()
            } else {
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
        disc.playing = false
        dial?.playing = false
    }

    private fun prefs() = activity.getSharedPreferences(SettingsActivity.PREFS, Context.MODE_PRIVATE)

    private fun chosenPlayer() = prefs().getString("player", null)

    private fun launch(app: String) {
        activity.packageManager.getLaunchIntentForPackage(app)?.let { activity.startActivity(it) }
    }

    /** Offers the installed music apps, or every app if [all]. */
    private fun choosePlayer(all: Boolean = false) {
        val manager = activity.packageManager
        val players = manager.queryIntentServices(Intent("android.media.browse.MediaBrowserService"), 0)
            .map { it.serviceInfo.packageName } +
            manager.queryIntentActivities(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC), 0
            ).map { it.activityInfo.packageName }
        val apps = manager
            .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName to it.loadLabel(manager).toString() }
            .filter { it.first != activity.packageName && (all || it.first in players) }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }
        if (apps.isEmpty() && !all) return choosePlayer(true)
        val names = apps.map { it.second } +
            if (all) emptyList() else listOf(activity.getString(R.string.btn_apps))
        ListDialog.show(activity, R.string.choose_app, names) {
            if (it == apps.size) {
                choosePlayer(true)
            } else {
                prefs().edit().putString("player", apps[it].first).apply()
                launch(apps[it].first)
            }
        }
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
            ?: song?.let { Covers.find(activity, it, data.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()) }
        disc.art?.let { art ->
            if (art !== colored) {
                colored = art
                if (Accent.fromArt(activity, art)) recolor()
            }
        }
        val playing = controller?.playbackState?.state == PlaybackState.STATE_PLAYING || audio.isMusicActive
        play.setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
        if (disc.playing != playing) {
            disc.playing = playing
            dial?.playing = playing
        }
    }
}
