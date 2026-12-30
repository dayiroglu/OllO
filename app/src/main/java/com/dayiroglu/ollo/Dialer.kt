package com.dayiroglu.ollo

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.telephony.TelephonyManager
import android.widget.Toast

/**
 * A phone calls by itself. A head unit cannot: its calls go over Bluetooth through the
 * maker's own app, so there the driver is taken to that app.
 */
object Dialer {
    private fun canPhone(context: Context): Boolean {
        if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) return false
        val phone = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return false
        return phone.isVoiceCapable && phone.simState == TelephonyManager.SIM_STATE_READY
    }

    fun call(activity: Activity, number: String?) {
        val target = number?.takeIf { it.isNotEmpty() }?.let { Uri.fromParts("tel", it, null) }
        try {
            if (canPhone(activity)) {
                val direct = activity.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
                val action = if (target != null && direct) Intent.ACTION_CALL else Intent.ACTION_DIAL
                activity.startActivity(Intent(action, target))
            } else car(activity, target)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(activity, R.string.not_found, Toast.LENGTH_SHORT).show()
        } catch (e: SecurityException) {
            Toast.makeText(activity, R.string.not_found, Toast.LENGTH_SHORT).show()
        }
    }

    /** The car's phone app, with the number filled in when that app takes one. */
    private fun car(activity: Activity, target: Uri?) {
        val chosen = Projection.chosen(activity, "car_phone")
        if (chosen != null && target != null) {
            val dial = Intent(Intent.ACTION_DIAL, target).setPackage(chosen)
            if (dial.resolveActivity(activity.packageManager) != null) {
                activity.startActivity(dial)
                return
            }
        }
        Projection.open(activity, "car_phone")
    }
}
