package com.alone.agent.device.collectors

import android.app.ActivityManager
import android.content.Context
import com.alone.agent.device.model.DataResult
import com.alone.agent.device.model.MemoryInfoData

/**
 * 15.7 RAM Boundary
 * Uses ActivityManager.getMemoryInfo to expose system RAM statistics.
 * Does not claim per-process memory unless supported.
 */
class MemoryCollector(private val context: Context) {

    fun collect(): DataResult<MemoryInfoData> {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return DataResult.notAvailable("ActivityManager is not available.")

        return try {
            val memoryInfo = ActivityManager.MemoryInfo()
            activityManager.getMemoryInfo(memoryInfo)

            val total = memoryInfo.totalMem
            val available = memoryInfo.availMem
            val used = total - available

            val data = MemoryInfoData(
                totalRamBytes = total,
                availableRamBytes = available,
                usedRamBytes = used,
                isLowMemory = memoryInfo.lowMemory,
                thresholdBytes = memoryInfo.threshold
            )
            DataResult.success(data)
        } catch (e: Exception) {
            DataResult.failed("Failed to read system memory: ${e.message}")
        }
    }
}
