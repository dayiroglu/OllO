package com.dayiroglu.ollo

import android.app.Activity
import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.view.Window
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** The two looks with their pictures, and the unlocking of the 3D one. */
object ThemePicker {
    const val PICK_KEY = 35
    private var dialog: Dialog? = null

    fun show(activity: Activity) {
        val unlocked = License.unlocked(activity)
        val three = Theme3D.chosen(activity)
        card(activity, R.id.theme_classic_card, !three)
        card(activity, R.id.theme_three_card, three)
        fun status(id: Int, selected: Boolean, other: Int) {
            activity.findViewById<TextView>(id).apply {
                setText(if (selected) R.string.theme_selected else other)
                setTextColor(if (selected) Accent.color(activity) else activity.getColor(R.color.muted))
            }
        }
        status(R.id.theme_classic_status, !three, R.string.theme_free)
        status(R.id.theme_three_status, three, if (unlocked) R.string.theme_unlocked else R.string.theme_locked)
        val donate = activity.findViewById<View>(R.id.theme_donate)
        donate.visibility = if (unlocked) View.GONE else View.VISIBLE
        donate.background = Accent.shape(activity, Accent.color(activity), 22f)
        donate.setOnClickListener { unlock(activity) }

        activity.findViewById<View>(R.id.theme_classic_card).setOnClickListener { pick(activity, false) }
        activity.findViewById<View>(R.id.theme_three_card).setOnClickListener {
            if (unlocked) pick(activity, true) else unlock(activity)
        }
    }

    private fun card(activity: Activity, id: Int, selected: Boolean) {
        activity.findViewById<LinearLayout>(id).background = Accent.shape(
            activity, activity.getColor(R.color.card_fill), 20f,
            if (selected) Accent.color(activity) else activity.getColor(R.color.line_card), if (selected) 2.5f else 1f
        )
    }

    private fun pick(activity: Activity, three: Boolean) {
        Theme3D.choose(activity, three)
        show(activity)
    }

    private fun unlock(activity: Activity) {
        val window = Dialog(activity)
        window.requestWindowFeature(Window.FEATURE_NO_TITLE)
        window.setContentView(R.layout.dialog_unlock)
        window.window?.setBackgroundDrawableResource(R.drawable.dialog)
        val code = License.code(activity)
        window.findViewById<TextView>(R.id.unlock_code).apply {
            text = code
            setOnClickListener {
                (activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                    .setPrimaryClip(ClipData.newPlainText("OllO", code))
                Toast.makeText(activity, R.string.copied, Toast.LENGTH_SHORT).show()
            }
        }
        val input = window.findViewById<EditText>(R.id.unlock_key)
        window.findViewById<View>(R.id.unlock_open).apply {
            background = Accent.shape(activity, Accent.color(activity), 22f)
            setOnClickListener { use(activity, input.text.toString()) }
        }
        window.findViewById<View>(R.id.unlock_file).setOnClickListener {
            try {
                activity.startActivityForResult(
                    Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), PICK_KEY
                )
            } catch (e: Exception) {
                Toast.makeText(activity, R.string.not_found, Toast.LENGTH_SHORT).show()
            }
        }
        dialog = window
        window.setOnDismissListener { dialog = null }
        window.show()
    }

    /** A key kept in a small file, for head units where typing it is a chore. */
    fun picked(activity: Activity, uri: Uri) {
        val text = try {
            activity.contentResolver.openInputStream(uri)?.use {
                val buffer = ByteArray(512)
                val length = it.read(buffer)
                String(buffer, 0, length.coerceAtLeast(0))
            }
        } catch (e: Exception) {
            null
        }
        use(activity, text.orEmpty())
    }

    private fun use(activity: Activity, key: String) {
        if (!License.unlock(activity, key)) {
            Toast.makeText(activity, R.string.unlock_bad, Toast.LENGTH_LONG).show()
            return
        }
        dialog?.dismiss()
        Toast.makeText(activity, R.string.unlock_done, Toast.LENGTH_LONG).show()
        pick(activity, true)
    }
}
