package com.dayiroglu.ollo

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.GridView
import android.widget.TextView

/** All launchable apps in a grid. */
class AppsActivity : Activity() {
    companion object {
        const val COLUMNS = "drawer_columns"
        const val ICON = "drawer_icon"
    }

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Look.wrap(base))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(query, 0)
            .filter { it.activityInfo.packageName != packageName }
            .map { it to it.loadLabel(packageManager).toString() }
            .sortedBy { it.second.lowercase() }

        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()

        val grid = GridView(this).apply {
            val columns = Look.prefs(this@AppsActivity).getInt(COLUMNS, 0)
            val side = intArrayOf(44, 56, 72)[Look.prefs(this@AppsActivity).getInt(ICON, 1).coerceIn(0, 2)]
            numColumns = if (columns == 0) GridView.AUTO_FIT else columns
            columnWidth = dp(side + 40)
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            verticalSpacing = dp(16)
            setPadding(dp(16), dp(16), dp(16), dp(16))
            clipToPadding = false
            adapter = object : BaseAdapter() {
                override fun getCount() = apps.size
                override fun getItem(position: Int) = apps[position]
                override fun getItemId(position: Int) = position.toLong()
                override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                    val view = convertView as? TextView ?: TextView(this@AppsActivity).apply {
                        gravity = Gravity.CENTER_HORIZONTAL
                        maxLines = 2
                        textSize = 13f
                        setTextColor(getColor(R.color.text))
                    }
                    val (info, label) = apps[position]
                    val icon = info.loadIcon(packageManager)
                    // Many columns on a narrow screen leave less room than the chosen size.
                    val room = if (columns == 0 || parent.width == 0) dp(side)
                    else (parent.width - dp(32)) / columns - dp(8)
                    val size = minOf(dp(side), room)
                    icon.setBounds(0, 0, size, size)
                    view.setCompoundDrawables(null, icon, null, null)
                    view.text = label
                    return view
                }
            }
            setOnItemClickListener { _, _, position, _ -> launch(apps[position].first) }
        }
        setContentView(grid)
    }

    private fun launch(info: ResolveInfo) {
        val name = ComponentName(info.activityInfo.packageName, info.activityInfo.name)
        startActivity(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        finish()
    }
}
