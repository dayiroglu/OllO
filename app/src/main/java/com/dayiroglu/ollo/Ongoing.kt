package com.dayiroglu.ollo

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build

/** Turns a service into a foreground one, so Android leaves the app running. */
object Ongoing {
    fun start(service: Service, id: Int, channel: String, title: Int, type: Int) {
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            service.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(channel, service.getString(title), NotificationManager.IMPORTANCE_LOW)
            )
            Notification.Builder(service, channel)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(service)
        }
        val open = PendingIntent.getActivity(
            service, 0, Intent(service, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val notification = builder
            .setSmallIcon(R.drawable.ic_nav)
            .setContentTitle(service.getString(title))
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) service.startForeground(id, notification, type)
        else service.startForeground(id, notification)
    }
}
