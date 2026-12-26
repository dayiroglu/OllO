package com.dayiroglu.ollo

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder

/** Keeps the distance counting while another app, such as navigation, is on screen. */
class TripService : Service() {
    companion object {
        const val KEY = "background_trip"
        var running = false
            private set

        /** Starts or stops to match the setting; call it while the app is on screen. */
        fun sync(context: Context) {
            val wanted = context.getSharedPreferences(SettingsActivity.PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY, true) && Tracker.allowed(context)
            val intent = Intent(context, TripService::class.java)
            try {
                if (wanted) context.startService(intent) else context.stopService(intent)
            } catch (e: Exception) {
                // Counting then works only while OllO is on screen.
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            Ongoing.start(this, 1, "trip", R.string.counting_km, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            Tracker.start(this)
            running = true
        } catch (e: Exception) {
            stopSelf()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        if (Tracker.onUpdate == null) Tracker.stop()
        super.onDestroy()
    }
}
