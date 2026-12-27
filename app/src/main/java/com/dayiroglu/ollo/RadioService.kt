package com.dayiroglu.ollo

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder

/** Present only while the radio plays, so Android does not end it in the background. */
class RadioService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            val title = if (LocalPlayer.playing) R.string.music_playing else R.string.radio_playing
            Ongoing.start(this, 2, "radio", title, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } catch (e: Exception) {
            stopSelf()
        }
        return START_NOT_STICKY
    }
}
