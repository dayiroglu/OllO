package com.dayiroglu.ollo

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Everything the driver has set up or entered, as one JSON file. */
object Backup {
    const val NAME = "OllO-backup.json"
    private val FILES = listOf("settings", "car", "maintenance", "fuel", "radio", "phone", "browser", "weather")

    /** These point at files on this device only. */
    private val LOCAL = setOf("offline_map", "offline_name", "map_download", "map_download_name")

    private fun prefs(context: Context, name: String) = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    fun write(context: Context): String {
        val all = JSONObject()
        for (file in FILES) {
            val values = JSONObject()
            for ((key, value) in prefs(context, file).all) {
                if (key in LOCAL) continue
                val (type, stored) = when (value) {
                    is Boolean -> "b" to value
                    is Int -> "i" to value
                    is Long -> "l" to value
                    is Float -> "f" to value.toDouble()
                    is String -> "s" to value
                    is Set<*> -> "a" to JSONArray(value.toList())
                    else -> continue
                }
                values.put(key, JSONArray().put(type).put(stored))
            }
            all.put(file, values)
        }
        return JSONObject().put("app", "OllO").put("data", all).toString()
    }

    /** False, and nothing changed, if [text] is not an OllO backup. */
    fun restore(context: Context, text: String): Boolean = try {
        val root = JSONObject(text)
        require(root.getString("app") == "OllO")
        val data = root.getJSONObject("data")
        // Read everything before the first change.
        val editors = FILES.filter { data.has(it) }.map { file ->
            val values = data.getJSONObject(file)
            val current = prefs(context, file)
            val edit = current.edit()
            current.all.keys.filter { it !in LOCAL }.forEach { edit.remove(it) }
            for (key in values.keys()) {
                if (key in LOCAL) continue
                val pair = values.getJSONArray(key)
                when (pair.getString(0)) {
                    "b" -> edit.putBoolean(key, pair.getBoolean(1))
                    "i" -> edit.putInt(key, pair.getInt(1))
                    "l" -> edit.putLong(key, pair.getLong(1))
                    "f" -> edit.putFloat(key, pair.getDouble(1).toFloat())
                    "s" -> edit.putString(key, pair.getString(1))
                    "a" -> pair.getJSONArray(1).let { a -> edit.putStringSet(key, (0 until a.length()).map { a.getString(it) }.toSet()) }
                }
            }
            edit
        }
        editors.forEach { it.commit() }
        true
    } catch (e: Exception) {
        false
    }
}
