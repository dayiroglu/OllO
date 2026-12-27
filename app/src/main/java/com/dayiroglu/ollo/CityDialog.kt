package com.dayiroglu.ollo

import android.app.Activity
import android.app.AlertDialog
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.Toast
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

/** Picks the weather city by name, or goes back to GPS. */
object CityDialog {
    private class Place(val name: String, val label: String, val latitude: Double, val longitude: Double)

    fun show(activity: Activity, done: () -> Unit) {
        val input = EditText(activity).apply {
            setHint(R.string.weather_city)
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        }
        val dialog = AlertDialog.Builder(activity)
            .setTitle(R.string.weather_city)
            .setView(input)
            .setPositiveButton(R.string.search) { _, _ -> search(activity, input.text.toString().trim(), done) }
            .setNeutralButton(R.string.weather_city_auto) { _, _ ->
                Weather.setCity(activity, null)
                done()
            }
            .setNegativeButton(R.string.cancel, null)
            .create()
        input.setOnEditorActionListener { _, _, _ ->
            dialog.dismiss()
            search(activity, input.text.toString().trim(), done)
            true
        }
        dialog.show()
    }

    private fun search(activity: Activity, query: String, done: () -> Unit) {
        if (query.isEmpty()) return
        val context = activity.applicationContext
        Thread {
            val found = try {
                val url = "https://geocoding-api.open-meteo.com/v1/search?count=10&format=json&language=" +
                    Locale.getDefault().language + "&name=" + URLEncoder.encode(query, "UTF-8")
                val results = JSONObject(Http.get(context, url)).optJSONArray("results")
                (0 until (results?.length() ?: 0)).map {
                    val item = results!!.getJSONObject(it)
                    val name = item.getString("name")
                    val label = listOf(name, item.optString("admin1"), item.optString("country"))
                        .filter { part -> part.isNotEmpty() }.distinct().joinToString(", ")
                    Place(name, label, item.getDouble("latitude"), item.getDouble("longitude"))
                }
            } catch (e: Exception) {
                null
            }
            activity.runOnUiThread {
                if (activity.isDestroyed || activity.isFinishing) return@runOnUiThread
                if (found.isNullOrEmpty()) {
                    val message = if (found == null) R.string.net_error else R.string.no_place
                    Toast.makeText(activity, message, Toast.LENGTH_SHORT).show()
                } else {
                    ListDialog.show(activity, activity.getString(R.string.weather_city), found.map { it.label }, null) {
                        val place = found[it]
                        Weather.setCity(activity, place.name, place.latitude, place.longitude)
                        done()
                    }
                }
            }
        }.start()
    }
}
