package com.alone.actions

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SystemInfoAction(private val context: Context? = null) {

    fun execute(query: String = ""): ActionResult {
        val manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
        val model = Build.MODEL
        val androidVersion = Build.VERSION.RELEASE
        val sdkInt = Build.VERSION.SDK_INT

        val summary = "You are using a $manufacturer $model running Android $androidVersion (API $sdkInt). ALONE Assistant is active."

        return ActionResult(
            success = true,
            action = "SYSTEM_INFO",
            message = summary
        )
    }

    fun getBatteryInfo(): ActionResult {
        val ifilter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val batteryStatus = context?.registerReceiver(null, ifilter)
        val level = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else 100

        return ActionResult(
            success = true,
            action = "BATTERY_INFO",
            message = "Your battery is currently at $pct percent."
        )
    }

    fun getTimeInfo(): ActionResult {
        val sdf = SimpleDateFormat("h:mm a", Locale.getDefault())
        val currentTime = sdf.format(Date())
        return ActionResult(
            success = true,
            action = "TIME_INFO",
            message = "The current time is $currentTime."
        )
    }
}
