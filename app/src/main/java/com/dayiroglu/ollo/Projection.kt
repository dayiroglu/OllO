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

    private fun intent(context: Context, key: String = "projection") = prefs(context).getString(key, null)
        ?.let { context.packageManager.getLaunchIntentForPackage(it) }

    /** The package picked for this job, if it is still installed. */
    fun chosen(context: Context, key: String = "projection"): String? = intent(context, key)?.component?.packageName

    fun label(context: Context, key: String = "projection"): String? = intent(context, key)?.component?.let {
        context.packageManager.getActivityInfo(it, 0).loadLabel(context.packageManager).toString()
    }

    fun open(activity: Activity, key: String = "projection") {
        val intent = intent(activity, key)
        if (intent != null) activity.startActivity(intent) else choose(activity, key) { open(activity, key) }
    }

    fun choose(activity: Activity, key: String = "projection", done: () -> Unit) {
        val manager = activity.packageManager
        val apps = manager
            .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .filter { it.activityInfo.packageName != activity.packageName }
            .map { it.activityInfo.packageName to it.loadLabel(manager).toString() }
            .sortedBy { it.second.lowercase() }
        ListDialog.show(activity, R.string.choose_app, apps.map { it.second }) {
            prefs(activity).edit().putString(key, apps[it].first).apply()
            done()
        }
    }
}
