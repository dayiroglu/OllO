package com.dayiroglu.ollo

import android.app.Activity
import android.app.AlertDialog
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import org.json.JSONObject
import java.io.FileNotFoundException

/** Looks for a newer release on GitHub and installs it. */
object Updater {
    private const val LATEST = "https://api.github.com/repos/dayiroglu/OllO/releases/latest"
    private var busy = false

    @Suppress("DEPRECATION")
    private fun installed(context: Context) =
        context.packageManager.getPackageInfo(context.packageName, 0).versionCode

    fun version(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: ""

    private fun toast(context: Context, message: Int) =
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()

    fun check(activity: Activity) {
        if (busy) return
        busy = true
        toast(activity, R.string.checking)
        Thread {
            var name = ""
            var url: String? = null
            var message = R.string.up_to_date
            try {
                val release = JSONObject(Http.get(activity.applicationContext, LATEST))
                name = release.getString("tag_name")
                // Tags look like v0.1.42; the last number is the version code.
                if ((name.substringAfterLast('.').toIntOrNull() ?: 0) > installed(activity)) {
                    val assets = release.getJSONArray("assets")
                    url = (0 until assets.length()).map { assets.getJSONObject(it).getString("browser_download_url") }
                        .firstOrNull { it.endsWith(".apk") }
                }
            } catch (e: FileNotFoundException) {
                message = R.string.no_release
            } catch (e: Exception) {
                message = R.string.net_error
            }
            activity.runOnUiThread {
                busy = false
                if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                val found = url
                if (found == null) toast(activity, message) else offer(activity, name, found)
            }
        }.start()
    }

    private fun offer(activity: Activity, name: String, url: String) {
        AlertDialog.Builder(activity)
            .setTitle(activity.getString(R.string.update_found, name))
            .setPositiveButton(R.string.install) { _, _ -> install(activity, url) }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun install(activity: Activity, url: String) {
        if (Build.VERSION.SDK_INT >= 26 && !activity.packageManager.canRequestPackageInstalls()) {
            toast(activity, R.string.allow_install)
            try {
                val source = Uri.parse("package:" + activity.packageName)
                activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, source))
            } catch (e: Exception) {
                toast(activity, R.string.not_found)
            }
            return
        }
        if (busy) return
        busy = true
        toast(activity, R.string.downloading)
        val context = activity.applicationContext
        Thread {
            var ok = false
            try {
                val data = Http.bytes(context, url)
                if (data != null) {
                    val installer = context.packageManager.packageInstaller
                    val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                    params.setAppPackageName(context.packageName)
                    val id = installer.createSession(params)
                    installer.openSession(id).use { session ->
                        session.openWrite("ollo", 0, data.size.toLong()).use {
                            it.write(data)
                            session.fsync(it)
                        }
                        val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                        val status = PendingIntent.getBroadcast(
                            context, id, Intent(context, UpdateReceiver::class.java),
                            PendingIntent.FLAG_UPDATE_CURRENT or mutable
                        )
                        session.commit(status.intentSender)
                    }
                    ok = true
                }
            } catch (e: Exception) {
                ok = false
            }
            activity.runOnUiThread {
                busy = false
                if (!ok) toast(context, R.string.update_failed)
            }
        }.start()
    }
}

/** Android reports here; it asks for the driver's confirmation before installing. */
class UpdateReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_SUCCESS -> Unit
            else -> Toast.makeText(context, R.string.update_failed, Toast.LENGTH_LONG).show()
        }
    }
}
