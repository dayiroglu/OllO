package com.dayiroglu.ollo

import android.app.Application
import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Keeps the last unexpected stops on the device, so they can be shown and copied. */
object CrashLog {
    private const val LIMIT = 20_000

    private fun file(context: Context) = File(context.filesDir, "crash.txt")

    fun read(context: Context): String = file(context).let { if (it.exists()) it.readText() else "" }

    fun clear(context: Context) {
        file(context).delete()
    }

    fun install(context: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val time = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
                val entry = "$time · OllO ${Updater.version(context)} · Android ${Build.VERSION.RELEASE}\n" +
                    error.stackTraceToString().take(6000) + "\n"
                file(context).writeText((entry + read(context)).take(LIMIT))
            } catch (e: Exception) {
                // Nothing more can be done while the app is stopping.
            }
            previous?.uncaughtException(thread, error)
        }
    }
}

class OllOApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Http.trustOnOldAndroid(this)
        CrashLog.install(this)
    }
}
