package com.dayiroglu.ollo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder

/** Album art for songs that arrive without one; only the title and artist are sent. */
object Covers {
    const val KEY = "online_covers"
    private var wanted: String? = null
    private var picture: Bitmap? = null

    private fun folder(context: Context) = File(context.cacheDir, "covers")

    fun clear(context: Context) {
        folder(context).deleteRecursively()
        wanted = null
        picture = null
    }

    /** The cover if already at hand; otherwise starts fetching it and returns null. */
    fun find(context: Context, title: String, artist: String): Bitmap? {
        val prefs = context.getSharedPreferences(SettingsActivity.PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY, false)) return null
        val query = "$artist $title".trim()
        if (query == wanted) return picture
        wanted = query
        picture = null
        val app = context.applicationContext
        Thread {
            val file = File(folder(app), Integer.toHexString(query.hashCode()))
            if (!file.exists()) download(app, query, file)
            val found = if (file.exists()) BitmapFactory.decodeFile(file.path) else null
            if (query == wanted) picture = found
        }.start()
        return null
    }

    private fun download(context: Context, query: String, file: File) {
        try {
            val url = "https://itunes.apple.com/search?entity=song&limit=1&term=" + URLEncoder.encode(query, "UTF-8")
            val results = JSONObject(Http.get(context, url)).getJSONArray("results")
            if (results.length() == 0) return
            val art = results.getJSONObject(0).getString("artworkUrl100").replace("100x100", "400x400")
            val data = Http.bytes(context, art) ?: return
            file.parentFile?.mkdirs()
            file.writeBytes(data)
        } catch (e: Exception) {
            // No cover this time.
        }
    }
}
