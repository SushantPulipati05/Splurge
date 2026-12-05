package dev.sushnt.splurge.sms

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings

/**
 * Many phones (Xiaomi, Oppo, Vivo, Realme, OnePlus, Samsung) stop apps that aren't open from
 * receiving SMS to save battery. Letting Splurge skip battery optimisation fixes that.
 */
object BackgroundAccess {
    fun isAllowed(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    /** Shows Android's "Let Splurge run in the background?" prompt, or the battery settings list if that's not available. */
    @SuppressLint("BatteryLife")
    fun request(context: Context) {
        val ask = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
        val list = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        for (intent in listOf(ask, list)) {
            if (runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
        }
    }
}
