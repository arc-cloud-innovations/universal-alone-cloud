package com.alone.nexus.client

import android.content.Context
import com.alone.nexus.model.MacPowerStatusResponse
import com.alone.nexus.model.OperationResponse
import com.alone.nexus.model.TrustedDevice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Narrow Integration Adapter for STONE Nexus 1.0 (Section 1 - Rule G & Section 12).
 *
 * CRITICAL RULE:
 * This adapter DELEGATES DIRECTLY to the existing StoneNexusClient connection.
 * It does NOT introduce any competing transport, authentication, or pairing protocol.
 */
class StoneNexusConnectionAdapter private constructor(private val context: Context) {

    internal val client = StoneNexusClient.getInstance(context)

    /**
     * Lists all authorized and connected devices from the existing registry.
     */
    fun getConnectedDevices(): List<TrustedDevice> {
        return client.registry.getAllDevices()
    }

    /**
     * Retrieves the primary active macOS device.
     */
    fun getActiveDevice(): TrustedDevice? {
        return client.registry.getActiveDevice()
            ?: client.registry.getAllDevices().firstOrNull { it.status == "ACTIVE" }
    }

    /**
     * Checks if a device is currently marked active in the registry.
     */
    fun isDeviceAuthorized(deviceId: String): Boolean {
        val dev = client.registry.getDevice(deviceId)
        return dev != null && dev.status == "ACTIVE"
    }

    /**
     * Queries battery, power state, and reachability using the existing pathway.
     */
    suspend fun getDeviceStatus(deviceId: String): Result<MacPowerStatusResponse> {
        return client.queryMacPowerState(deviceId)
    }

    /**
     * Executes an authorized operation on the connected Mac via the existing connection.
     */
    suspend fun executeAuthorizedTask(
        deviceId: String,
        capability: String,
        parameters: Map<String, Any?>? = null
    ): Result<OperationResponse> {
        return client.executeRemoteOperation(
            deviceId = deviceId,
            capability = capability,
            parameters = parameters
        )
    }

    /**
     * Creates or saves an authorized document/report on the connected Mac.
     */
    suspend fun createDocumentOnMac(
        deviceId: String,
        filename: String,
        content: String,
        folder: String? = null
    ): Result<OperationResponse> = withContext(Dispatchers.IO) {
        val params = mutableMapOf<String, Any?>(
            "filename" to filename,
            "content" to content
        )
        if (!folder.isNullOrBlank()) {
            params["folder"] = folder
        }
        // Use 30-second timeout for document creation (large content payloads)
        client.executeRemoteOperation(
            deviceId = deviceId,
            capability = "files.create_document",
            parameters = params,
            timeoutMs = 30_000L
        )
    }

    /**
     * Verifies observable postconditions of a file on the connected Mac.
     */
    suspend fun verifyFileOnMac(
        deviceId: String,
        path: String,
        expectedContains: String? = null
    ): Result<OperationResponse> = withContext(Dispatchers.IO) {
        val params = mutableMapOf<String, Any?>("path" to path)
        if (!expectedContains.isNullOrBlank()) {
            params["expectedContains"] = expectedContains
        }
        executeAuthorizedTask(
            deviceId = deviceId,
            capability = "files.verify_file",
            parameters = params
        )
    }

    /**
     * Reads permitted content from a file on the connected Mac.
     */
    suspend fun readFileOnMac(
        deviceId: String,
        path: String
    ): Result<OperationResponse> = withContext(Dispatchers.IO) {
        executeAuthorizedTask(
            deviceId = deviceId,
            capability = "files.read_file",
            parameters = mapOf("path" to path)
        )
    }

    /**
     * Posts a notification on the connected Mac.
     */
    suspend fun notifyMac(
        deviceId: String,
        title: String,
        message: String
    ): Result<OperationResponse> = withContext(Dispatchers.IO) {
        executeAuthorizedTask(
            deviceId = deviceId,
            capability = "mac.notify",
            parameters = mapOf("title" to title, "message" to message)
        )
    }

    companion object {
        @Volatile
        private var INSTANCE: StoneNexusConnectionAdapter? = null

        fun getInstance(context: Context): StoneNexusConnectionAdapter {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: StoneNexusConnectionAdapter(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
