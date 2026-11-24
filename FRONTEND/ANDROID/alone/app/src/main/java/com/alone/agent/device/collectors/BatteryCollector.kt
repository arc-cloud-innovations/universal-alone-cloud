package com.alone.agent.device.collectors

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import com.alone.agent.device.model.BatteryInfo
import com.alone.agent.device.model.DataResult

/**
 * 15.6 Battery Boundary
 * Collects real battery metrics using Android BatteryManager and sticky ACTION_BATTERY_CHANGED broadcast.
 * Never invents missing values or replaces missing values with 0.
 */
class BatteryCollector(private val context: Context) {

    fun collect(): DataResult<BatteryInfo> {
        val batteryIntent = try {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        } catch (e: Exception) {
            null
        }

        if (batteryIntent == null) {
            return DataResult.notAvailable("Battery status broadcast unavailable.")
        }

        // Percentage
        val level = batteryIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = batteryIntent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val percentage: Int? = if (level >= 0 && scale > 0) {
            (level * 100) / scale
        } else {
            null
        }

        // Charging status
        val statusInt = batteryIntent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val isCharging = statusInt == BatteryManager.BATTERY_STATUS_CHARGING ||
                statusInt == BatteryManager.BATTERY_STATUS_FULL

        val status = when (statusInt) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "CHARGING"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "DISCHARGING"
            BatteryManager.BATTERY_STATUS_FULL -> "FULL"
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "NOT_CHARGING"
            else -> "UNKNOWN"
        }

        // Power Source / Plugged
        val pluggedInt = batteryIntent.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)
        val powerSource = when (pluggedInt) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "WIRELESS"
            0 -> "BATTERY"
            else -> "UNKNOWN"
        }

        // Health
        val healthInt = batteryIntent.getIntExtra(BatteryManager.EXTRA_HEALTH, -1)
        val health = when (healthInt) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "GOOD"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "OVERHEAT"
            BatteryManager.BATTERY_HEALTH_DEAD -> "DEAD"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "OVER_VOLTAGE"
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "UNSPECIFIED_FAILURE"
            BatteryManager.BATTERY_HEALTH_COLD -> "COLD"
            else -> "UNKNOWN"
        }

        // Temperature (tenth of a degree Celsius if present)
        val rawTemp = batteryIntent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val temperature: Double? = if (rawTemp != Int.MIN_VALUE && rawTemp != 0) {
            rawTemp / 10.0
        } else {
            null
        }

        // Voltage (mV)
        val rawVoltage = batteryIntent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, Int.MIN_VALUE)
        val voltage: Int? = if (rawVoltage != Int.MIN_VALUE && rawVoltage > 0) {
            rawVoltage
        } else {
            null
        }

        // Current (microamperes) via BatteryManager property if supported
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val currentNow: Int? = try {
            val cur = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
            if (cur != null && cur != Int.MIN_VALUE) cur else null
        } catch (e: Exception) {
            null
        }

        val batteryInfo = BatteryInfo(
            percentage = percentage,
            isCharging = isCharging,
            status = status,
            powerSource = powerSource,
            health = health,
            temperature = temperature,
            voltage = voltage,
            currentNowMicroamperes = currentNow
        )

        return if (percentage != null) {
            DataResult.success(batteryInfo)
        } else {
            DataResult.limited(batteryInfo, "Battery percentage could not be determined.")
        }
    }
}
