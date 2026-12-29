package com.dayiroglu.ollo

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import android.util.Base64
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

/**
 * The one-time unlock of a paid theme: a signature of this device's code. The app only holds
 * the public half of the key.
 */
object License {
    private const val PUBLIC_KEY =
        "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE0snUhcyYvyBdklgIv+AYJgE4KvZoH4BbTWl+SfkHtMGd8uZp/nHVLnYz2TGAJrM1kk6aHbQxSnrsKmzbgDOvMw=="

    private fun prefs(context: Context) = context.getSharedPreferences("license", Context.MODE_PRIVATE)

    /** Ten characters that stay the same until the device is reset. */
    @SuppressLint("HardwareIds")
    fun code(context: Context): String {
        val id = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
        val hash = MessageDigest.getInstance("SHA-256").digest((id + context.packageName).toByteArray())
        return hash.take(5).joinToString("") { "%02X".format(it.toInt() and 0xFF) }
    }

    /** A locked theme: where its key is kept and what the key signs, before the device code. */
    class Item(val store: String, val message: String)

    val THREE = Item("key", "OllO3D:")
    val SCENE = Item("scene_key", "OllOScene:")

    private val checked = HashMap<String, Boolean>()

    fun unlocked(context: Context, item: Item) = checked.getOrPut(item.store) {
        verify(context, prefs(context).getString(item.store, "").orEmpty(), item)
    }

    /** Stores [key] if it belongs to this device. */
    fun unlock(context: Context, key: String): Item? {
        val clean = key.filterNot { it.isWhitespace() }
        val item = listOf(THREE, SCENE).firstOrNull { verify(context, clean, it) } ?: return null
        prefs(context).edit().putString(item.store, clean).apply()
        checked[item.store] = true
        return item
    }

    private fun verify(context: Context, key: String, item: Item): Boolean = try {
        val raw = Base64.decode(key, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        val public = KeyFactory.getInstance("EC")
            .generatePublic(X509EncodedKeySpec(Base64.decode(PUBLIC_KEY, Base64.DEFAULT)))
        Signature.getInstance("SHA256withECDSA").run {
            initVerify(public)
            update((item.message + code(context)).toByteArray())
            raw.size == 64 && verify(der(raw))
        }
    } catch (e: Exception) {
        false
    }

    /** The two numbers of a signature in the form Java expects. */
    private fun der(raw: ByteArray): ByteArray {
        fun number(from: Int): ByteArray {
            var bytes = raw.copyOfRange(from, from + 32).dropWhile { it == 0.toByte() }.toByteArray()
            if (bytes.isEmpty() || bytes[0] < 0) bytes = byteArrayOf(0) + bytes
            return byteArrayOf(2, bytes.size.toByte()) + bytes
        }
        val body = number(0) + number(32)
        return byteArrayOf(0x30, body.size.toByte()) + body
    }
}
