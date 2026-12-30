package com.dayiroglu.ollo

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.view.LayoutInflater
import android.view.View
import android.view.Window
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** Forecast from Open-Meteo (CC BY 4.0), cached so it survives a lost connection. */
object Weather {
    private const val MAX_AGE = 30 * 60_000L
    @Volatile private var loading = false
    private var lastTry = 0L
    const val SHOW = "weather_on"
    const val FAHRENHEIT = "weather_f"

    fun enabled(context: Context) = Look.prefs(context).getBoolean(SHOW, true)

    fun fahrenheit(context: Context) = Look.prefs(context).getBoolean(FAHRENHEIT, false)

    /** The city picked by the driver, or null to follow GPS. */
    private fun picked(context: Context) = prefs(context).getString("fixed_name", null)

    fun cityLabel(context: Context) = picked(context) ?: context.getString(R.string.weather_city_auto)

    /** Changes when the home screen has to redraw the weather. */
    fun signature(context: Context) = "${enabled(context)} ${fahrenheit(context)} ${picked(context)}"

    /** Fixes the forecast to a place, or follows GPS again when [name] is null. */
    fun setCity(context: Context, name: String?, latitude: Double = 0.0, longitude: Double = 0.0) {
        val edit = prefs(context).edit().remove("data").remove("time").remove("city")
        if (name == null) edit.remove("fixed_name").remove("fixed_at")
        else edit.putString("fixed_name", name).putString("fixed_at", "$latitude,$longitude")
        edit.apply()
        lastTry = 0L
    }

    private fun fixed(context: Context): Location? = prefs(context).getString("fixed_at", null)?.let {
        Location("city").apply {
            latitude = it.substringBefore(',').toDouble()
            longitude = it.substringAfter(',').toDouble()
        }
    }

    private fun prefs(context: Context) = context.getSharedPreferences("weather", Context.MODE_PRIVATE)

    @SuppressLint("MissingPermission")
    private fun location(context: Context): Location? {
        if (context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return null
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return manager.allProviders.mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.time }
    }

    /** Fetches when the cache is old; [done] runs on the main thread after new data. */
    fun refresh(activity: Activity, done: () -> Unit) {
        val now = System.currentTimeMillis()
        if (!enabled(activity) || loading || now - prefs(activity).getLong("time", 0) < MAX_AGE || now - lastTry < 60_000) return
        val name = picked(activity)
        val place = fixed(activity) ?: location(activity) ?: return
        loading = true
        lastTry = now
        val context = activity.applicationContext
        Thread {
            try {
                val url = "https://api.open-meteo.com/v1/forecast?latitude=%.3f&longitude=%.3f".format(Locale.US, place.latitude, place.longitude) +
                    "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m" +
                    "&hourly=temperature_2m,weather_code,precipitation_probability" +
                    "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,sunrise,sunset" +
                    "&timezone=auto&forecast_days=5"
                val data = Http.get(context, url)
                JSONObject(data).getJSONObject("current")
                prefs(context).edit().putString("data", data).putString("city", name ?: city(context, place))
                    .putLong("time", System.currentTimeMillis()).apply()
                activity.runOnUiThread(done)
            } catch (e: Exception) {
                // Keep the old forecast and try again later.
            } finally {
                loading = false
            }
        }.start()
    }

    // Some head units have no geocoder.
    @Suppress("DEPRECATION")
    private fun city(context: Context, place: Location): String? = try {
        Geocoder(context).getFromLocation(place.latitude, place.longitude, 1)?.firstOrNull()
            ?.let { it.subAdminArea ?: it.locality ?: it.adminArea }
    } catch (e: Exception) {
        null
    }

    private fun data(context: Context) = prefs(context).getString("data", null)?.let { JSONObject(it) }

    fun icon(code: Int) = when (code) {
        0 -> R.drawable.ic_w_clear
        1, 2 -> R.drawable.ic_w_partly
        3 -> R.drawable.ic_w_cloudy
        45, 48 -> R.drawable.ic_w_fog
        in 71..77, 85, 86 -> R.drawable.ic_w_snow
        in 95..99 -> R.drawable.ic_w_storm
        else -> R.drawable.ic_w_rain
    }

    private fun condition(code: Int) = when (code) {
        0 -> R.string.w_clear
        1, 2 -> R.string.w_partly
        3 -> R.string.w_cloudy
        45, 48 -> R.string.w_fog
        in 51..57 -> R.string.w_drizzle
        in 71..77, 85, 86 -> R.string.w_snow
        in 95..99 -> R.string.w_storm
        else -> R.string.w_rain
    }

    // The forecast is always fetched in Celsius and converted when shown.
    private fun degrees(context: Context, value: Double) =
        "${(if (fahrenheit(context)) value * 9 / 5 + 32 else value).roundToInt()}°"

    /** The city with what it is like there now, or null before the first forecast. */
    fun spoken(context: Context): String? {
        val data = data(context) ?: return null
        val current = data.getJSONObject("current")
        val city = prefs(context).getString("city", null) ?: context.getString(R.string.weather)
        val rain = data.getJSONObject("daily").getJSONArray("precipitation_probability_max").optInt(0)
        return "$city: " + degrees(context, current.getDouble("temperature_2m")) + ", " +
            context.getString(condition(current.getInt("weather_code"))) + ". " + context.getString(R.string.rain) + " %$rain"
    }

    /** Fills the home card, the chip and the sun times. */
    fun show(activity: Activity) {
        val data = data(activity) ?: return
        val current = data.getJSONObject("current")
        val daily = data.getJSONObject("daily")
        val code = current.getInt("weather_code")
        fun text(id: Int, value: String) {
            activity.findViewById<TextView>(id)?.text = value
        }
        text(R.id.city, prefs(activity).getString("city", null) ?: activity.getString(R.string.weather))
        val temperature = degrees(activity, current.getDouble("temperature_2m"))
        text(R.id.temp, temperature)
        text(R.id.weather_chip, temperature)
        text(R.id.range, degrees(activity, daily.getJSONArray("temperature_2m_max").getDouble(0)) + " / " +
            degrees(activity, daily.getJSONArray("temperature_2m_min").getDouble(0)))
        text(R.id.condition, activity.getString(condition(code)))
        text(R.id.details, activity.getString(R.string.humidity) + ": %" + current.getInt("relative_humidity_2m") + "   " +
            activity.getString(R.string.rain) + ": %" + daily.getJSONArray("precipitation_probability_max").optInt(0))
        activity.findViewById<ImageView>(R.id.weather_icon)
            ?.setImageResource(if (Theme3D.on) Theme3D.weatherIcon(code) else icon(code))
        // Only the 3D card has these.
        if (current.has("apparent_temperature")) {
            text(R.id.w_feels, degrees(activity, current.getDouble("apparent_temperature")))
        }
        text(R.id.w_humidity, "%" + current.getInt("relative_humidity_2m"))
        text(R.id.w_rain, "%" + daily.getJSONArray("precipitation_probability_max").optInt(0))
        if (current.has("wind_speed_10m")) {
            text(R.id.w_wind, Units.speed(activity,
                Units.trip(activity, current.getDouble("wind_speed_10m").toFloat()).roundToInt().toString()))
        }
        text(R.id.sunrise, daily.getJSONArray("sunrise").getString(0).takeLast(5))
        text(R.id.sunset, daily.getJSONArray("sunset").getString(0).takeLast(5))
    }

    fun details(activity: Activity) {
        val data = data(activity) ?: return
        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.dialog_weather)
        dialog.window?.setBackgroundDrawableResource(R.drawable.dialog)
        fun text(id: Int, value: String) {
            dialog.findViewById<TextView>(id).text = value
        }
        val current = data.getJSONObject("current")
        val code = current.getInt("weather_code")
        text(R.id.title, prefs(activity).getString("city", null) ?: activity.getString(R.string.weather))
        dialog.findViewById<ImageView>(R.id.big_icon).setImageResource(icon(code))
        text(R.id.big_temp, degrees(activity, current.getDouble("temperature_2m")) + if (fahrenheit(activity)) "F" else "C")
        text(R.id.big_condition, activity.getString(condition(code)))
        text(R.id.big_details, activity.getString(R.string.feels) + " " + degrees(activity, current.getDouble("apparent_temperature")) +
            " · " + activity.getString(R.string.humidity) + " " + current.getInt("relative_humidity_2m") + "% · " +
            activity.getString(R.string.wind) + " " + Units.speed(activity, Units.trip(activity, current.getDouble("wind_speed_10m").toFloat()).roundToInt().toString()))

        val inflater = LayoutInflater.from(activity)
        val hourly = data.getJSONObject("hourly")
        val times = hourly.getJSONArray("time")
        // Times are local ISO text, so they sort as strings.
        val now = SimpleDateFormat("yyyy-MM-dd'T'HH:00", Locale.US).format(Date())
        val first = (0 until times.length()).firstOrNull { times.getString(it) >= now } ?: 0
        val hours = dialog.findViewById<LinearLayout>(R.id.hours)
        for (i in first until minOf(first + 8, times.length())) {
            val cell = inflater.inflate(R.layout.cell_hour, hours, false)
            cell.findViewById<TextView>(R.id.hour).text =
                if (i == first) activity.getString(R.string.now) else times.getString(i).takeLast(5)
            cell.findViewById<ImageView>(R.id.icon).setImageResource(icon(hourly.getJSONArray("weather_code").getInt(i)))
            cell.findViewById<TextView>(R.id.degrees).text = degrees(activity, hourly.getJSONArray("temperature_2m").getDouble(i))
            cell.findViewById<TextView>(R.id.chance).text = "☂ ${hourly.getJSONArray("precipitation_probability").optInt(i)}%"
            hours.addView(cell)
        }

        val daily = data.getJSONObject("daily")
        val dates = daily.getJSONArray("time")
        val days = dialog.findViewById<LinearLayout>(R.id.days)
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        for (i in 0 until dates.length()) {
            val row = inflater.inflate(R.layout.row_day, days, false)
            row.findViewById<TextView>(R.id.day).text =
                if (i == 0) activity.getString(R.string.today_label)
                else SimpleDateFormat("EEEE", Locale.getDefault()).format(parser.parse(dates.getString(i))!!)
            row.findViewById<ImageView>(R.id.icon).setImageResource(icon(daily.getJSONArray("weather_code").getInt(i)))
            row.findViewById<TextView>(R.id.chance).text = "☂ ${daily.getJSONArray("precipitation_probability_max").optInt(i)}%"
            row.findViewById<TextView>(R.id.range).text = degrees(activity, daily.getJSONArray("temperature_2m_max").getDouble(i)) +
                " / " + degrees(activity, daily.getJSONArray("temperature_2m_min").getDouble(i))
            days.addView(row)
        }
        dialog.findViewById<View>(R.id.close).background = Accent.shape(activity, Accent.color(activity), 22f)
        dialog.findViewById<View>(R.id.close).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }
}
