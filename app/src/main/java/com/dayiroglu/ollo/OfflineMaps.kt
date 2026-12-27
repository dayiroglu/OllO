package com.dayiroglu.ollo

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.widget.Toast
import java.io.File
import java.io.FileInputStream

/** Mapsforge .map files: the chosen one, those found on the device and the download. */
object OfflineMaps {
    const val SERVER = "download.mapsforge.org/maps/v5/"
    private const val CHOSEN = "offline_map"
    private const val NAME = "offline_name"
    private const val ID = "map_download"
    private const val PENDING = "map_download_name"

    class Entry(val link: String, val size: String)

    private fun prefs(context: Context) = context.getSharedPreferences(SettingsActivity.PREFS, Context.MODE_PRIVATE)

    /** A file path or a content address; null for the online map. */
    fun chosen(context: Context): String? = prefs(context).getString(CHOSEN, null)

    fun name(context: Context): String? = prefs(context).getString(NAME, null)

    fun choose(context: Context, source: String?, name: String?) {
        prefs(context).edit().putString(CHOSEN, source).putString(NAME, name).apply()
    }

    fun open(context: Context, source: String): FileInputStream? = try {
        if (source.startsWith("content:")) {
            context.contentResolver.openFileDescriptor(Uri.parse(source), "r")
                ?.let { ParcelFileDescriptor.AutoCloseInputStream(it) }
        } else FileInputStream(source)
    } catch (e: Exception) {
        null
    }

    /** Downloads of the app, then whatever the storage and USB sticks let it read. */
    fun files(context: Context): List<File> {
        val own = context.getExternalFilesDirs("maps").filterNotNull()
        val roots = own.map { File(it.path.substringBefore("/Android/")) } +
            (File("/storage").listFiles()?.filter { it.name != "emulated" && it.name != "self" } ?: emptyList())
        fun scan(folder: File, depth: Int): List<File> = (folder.listFiles() ?: emptyArray()).flatMap {
            when {
                it.isDirectory -> if (depth > 0 && it.name != "Android" && !it.name.startsWith(".")) scan(it, depth - 1) else emptyList()
                it.name.endsWith(".map", true) && it.length() > 100_000 -> listOf(it)
                else -> emptyList()
            }
        }
        return (own.flatMap { scan(it, 0) } + roots.distinct().flatMap { scan(it, 2) }).distinctBy { it.path }
    }

    /** Folders and map files of one page of the download server. */
    fun list(context: Context, folder: String): List<Entry> {
        // Android before 7.1 does not accept the server's certificate everywhere.
        val page = Http.get(context, scheme() + SERVER + folder)
        val links = Regex("href=\"([^\"?/:][^\"?:]*?(?:\\.map|/))\"").findAll(page).toList()
        return links.mapIndexed { index, match ->
            val end = links.getOrNull(index + 1)?.range?.first ?: page.length
            val rest = page.substring(match.range.last, end)
            val size = Regex(">\\s*([0-9.]+[KMG])\\s*<").find(rest)?.groupValues?.get(1) ?: ""
            Entry(match.groupValues[1], size)
        }
    }

    private fun scheme() = if (Build.VERSION.SDK_INT < 25) "http://" else "https://"

    fun download(context: Context, path: String) {
        val file = path.substringAfterLast('/')
        try {
            cancel(context)
            File(context.getExternalFilesDir("maps"), "$file.part").delete()
            val request = DownloadManager.Request(Uri.parse(scheme() + SERVER + path))
                .setTitle(file)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setDestinationInExternalFilesDir(context, "maps", "$file.part")
            val id = manager(context).enqueue(request)
            prefs(context).edit().putLong(ID, id).putString(PENDING, file).apply()
        } catch (e: Exception) {
            Toast.makeText(context, R.string.map_download_failed, Toast.LENGTH_LONG).show()
        }
    }

    private fun manager(context: Context) = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager

    fun cancel(context: Context) {
        val id = prefs(context).getLong(ID, -1)
        if (id >= 0) manager(context).remove(id)
        prefs(context).edit().remove(ID).remove(PENDING).apply()
    }

    /** Percent of the running download, or null. A finished one becomes the chosen map. */
    fun progress(context: Context): Int? {
        val id = prefs(context).getLong(ID, -1)
        if (id < 0) return null
        var status = DownloadManager.STATUS_FAILED
        var done = 0L
        var total = 0L
        try {
            manager(context).query(DownloadManager.Query().setFilterById(id)).use {
                if (it.moveToFirst()) {
                    status = it.getInt(it.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    done = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    total = it.getLong(it.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                }
            }
        } catch (e: Exception) {
            return null
        }
        if (status != DownloadManager.STATUS_SUCCESSFUL && status != DownloadManager.STATUS_FAILED) {
            return if (total > 0) (done * 100 / total).toInt() else 0
        }
        val file = prefs(context).getString(PENDING, null)
        prefs(context).edit().remove(ID).remove(PENDING).apply()
        val folder = context.getExternalFilesDir("maps")
        val target = File(folder, file ?: return null)
        if (status == DownloadManager.STATUS_SUCCESSFUL && File(folder, "$file.part").renameTo(target)) {
            choose(context, target.path, file)
        } else {
            Toast.makeText(context, R.string.map_download_failed, Toast.LENGTH_LONG).show()
        }
        return null
    }
}
