package com.dayiroglu.ollo

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.MediaMetadataRetriever
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import java.io.File

data class Track(val title: String, val artist: String, val path: String, val uri: Uri, val usb: Boolean)

/** OllO's own player for the songs on the device and on USB sticks. Lives as long as the app. */
object LocalPlayer {
    const val ALL = 0
    const val USB = 1
    const val DEVICE = 2
    private const val FILTER = "music_filter"
    private const val LAST = "music_track"
    private const val POSITION = "music_position"

    var tracks = emptyList<Track>()
        private set
    var current: Track? = null
        private set
    var cover: Bitmap? = null
        private set
    var loading = false
        private set
    /** True while these songs, not another app or the radio, were listened to last. */
    var last = false
    var onChange: () -> Unit = {}

    private val handler = Handler(Looper.getMainLooper())
    private var app: Context? = null
    private var player: ExoPlayer? = null
    private var session: MediaSession? = null
    private var failures = 0

    val playing get() = player?.playWhenReady == true
    val duration get() = player?.duration?.takeIf { it > 0 } ?: 0L
    val position get() = player?.currentPosition ?: 0L

    fun permission() =
        if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE

    fun allowed(context: Context) =
        Build.VERSION.SDK_INT < 23 || context.checkSelfPermission(permission()) == PackageManager.PERMISSION_GRANTED

    fun filter(context: Context) = Look.prefs(context).getInt(FILTER, ALL)

    fun setFilter(context: Context, filter: Int) {
        Look.prefs(context).edit().putInt(FILTER, filter).apply()
        onChange()
    }

    /** The songs of the chosen place. */
    fun list(context: Context) = when (filter(context)) {
        USB -> tracks.filter { it.usb }
        DEVICE -> tracks.filter { !it.usb }
        else -> tracks
    }

    fun load(context: Context, then: () -> Unit = {}) {
        if (loading || !allowed(context)) return
        app = context.applicationContext
        loading = true
        Thread {
            val found = try {
                scan(context.applicationContext)
            } catch (e: Exception) {
                emptyList()
            }
            handler.post {
                tracks = found
                loading = false
                onChange()
                then()
            }
        }.start()
    }

    @Suppress("DEPRECATION")
    private fun scan(context: Context): List<Track> {
        val own = Environment.getExternalStorageDirectory().path
        val found = LinkedHashMap<String, Track>()
        val columns = arrayOf(
            MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.DATA
        )
        val wanted = "${MediaStore.Audio.Media.IS_RINGTONE} = 0 AND ${MediaStore.Audio.Media.IS_NOTIFICATION} = 0 " +
            "AND ${MediaStore.Audio.Media.IS_ALARM} = 0"
        val base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        context.contentResolver.query(base, columns, wanted, null, null)?.use {
            while (it.moveToNext()) {
                val path = it.getString(3) ?: continue
                if (!File(path).exists()) continue
                val artist = it.getString(2).orEmpty().takeIf { a -> a != MediaStore.UNKNOWN_STRING }.orEmpty()
                found[path] = Track(
                    it.getString(1) ?: File(path).nameWithoutExtension, artist, path,
                    ContentUris.withAppendedId(base, it.getLong(0)), !path.startsWith(own)
                )
            }
        }
        // Many head units do not index a stick, so its folders are read as well.
        for (root in sticks(context)) {
            root.walkTopDown().maxDepth(8).onEnter { !it.name.startsWith(".") && it.name != "Android" }
                .filter { it.isFile && it.extension.lowercase() in TYPES }
                .take(3000)
                .forEach {
                    if (it.path !in found) {
                        found[it.path] = Track(it.nameWithoutExtension, "", it.path, Uri.fromFile(it), true)
                    }
                }
        }
        return found.values.sortedBy { it.title.lowercase() }
    }

    private fun sticks(context: Context): List<File> {
        val roots = mutableListOf<File>()
        File("/storage").listFiles()?.filter { it.name != "emulated" && it.name != "self" }?.let { roots.addAll(it) }
        context.getExternalFilesDirs(null).drop(1).filterNotNull().forEach {
            roots.add(File(it.path.substringBefore("/Android/")))
        }
        listOf("/mnt/usb_storage", "/mnt/usbdisk", "/mnt/udisk", "/udisk").forEach { roots.add(File(it)) }
        return roots.filter { it.isDirectory && it.canRead() }.distinctBy { it.canonicalPath }
    }

    private val TYPES = setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "amr", "mka")

    private val focus = AudioManager.OnAudioFocusChangeListener {
        if (it == AudioManager.AUDIOFOCUS_LOSS || it == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) pause()
    }

    private fun exo(context: Context) = player ?: ExoPlayer.Builder(context.applicationContext).build().also {
        it.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    failures = 0
                    publish()
                    onChange()
                }
                if (state == Player.STATE_ENDED) step(context.applicationContext, 1)
            }

            override fun onPlayerError(error: PlaybackException) {
                // A damaged file is passed over, but not for ever.
                if (++failures < list(context.applicationContext).size) step(context.applicationContext, 1) else pause()
            }
        })
        player = it
    }

    fun play(context: Context, track: Track, from: Long = 0L) {
        app = context.applicationContext
        if (RadioPlayer.on) RadioPlayer.stop()
        RadioPlayer.last = false
        current = track
        last = true
        cover = null
        Thread {
            val found = picture(context.applicationContext, track)
            handler.post {
                if (current != track) return@post
                cover = found
                onChange()
            }
        }.start()
        exo(context).apply {
            setMediaItem(MediaItem.fromUri(track.uri), from)
            prepare()
        }
        Look.prefs(context).edit().putString(LAST, track.path).putLong(POSITION, from).apply()
        Autoplay.local(context)
        resume()
    }

    @Suppress("DEPRECATION")
    fun resume() {
        val context = app ?: return
        val player = player ?: return
        if (RadioPlayer.on) RadioPlayer.stop()
        RadioPlayer.last = false
        last = true
        (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager)
            .requestAudioFocus(focus, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
        player.playWhenReady = true
        service(true)
        publish()
        onChange()
    }

    fun pause() {
        val context = app ?: return
        val player = player ?: return
        if (!player.playWhenReady) return
        player.playWhenReady = false
        Look.prefs(context).edit().putLong(POSITION, player.currentPosition).apply()
        service(false)
        publish()
        onChange()
    }

    fun toggle() = if (playing) pause() else resume()

    /** Gives the steering wheel buttons back when another source takes over. */
    fun leave() {
        pause()
        last = false
        session?.isActive = false
    }

    /** The song before (-1) or after (1); the list starts again after its end. */
    fun step(context: Context, direction: Int) {
        val list = list(context).ifEmpty { tracks }
        if (list.isEmpty()) return
        val at = list.indexOfFirst { it.path == current?.path }
        play(context, list[if (at < 0) 0 else Math.floorMod(at + direction, list.size)])
    }

    fun seek(position: Long) {
        player?.seekTo(position)
        publish()
    }

    fun save() {
        val context = app ?: return
        if (playing) Look.prefs(context).edit().putLong(POSITION, position).apply()
    }

    /** Goes on with the song that was on when OllO was closed. */
    fun restore(context: Context) = load(context) {
        val prefs = Look.prefs(context)
        val path = prefs.getString(LAST, null)
        val track = tracks.firstOrNull { it.path == path } ?: return@load
        if (!RadioPlayer.on) play(context, track, prefs.getLong(POSITION, 0L))
    }

    private fun service(on: Boolean) {
        val context = app ?: return
        val intent = Intent(context, RadioService::class.java)
        try {
            if (on) context.startService(intent) else context.stopService(intent)
        } catch (e: Exception) {
            // The music still plays while OllO is on screen.
        }
    }

    private fun picture(context: Context, track: Track): Bitmap? {
        val reader = MediaMetadataRetriever()
        return try {
            reader.setDataSource(context, track.uri)
            reader.embeddedPicture?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
        } catch (e: Exception) {
            null
        } finally {
            reader.release()
        }
    }

    /** Tells Android what plays, for the steering wheel buttons and Bluetooth displays. */
    private fun publish() {
        val context = app ?: return
        val track = current ?: return
        val session = session ?: MediaSession(context, "OllO").also {
            @Suppress("DEPRECATION")
            it.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS)
            it.setCallback(object : MediaSession.Callback() {
                override fun onPlay() = resume()
                override fun onPause() = pause()
                override fun onSkipToNext() = step(context, 1)
                override fun onSkipToPrevious() = step(context, -1)
                override fun onSeekTo(pos: Long) = seek(pos)
            }, handler)
            session = it
        }
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, track.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, track.artist)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, duration)
                .build()
        )
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                        PlaybackState.ACTION_SEEK_TO
                )
                .setState(if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, position, 1f)
                .build()
        )
        session.isActive = last
    }
}
