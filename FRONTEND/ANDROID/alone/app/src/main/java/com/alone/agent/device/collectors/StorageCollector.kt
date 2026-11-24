package com.alone.agent.device.collectors

import android.os.Environment
import android.os.StatFs
import com.alone.agent.device.model.DataResult
import com.alone.agent.device.model.StorageInfoData

/**
 * 15.8 Storage Boundary
 * Uses StatFs on internal data directory for storage metrics.
 * Strictly avoids scanning user media, photos, videos, or private files.
 */
class StorageCollector {

    fun collect(): DataResult<StorageInfoData> {
        return try {
            val path = Environment.getDataDirectory()
            val stat = StatFs(path.path)

            val blockSize = stat.blockSizeLong
            val totalBlocks = stat.blockCountLong
            val availableBlocks = stat.availableBlocksLong

            val totalBytes = totalBlocks * blockSize
            val availableBytes = availableBlocks * blockSize
            val usedBytes = totalBytes - availableBytes

            val data = StorageInfoData(
                totalBytes = totalBytes,
                availableBytes = availableBytes,
                usedBytes = usedBytes
            )
            DataResult.success(data)
        } catch (e: Exception) {
            DataResult.failed("Failed to query filesystem storage: ${e.message}")
        }
    }
}
