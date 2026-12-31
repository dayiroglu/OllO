package com.dayiroglu.ollo

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.SeekBar
import android.widget.TextView
import java.util.Locale

/**
 * Two cards that a long press switches between: the records, for whatever music app plays,
 * and OllO's own player with the songs on the device and on USB sticks.
 */
class MusicPage(private val activity: Activity, private val recolor: () -> Unit) {
    private val audio = activity.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val sessions = activity.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private val play = activity.findViewById<ImageButton>(R.id.music_play)
    private val title = activity.findViewById<TextView>(R.id.song_title)
    private val artist = activity.findViewById<TextView>(R.id.song_artist)
    private val dial = activity.findViewById<DiscView>(R.id.dial)
    private val disc = activity.findViewById<DiscView>(R.id.disc)
    private val box = activity.findViewById<View>(R.id.music_list)
    private val songs = activity.findViewById<ArcListView>(R.id.songs)
    private val count = activity.findViewById<TextView>(R.id.music_count)
    private val filters = listOf(R.id.filter_all, R.id.filter_usb, R.id.filter_device)
        .map { activity.findViewById<TextView>(it) }
    /** A stick was put in or taken out. */
    private val sticks = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            play.postDelayed({ LocalPlayer.load(activity) }, 2000)
        }
    }
    private var listening = false
    private val homePlay = activity.findViewById<ImageButton>(R.id.home_play)
    private val homeSong = activity.findViewById<TextView>(R.id.home_song)
    private var allowed = false
    private var colored: Bitmap? = null
    private val progress = activity.findViewById<View>(R.id.progress_box)
    private val player = activity.findViewById<TextView>(R.id.player_name)
    private val time = activity.findViewById<TextView>(R.id.song_time)
    private val seek = activity.findViewById<SeekBar>(R.id.song_seek)
    private var dragging = false
    private var duration = 0L

    private val tick = object : Runnable {
        override fun run() {
            update()
            play.postDelayed(this, 1000)
        }
    }

    init {
        seek.setOnTouchListener { view, _ ->
            // Dragging the bar must not turn the cockpit page.
            view.parent.requestDisallowInterceptTouchEvent(true)
            false
        }
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                if (fromUser) showTime(duration * value / bar.max)
            }

            override fun onStartTrackingTouch(bar: SeekBar) {
                dragging = true
            }

            override fun onStopTrackingTouch(bar: SeekBar) {
                dragging = false
                if (LocalPlayer.last) LocalPlayer.seek(duration * bar.progress / bar.max)
                else controller()?.transportControls?.seekTo(duration * bar.progress / bar.max)
                play.postDelayed({ update() }, 300)
            }
        })
        for (id in intArrayOf(R.id.music_middle, R.id.song)) {
            activity.findViewById<View>(id).apply {
                setOnClickListener {
                    // Another app's song can only be read once OllO may see it.
                    if (allowed || LocalPlayer.last) choosePlayer() else try {
                        activity.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    } catch (e: Exception) {
                        choosePlayer()
                    }
                }
            }
        }
        // Anywhere on the card, apart from the buttons and the seek bar.
        val card = (activity.findViewById<View>(R.id.page_music) as ViewGroup).getChildAt(0)
        for (view in listOf(card, disc, dial, box, activity.findViewById(R.id.music_middle), activity.findViewById(R.id.song))) {
            view.setOnLongClickListener {
                switchCard()
                true
            }
        }
        songs.onHold = { switchCard() }
        arrange()
        filters.forEachIndexed { index, pill -> pill.setOnClickListener { LocalPlayer.setFilter(activity, index) } }
        songs.onPick = {
            val list = LocalPlayer.list(activity)
            if (it < list.size) LocalPlayer.play(activity, list[it])
        }
        songs.onNote = {
            if (!LocalPlayer.allowed(activity)) activity.requestPermissions(arrayOf(LocalPlayer.permission()), PERMISSION)
            else LocalPlayer.load(activity)
        }
        activity.findViewById<View>(R.id.music_prev).setOnClickListener { skip(-1, KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
        // The home buttons follow the source in use, radio or music.
        activity.findViewById<View>(R.id.home_prev).setOnClickListener { homeStep(-1, KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
        activity.findViewById<View>(R.id.home_next).setOnClickListener { homeStep(1, KeyEvent.KEYCODE_MEDIA_NEXT) }
        homePlay.setOnClickListener {
            val station = RadioPlayer.station
            if (RadioPlayer.on) RadioPlayer.stop()
            else if (RadioPlayer.last && station != null) RadioPlayer.play(activity, station)
            else play.performClick()
            play.postDelayed({ update() }, 300)
        }
        play.setOnClickListener {
            // With nothing to control yet, start the first song, else the player the driver picked.
            val chosen = chosenPlayer()
            val first = LocalPlayer.list(activity).firstOrNull()
            // The radio makes way for the music; its sound does not count as a music app's.
            val radio = RadioPlayer.on
            if (radio) RadioPlayer.stop()
            val idle = controller() == null && (radio || !audio.isMusicActive)
            if (LocalPlayer.last) LocalPlayer.toggle()
            else if (idle && first != null && (ownCard() || chosen == null)) LocalPlayer.play(activity, first)
            else if (idle && chosen != null) launch(chosen)
            else key(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            this.play.postDelayed({ update() }, 300)
        }
        activity.findViewById<View>(R.id.music_next).setOnClickListener { skip(1, KeyEvent.KEYCODE_MEDIA_NEXT) }
    }

    /** For the voice commands. */
    fun next(direction: Int) =
        skip(direction, if (direction > 0) KeyEvent.KEYCODE_MEDIA_NEXT else KeyEvent.KEYCODE_MEDIA_PREVIOUS)

    fun toggle() {
        play.performClick()
    }

    fun resume() {
        if (LocalPlayer.last) LocalPlayer.resume()
        else if (!audio.isMusicActive) play.performClick()
    }

    fun pause() {
        if (LocalPlayer.playing) LocalPlayer.pause()
        else if (audio.isMusicActive) key(KeyEvent.KEYCODE_MEDIA_PAUSE)
    }

    private fun skip(direction: Int, code: Int) {
        if (LocalPlayer.last) LocalPlayer.step(activity, direction) else key(code)
    }

    private fun ownCard() = prefs().getBoolean(OWN_CARD, false)

    private fun switchCard() {
        prefs().edit().putBoolean(OWN_CARD, !ownCard()).apply()
        // Back on the records, a paused song of OllO makes way for the music app.
        if (!ownCard() && !LocalPlayer.playing) LocalPlayer.leave()
        arrange()
        update()
    }

    /** Shows the parts of the chosen card and puts the middle block where it has room. */
    private fun arrange() {
        val own = ownCard()
        fun shown(view: View, on: Boolean) {
            view.visibility = if (on) View.VISIBLE else View.GONE
        }
        shown(disc, !own)
        shown(box, own)
        shown(count, own)
        fun top(view: View, value: Int) {
            val params = view.layoutParams as ViewGroup.MarginLayoutParams
            params.topMargin = (value * activity.resources.displayMetrics.density).toInt()
            view.layoutParams = params
        }
        val song = activity.findViewById<View>(R.id.song)
        if (activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            top(song, if (own) 60 else 82)
        } else {
            // The records card has the large disc; the list takes the place of the lower half.
            shown(dial, own)
            top(song, if (own) 238 else 350)
            top(progress, if (own) 280 else 398)
            top(activity.findViewById(R.id.music_buttons), if (own) 346 else 476)
        }
    }

    fun start() {
        play.removeCallbacks(tick)
        arrange()
        LocalPlayer.onChange = { update() }
        if (!listening) {
            listening = true
            activity.registerReceiver(sticks, IntentFilter().apply {
                addAction(Intent.ACTION_MEDIA_MOUNTED)
                addAction(Intent.ACTION_MEDIA_SCANNER_FINISHED)
                addAction(Intent.ACTION_MEDIA_UNMOUNTED)
                addDataScheme("file")
            })
        }
        LocalPlayer.load(activity)
        tick.run()
    }

    fun stop() {
        play.removeCallbacks(tick)
        LocalPlayer.onChange = {}
        LocalPlayer.save()
        if (listening) {
            listening = false
            activity.unregisterReceiver(sticks)
        }
        dial.playing = false
        disc.playing = false
    }

    private fun homeStep(direction: Int, code: Int) {
        if (RadioPlayer.on || RadioPlayer.last) {
            RadioPlayer.step(activity, direction)
            play.postDelayed({ update() }, 300)
        } else skip(direction, code)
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
        RadioPlayer.last = false
        LocalPlayer.leave()
        Autoplay.music(activity)
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        play.postDelayed({ update() }, 300)
    }

    private fun controller(): MediaController? = try {
        val list = sessions.getActiveSessions(ComponentName(activity, MediaAccessService::class.java))
        allowed = true
        val others = list.filter { it.packageName != activity.packageName }
        others.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: others.firstOrNull()
    } catch (e: SecurityException) {
        allowed = false
        null
    }

    private fun clock(millis: Long): String {
        val seconds = millis / 1000
        return String.format(Locale.US, "%d:%02d", seconds / 60, seconds % 60)
    }

    private fun showTime(position: Long) {
        time.text = "${clock(position)}  /  ${clock(duration)}"
    }

    private fun showProgress(controller: MediaController?) {
        duration = controller?.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val state = controller?.playbackState
        if (controller == null || state == null || duration <= 0) {
            progress.visibility = View.INVISIBLE
            return
        }
        progress.visibility = View.VISIBLE
        player.text = try {
            val manager = activity.packageManager
            manager.getApplicationLabel(manager.getApplicationInfo(controller.packageName, 0)).toString().uppercase()
        } catch (e: PackageManager.NameNotFoundException) {
            ""
        }
        player.setTextColor(Accent.color(activity))
        seek.isEnabled = state.actions and PlaybackState.ACTION_SEEK_TO != 0L
        if (dragging) return
        var position = state.position
        // Players report the position only now and then; the rest is counted from there.
        if (state.state == PlaybackState.STATE_PLAYING && state.lastPositionUpdateTime > 0) {
            position += ((SystemClock.elapsedRealtime() - state.lastPositionUpdateTime) * state.playbackSpeed).toLong()
        }
        position = position.coerceIn(0L, duration)
        seek.progress = (position * seek.max / duration).toInt()
        showTime(position)
    }

    private fun showList() {
        val list = LocalPlayer.list(activity)
        val filter = LocalPlayer.filter(activity)
        filters.forEachIndexed { index, pill ->
            val on = index == filter
            pill.background = Accent.shape(activity, if (on) Accent.color(activity) else activity.getColor(R.color.raised), 20f)
            pill.setTextColor(activity.getColor(if (on) R.color.background else R.color.muted))
        }
        val empty = activity.getString(when {
            !LocalPlayer.allowed(activity) -> R.string.allow_music
            LocalPlayer.loading -> R.string.loading_songs
            else -> R.string.no_songs
        })
        songs.show(list.map { it.title }, list.indexOfFirst { it.path == LocalPlayer.current?.path }, empty)
        val place = listOf(R.string.filter_all, R.string.filter_usb, R.string.filter_device)[filter]
        count.text = activity.getString(R.string.songs_count, activity.getString(place), list.size)
        count.setTextColor(Accent.color(activity))
    }

    private fun showCover(art: Bitmap?) {
        dial.art = art
        disc.art = art
        if (art != null && art !== colored) {
            colored = art
            if (Accent.fromArt(activity, art)) recolor()
        }
    }

    private fun showHome(playing: Boolean, song: String?) {
        // The radio's sound is not music: the records and their button rest while it plays.
        val music = playing && !RadioPlayer.on
        play.setImageResource(if (music) R.drawable.ic_pause else R.drawable.ic_play)
        homePlay.setImageResource(
            if (RadioPlayer.on || (!RadioPlayer.last && playing)) R.drawable.ic_pause else R.drawable.ic_play
        )
        // What the home buttons control: the radio's song or station, else the music.
        val radio = RadioPlayer.on || RadioPlayer.last
        val now = if (radio) RadioPlayer.title ?: RadioPlayer.station?.name else song
        val card = activity.findViewById<View>(R.id.home_artist) != null
        // The card shows the song and its artist on their own lines.
        homeSong.text = if (card && !radio) title.text else now.orEmpty()
        homeSong.visibility = if (homeSong.text.isNullOrEmpty()) View.INVISIBLE else View.VISIBLE
        if (card) {
            val station = RadioPlayer.station?.name
            val timed = !radio && progress.visibility == View.VISIBLE
            HomeMiddle.song(
                activity,
                if (radio) station?.takeIf { it != now }.orEmpty() else artist.text,
                if (radio) null else dial.art,
                if (timed) seek.progress / seek.max.toFloat() else null,
                if (timed) clock(duration * seek.progress / seek.max) else "",
                if (timed) clock(duration) else ""
            )
        }
        dial.playing = music
        disc.playing = music
    }

    private fun showOwn(track: Track) {
        title.text = track.title
        artist.text = track.artist
        showCover(LocalPlayer.cover ?: Covers.find(activity, track.title, track.artist))
        duration = LocalPlayer.duration
        progress.visibility = if (duration > 0) View.VISIBLE else View.INVISIBLE
        player.text = ""
        seek.isEnabled = true
        if (!dragging && duration > 0) {
            val position = LocalPlayer.position.coerceIn(0L, duration)
            seek.progress = (position * seek.max / duration).toInt()
            showTime(position)
        }
        showHome(LocalPlayer.playing, listOf(track.title, track.artist).filter { it.isNotEmpty() }.joinToString(" · "))
    }

    private fun update() {
        showList()
        val own = LocalPlayer.current
        if (own != null && LocalPlayer.last) {
            // Another app that was started meanwhile takes over.
            val other = controller()?.playbackState?.state == PlaybackState.STATE_PLAYING
            if (!LocalPlayer.playing && other) LocalPlayer.leave() else return showOwn(own)
        }
        val controller = controller()
        val data = controller?.metadata
        val song = data?.getString(MediaMetadata.METADATA_KEY_TITLE)
        title.text = song ?: activity.getString(R.string.nothing_playing)
        artist.text = when {
            !allowed -> activity.getString(R.string.allow_media)
            song != null -> data.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: ""
            else -> activity.getString(R.string.music_sources)
        }
        showCover(data?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: data?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: song?.let { Covers.find(activity, it, data.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty()) })
        showProgress(controller)
        val playing = controller?.playbackState?.state == PlaybackState.STATE_PLAYING || audio.isMusicActive
        // A music app that starts playing takes over the home buttons.
        if (!RadioPlayer.on && controller?.playbackState?.state == PlaybackState.STATE_PLAYING) {
            RadioPlayer.last = false
            LocalPlayer.last = false
            Autoplay.music(activity)
        }
        showHome(playing, song?.let { listOf(it, artist.text.toString()).filter { part -> part.isNotEmpty() }.joinToString(" · ") })
    }

    companion object {
        const val PERMISSION = 5
        const val OWN_CARD = "music_own_card"
    }
}
