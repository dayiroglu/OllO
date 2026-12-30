package com.dayiroglu.ollo

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Metadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.metadata.icy.IcyInfo
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.Collator

data class Station(
    val name: String,
    val url: String,
    val frequency: String = "",
    val place: String = "",
    val tags: String = "",
    /** Marked by the driver; the favourites heading of the list shows only these. */
    val favorite: Boolean = false
)

/** Lives as long as the app process, so the radio keeps playing while other screens are open. */
object RadioPlayer {
    enum class State { STOPPED, CONNECTING, PLAYING, ERROR }

    var state = State.STOPPED
        private set
    var station: Station? = null
        private set
    var onChange: () -> Unit = {}

    /** The song the station says it is playing, if it says so. */
    var title: String? = null
        private set
    private val handler = Handler(Looper.getMainLooper())
    /** A station that neither plays nor fails is given up after this. */
    private val giveUp = Runnable {
        if (state == State.CONNECTING) {
            release()
            change(State.ERROR)
        }
    }
    /** Counts play() calls, so a late answer for an earlier station is dropped. */
    private var turn = 0

    /** True while the radio, not a music app, is what the driver listened to last. */
    var last = false

    val on get() = state == State.PLAYING || state == State.CONNECTING

    /** The favourite before (-1) or after (1) the current one. */
    fun step(context: Context, direction: Int) {
        // With only the starred ones listed, stepping stays among them.
        val stations = listed(context).ifEmpty { favorites(context) }
        if (stations.isEmpty()) return
        val current = stations.indexOfFirst { it.url == station?.url }
        val next = if (current < 0) 0 else Math.floorMod(current + direction, stations.size)
        play(context, stations[next])
    }
    private var player: ExoPlayer? = null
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
        LocalPlayer.leave()
        release()
        app = context.applicationContext
        service(true)
        station = target
        last = true
        Autoplay.radio(context, target.url)
        audio = (context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager).also {
            it.requestAudioFocus(focus, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
        }
        state = State.CONNECTING
        handler.postDelayed(giveUp, 25_000)
        open(target.url, hls = false, retry = true)
        onChange()
    }

    private fun open(url: String, hls: Boolean, retry: Boolean) {
        val context = app ?: return
        val mine = turn
        player?.release()
        val web = DefaultHttpDataSource.Factory()
            .setUserAgent("OllO car launcher")
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(10_000)
        val item = MediaItem.Builder().setUri(url)
        if (hls) item.setMimeType(MimeTypes.APPLICATION_M3U8)
        player = ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(web))
            .build().apply {
                setWakeMode(C.WAKE_MODE_NETWORK)
                addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (mine != turn) return
                        if (playbackState == Player.STATE_READY) change(State.PLAYING)
                        // A live stream only ends when the server drops it.
                        if (playbackState == Player.STATE_ENDED) handler.post { if (mine == turn) open(url, hls, retry) }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        if (mine != turn) return
                        if (retry) another(url, mine) else {
                            release()
                            change(State.ERROR)
                        }
                    }

                    override fun onMetadata(metadata: Metadata) {
                        if (mine != turn) return
                        for (i in 0 until metadata.length()) {
                            val info = metadata.get(i) as? IcyInfo ?: continue
                            val found = songTitle(info.rawMetadata)
                            if (found != title) {
                                title = found
                                onChange()
                            }
                        }
                    }
                })
                setMediaItem(item.build())
                playWhenReady = true
                prepare()
            }
    }

    /** Second try: the address may be a playlist file, or an HLS stream with no telling name. */
    private fun another(url: String, mine: Int) {
        state = State.CONNECTING
        Thread {
            val entry = playlistEntry(url)
            handler.post {
                if (mine != turn) return@post
                if (entry != null) open(entry, hls = false, retry = false) else open(url, hls = true, retry = false)
            }
        }.start()
    }

    /** The first address in a .pls or .m3u file; null for anything else. */
    private fun playlistEntry(address: String): String? = try {
        val connection = URL(address).openConnection() as HttpURLConnection
        connection.connectTimeout = 6_000
        connection.readTimeout = 6_000
        try {
            val type = connection.contentType.orEmpty().lowercase()
            val path = address.substringBefore('?').lowercase()
            if ("mpegurl" !in type && "scpls" !in type && !path.endsWith(".pls") && !path.endsWith(".m3u")) null else {
                val buffer = CharArray(8192)
                val read = connection.inputStream.reader().read(buffer)
                val text = String(buffer, 0, read.coerceAtLeast(0))
                if ("#EXT-X" in text) null else text.lineSequence()
                    .map { it.trim().substringAfter("File1=") }
                    .firstOrNull { it.startsWith("http") }
            }
        } finally {
            connection.disconnect()
        }
    } catch (e: Exception) {
        null
    }

    private fun songTitle(block: ByteArray): String? {
        var text = String(block, Charsets.UTF_8)
        // Many Turkish stations still send the old Windows encoding.
        if ('\uFFFD' in text) text = String(block, charset("windows-1254"))
        return Regex("StreamTitle='(.*?)';").find(text)?.groupValues?.get(1)?.trim()?.trim('-', ' ')?.ifEmpty { null }
    }

    fun stop() {
        release()
        change(State.STOPPED)
    }

    private fun change(new: State) {
        state = new
        if (new != State.CONNECTING) handler.removeCallbacks(giveUp)
        if (new == State.STOPPED || new == State.ERROR) service(false)
        onChange()
    }

    @Suppress("DEPRECATION")
    private fun release() {
        turn++
        handler.removeCallbacks(giveUp)
        title = null
        player?.release()
        player = null
        audio?.abandonAudioFocus(focus)
    }

    /** Updates the details of the station that is on, without restarting it. */
    fun replace(target: Station) {
        if (station?.url == target.url) station = target
        onChange()
    }

    fun onlyStarred(context: Context) = context.getSharedPreferences("radio", Context.MODE_PRIVATE).getBoolean("only_starred", false)

    fun showOnlyStarred(context: Context, only: Boolean) =
        context.getSharedPreferences("radio", Context.MODE_PRIVATE).edit().putBoolean("only_starred", only).apply()

    /** The stations on the list: all saved ones, or those marked as favourites. */
    fun listed(context: Context) = favorites(context).filter { !onlyStarred(context) || it.favorite }

    fun favorites(context: Context): List<Station> {
        val array = JSONArray(context.getSharedPreferences("radio", Context.MODE_PRIVATE).getString("favorites", "[]"))
        // In alphabetical order, the way the driver's language sorts.
        val order = Collator.getInstance()
        return (0 until array.length()).map {
            val item = array.getJSONObject(it)
            Station(
                item.getString("name"), item.getString("url"), item.optString("frequency"),
                item.optString("place"), item.optString("tags"), item.optBoolean("starred")
            )
        }.sortedWith { a, b -> order.compare(a.name.trim(), b.name.trim()) }
    }

    fun save(context: Context, stations: List<Station>) {
        val array = JSONArray()
        stations.forEach { array.put(
                JSONObject().put("name", it.name).put("url", it.url).put("frequency", it.frequency)
                    .put("place", it.place).put("tags", it.tags).put("starred", it.favorite)
            ) }
        context.getSharedPreferences("radio", Context.MODE_PRIVATE).edit().putString("favorites", array.toString()).apply()
    }
}
