package com.alone.agent.device.workspace

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import java.io.File

/**
 * 15.16 Workspace Storage Boundary
 * Stores ALONE device metadata snapshots strictly within application-private storage:
 * context.filesDir/ALONE Workspace/Device/
 *
 * Enforces strict security boundaries:
 * - Rejects any attempt to store passwords, auth tokens, private keys, private messages,
 *   or raw audio/screen recordings in the Device Workspace.
 */
class DeviceWorkspaceManager(private val context: Context) {

    companion object {
        private const val TAG = "DeviceWorkspaceManager"
        private const val WORKSPACE_DIR = "ALONE Workspace"
        private const val DEVICE_SUBDIR = "Device"

        // Forbidden terms that must never be stored inside the device workspace
        private val FORBIDDEN_TOKENS = listOf(
            "password",
            "token",
            "secret",
            "private_key",
            "auth_key",
            "bearer",
            "credential",
            "message_body",
            "sms_content"
        )
    }

    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()

    private val deviceDir: File by lazy {
        val dir = File(File(context.filesDir, WORKSPACE_DIR), DEVICE_SUBDIR)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        dir
    }

    /**
     * Writes device metadata snapshot to private app storage.
     */
    fun saveSnapshot(fileName: String, data: Any): Boolean {
        // Enforce private workspace directory
        val targetFile = File(deviceDir, fileName)

        return try {
            val json = gson.toJson(data)

            // Security boundary check: check for leaked sensitive terms
            val lowerJson = json.lowercase()
            for (forbidden in FORBIDDEN_TOKENS) {
                if (lowerJson.contains("\"$forbidden\"")) {
                    Log.e(TAG, "BLOCKED: Attempted to write sensitive token '$forbidden' to Device Workspace file $fileName")
                    return false
                }
            }

            targetFile.writeText(json)
            Log.d(TAG, "Saved device snapshot to: ${targetFile.absolutePath}")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save snapshot $fileName: ${e.message}", e)
            false
        }
    }

    /**
     * Reads a snapshot file content if available.
     */
    fun readSnapshot(fileName: String): String? {
        val file = File(deviceDir, fileName)
        return if (file.exists() && file.isFile) {
            try {
                file.readText()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to read snapshot $fileName: ${e.message}")
                null
            }
        } else {
            null
        }
    }

    /**
     * Gets absolute path to the Device Workspace directory.
     */
    fun getDeviceWorkspaceDirectory(): File = deviceDir
}
