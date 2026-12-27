package com.dayiroglu.ollo

import android.content.Context
import android.os.Build
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import java.security.cert.CertificateFactory
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory

object Http {
    private var oldAndroidFactory: SSLSocketFactory? = null

    /** Before Android 7.1 the players and downloads of libraries need the extra certificate too. */
    fun trustOnOldAndroid(context: Context) {
        if (Build.VERSION.SDK_INT >= 25) return
        try {
            HttpsURLConnection.setDefaultSSLSocketFactory(factory(context))
        } catch (e: Exception) {
            // Stations with such certificates then fail as before.
        }
    }

    /** Blocking GET; call it off the main thread. */
    fun get(context: Context, address: String): String {
        val connection = URL(address).openConnection() as HttpURLConnection
        if (Build.VERSION.SDK_INT < 25 && connection is HttpsURLConnection) {
            connection.sslSocketFactory = factory(context)
        }
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        connection.setRequestProperty("User-Agent", "OllO car launcher")
        try {
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    /** Blocking download of a picture; null on any failure. */
    fun bytes(context: Context, address: String): ByteArray? = try {
        val connection = URL(address).openConnection() as HttpURLConnection
        if (Build.VERSION.SDK_INT < 25 && connection is HttpsURLConnection) {
            connection.sslSocketFactory = factory(context)
        }
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        try {
            connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    } catch (e: Exception) {
        null
    }

    /** Android's own certificates plus ISRG Root X1. */
    @Synchronized
    private fun factory(context: Context): SSLSocketFactory = oldAndroidFactory ?: run {
        val system = KeyStore.getInstance("AndroidCAStore").apply { load(null) }
        val store = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null) }
        for (alias in system.aliases()) store.setCertificateEntry(alias, system.getCertificate(alias))
        context.resources.openRawResource(R.raw.isrg_root_x1).use {
            store.setCertificateEntry("isrg", CertificateFactory.getInstance("X.509").generateCertificate(it))
        }
        val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        trust.init(store)
        SSLContext.getInstance("TLS").apply { init(null, trust.trustManagers, null) }
            .socketFactory.also { oldAndroidFactory = it }
    }
}
