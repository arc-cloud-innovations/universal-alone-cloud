package com.alone.device.files

import android.content.Context
import android.os.Environment
import com.alone.device.DeviceObservation
import java.io.File

/**
 * Controller for safe device file inspections (Downloads, Documents) (Section 9).
 */
class FileController(private val context: Context) {

    fun listDownloads(): List<String> {
        return try {
            val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (downloadDir != null && downloadDir.exists()) {
                downloadDir.listFiles()?.map { it.name }?.take(20) ?: emptyList()
            } else {
                emptyList()
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun inspectStorage(): DeviceObservation {
        val downloads = listDownloads()
        return DeviceObservation(
            success = true,
            details = "Found ${downloads.size} items in Downloads folder: ${downloads.take(5).joinToString(", ")}"
        )
    }
}
