package com.dayiroglu.ollo

import android.app.Activity
import android.app.Dialog
import android.content.res.ColorStateList
import android.view.View
import android.view.Window
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import kotlin.math.min

/** Turns cockpit pages on and off; one of them always stays. */
object CardDialog {
    fun show(activity: Activity, done: () -> Unit) {
        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.dialog_cards)
        dialog.window?.setBackgroundDrawableResource(R.drawable.dialog)
        val accent = Accent.color(activity)
        dialog.findViewById<View>(R.id.underline).background = Accent.shape(activity, accent, 2f)

        val rows = dialog.findViewById<LinearLayout>(R.id.rows)
        val density = activity.resources.displayMetrics.density
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        val tint = ColorStateList(states, intArrayOf(accent, activity.getColor(R.color.muted)))
        val on = Look.cards(activity)
        Look.CARDS.forEachIndexed { index, name ->
            val row = Switch(activity).apply {
                setText(name)
                textSize = 14f
                setTextColor(activity.getColor(R.color.text))
                isChecked = on[index]
                thumbTintList = tint
                trackTintList = tint
                minHeight = (44 * density).toInt()
                setOnCheckedChangeListener { button, checked ->
                    if (!checked && on.count { it } == 1 && on[index]) {
                        button.isChecked = true
                        Toast.makeText(activity, R.string.card_keep_one, Toast.LENGTH_SHORT).show()
                    } else {
                        on[index] = checked
                        Look.setCard(activity, index, checked)
                    }
                }
            }
            rows.addView(row, LinearLayout.LayoutParams(-1, -2))
        }

        fun title(text: Int) = rows.addView(TextView(activity).apply {
            setText(text)
            textSize = 12f
            setTextColor(activity.getColor(R.color.muted))
            setPadding(0, (14 * density).toInt(), 0, (4 * density).toInt())
        })
        if (Theme3D.chosen(activity) || Scene.chosen(activity)) {
            title(R.string.card_motion)
            val group = RadioGroup(activity)
            Look.MOTIONS.forEachIndexed { index, name ->
                group.addView(RadioButton(activity).apply {
                    id = View.generateViewId()
                    setText(name)
                    textSize = 14f
                    setTextColor(activity.getColor(R.color.text))
                    buttonTintList = tint
                    minHeight = (40 * density).toInt()
                    isChecked = Look.motion(activity) == index
                    setOnClickListener { Look.setMotion(activity, index) }
                }, RadioGroup.LayoutParams(-1, -2))
            }
            rows.addView(group, LinearLayout.LayoutParams(-1, -2))
        }

        title(R.string.card_map)
        rows.addView(Switch(activity).apply {
            setText(R.string.map_reveal)
            textSize = 14f
            setTextColor(activity.getColor(R.color.text))
            isChecked = Look.prefs(activity).getInt(MapPage.REVEAL, 1) == 1
            thumbTintList = tint
            trackTintList = tint
            minHeight = (44 * density).toInt()
            setOnCheckedChangeListener { _, checked ->
                Look.prefs(activity).edit().putInt(MapPage.REVEAL, if (checked) 1 else 0).apply()
            }
        }, LinearLayout.LayoutParams(-1, -2))

        dialog.findViewById<TextView>(R.id.ok).apply {
            background = Accent.shape(activity, accent, 30f)
            setOnClickListener { dialog.dismiss() }
        }
        dialog.setOnDismissListener { done() }
        dialog.show()
        val screen = activity.resources.displayMetrics
        dialog.window?.setLayout(min(screen.widthPixels * 0.92f, 440 * density).toInt(), -2)
    }
}
