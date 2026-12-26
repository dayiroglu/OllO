package com.dayiroglu.ollo

import android.app.Activity
import android.content.Context
import android.content.Intent

/**
 * Android Auto / CarPlay on head units comes from vendor apps with no common API,
 * so the driver picks that app once.
 */
object Projection {
    private fun prefs(context: Context) =
        context.getSharedPreferences(SettingsActivity.PREFS, Context.MODE_PRIVATE)

    private fun intent(context: Context) = prefs(context).getString("projection", null)
        ?.let { context.packageManager.getLaunchIntentForPackage(it) }

    fun label(context: Context): String? = intent(context)?.component?.let {
        context.packageManager.getActivityInfo(it, 0).loadLabel(context.packageManager).toString()
    }

    fun open(activity: Activity) {
        val intent = intent(activity)
        if (intent != null) activity.startActivity(intent) else choose(activity) { open(activity) }
    }

    fun choose(activity: Activity, done: () -> Unit) {
        val manager = activity.packageManager
        val apps = manager
            .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .filter { it.activityInfo.packageName != activity.packageName }
            .map { it.activityInfo.packageName to it.loadLabel(manager).toString() }
            .sortedBy { it.second.lowercase() }
        ListDialog.show(activity, R.string.choose_app, apps.map { it.second }) {
            prefs(activity).edit().putString("projection", apps[it].first).apply()
            done()
        }
    }
}
