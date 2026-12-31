package com.dayiroglu.ollo

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import java.text.SimpleDateFormat
import java.util.Date
import java.util.IllformedLocaleException
import java.util.Locale
import org.json.JSONObject

/** Mode, text size and the other appearance choices. */
object Look {
    const val MODE = "theme_mode"
    const val TEXT = "text_size"
    const val CLOCK = "clock_format"
    const val ICONS = "status_icons"
    const val LANGUAGE = "language"

    /** The languages of the app after "as the device". */
    val LANGUAGES = listOf("", "en", "tr", "es", "hi", "ru", "fr", "de", "ar", "it")

    fun language(context: Context) = prefs(context).getString(LANGUAGE, "").orEmpty()

    const val DARK = 0
    const val LIGHT = 1
    const val AUTO = 2

    /** The cockpit pages in their order. */
    private const val MOTION = "card_motion"
    /** Ways of changing cards; the place in the list is what [CockpitPager.motion] takes. */
    val MOTIONS = listOf(R.string.motion_plain, R.string.motion_slide, R.string.motion_depth, R.string.motion_drum)

    fun motion(context: Context) = prefs(context).getInt(MOTION, CockpitPager.SLIDE).coerceIn(0, MOTIONS.size - 1)

    fun setMotion(context: Context, value: Int) = prefs(context).edit().putInt(MOTION, value).apply()

    val CARDS = listOf(
        R.string.card_clock, R.string.card_music, R.string.card_radio, R.string.card_phone,
        R.string.card_fuel, R.string.card_web, R.string.card_map
    )

    fun cards(context: Context) = BooleanArray(CARDS.size) { prefs(context).getBoolean("card_$it", true) }

    fun setCard(context: Context, index: Int, on: Boolean) = prefs(context).edit().putBoolean("card_$index", on).apply()

    fun prefs(context: Context) = context.getSharedPreferences(SettingsActivity.PREFS, Context.MODE_PRIVATE)

    fun mode(context: Context) = prefs(context).getInt(MODE, if (prefs(context).getBoolean("light", false)) LIGHT else DARK)

    fun isLight(context: Context) = when (mode(context)) {
        DARK -> false
        LIGHT -> true
        AUTO -> daytime(context)
        // Follow the screen; some head units switch it with the headlights.
        else -> context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK != Configuration.UI_MODE_NIGHT_YES
    }

    /** Between sunrise and sunset, from the last forecast. */
    private fun daytime(context: Context): Boolean {
        var rise = "07:00"
        var set = "19:00"
        try {
            val data = context.getSharedPreferences("weather", Context.MODE_PRIVATE).getString("data", null)
            val daily = JSONObject(data!!).getJSONObject("daily")
            rise = daily.getJSONArray("sunrise").getString(0).takeLast(5)
            set = daily.getJSONArray("sunset").getString(0).takeLast(5)
        } catch (e: Exception) {
            // No forecast yet.
        }
        val now = SimpleDateFormat("HH:mm", Locale.US).format(Date())
        return now >= rise && now < set
    }

    /** The dock button: always to the other of dark and light. */
    fun toggle(context: Context) =
        prefs(context).edit().putInt(MODE, if (isLight(context)) DARK else LIGHT).apply()

    /** Changes when the home screen has to be rebuilt. */
    fun signature(context: Context) = prefs(context).let {
        listOf(language(context), mode(context), it.getInt(TEXT, 1), it.getInt(Accent.KEY, 0), it.getInt(CLOCK, 0),
            it.getBoolean(ICONS, true), SettingsActivity.dockSide(context), cards(context).joinToString(), Dock.signature(context), Theme3D.chosen(context), Scene.signature(context), Weather.signature(context), Units.signature(context)).joinToString()
    }

    fun wrap(base: Context): Context {
        val configuration = Configuration(base.resources.configuration)
        @Suppress("DEPRECATION")
        val device = Resources.getSystem().configuration.let {
            if (Build.VERSION.SDK_INT >= 24) it.locales[0] else it.locale
        }
        val code = language(base)
        // The country stays the device's: it decides units and nearby news stations.
        var locale = if (code.isEmpty()) device else Locale(code, device.country)
        // Arabic keeps the digits 0-9, the ones on the dashboard and the road signs.
        val arabic = locale.language == "ar"
        if (arabic) locale = Locale.forLanguageTag("ar-u-nu-latn").let {
            try {
                Locale.Builder().setLocale(it).setRegion(device.country).build()
            } catch (e: IllformedLocaleException) {
                it
            }
        }
        Locale.setDefault(locale)
        if (code.isNotEmpty() || arabic) configuration.setLocale(locale)
        // The dashboard already scales to the screen, so system enlargement is limited.
        val size = floatArrayOf(0.9f, 1f, 1.08f, 1.16f)[prefs(base).getInt(TEXT, 1).coerceIn(0, 3)]
        configuration.fontScale = configuration.fontScale.coerceAtMost(1.1f) * size
        val night = if (isLight(base)) Configuration.UI_MODE_NIGHT_NO else Configuration.UI_MODE_NIGHT_YES
        configuration.uiMode = configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv() or night
        return base.createConfigurationContext(configuration)
    }
}
