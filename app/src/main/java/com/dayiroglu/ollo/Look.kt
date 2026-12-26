package com.dayiroglu.ollo

import android.content.Context
import android.content.res.Configuration

/** Dark or light, and a limit on text enlargement: the dashboard already scales to the screen. */
object Look {
    private const val LIGHT = "light"

    private fun prefs(context: Context) = context.getSharedPreferences(SettingsActivity.PREFS, Context.MODE_PRIVATE)

    fun isLight(context: Context) = prefs(context).getBoolean(LIGHT, false)

    fun toggle(context: Context) = prefs(context).edit().putBoolean(LIGHT, !isLight(context)).apply()

    fun wrap(base: Context): Context {
        val configuration = Configuration(base.resources.configuration)
        configuration.fontScale = configuration.fontScale.coerceAtMost(1.1f)
        val night = if (isLight(base)) Configuration.UI_MODE_NIGHT_NO else Configuration.UI_MODE_NIGHT_YES
        configuration.uiMode = configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv() or night
        return base.createConfigurationContext(configuration)
    }
}
