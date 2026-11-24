package com.alone.nexus.registry

import android.content.Context
import com.alone.nexus.model.TrustedDevice
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class TrustedDeviceRegistry private constructor(private val context: Context) {

    private val gson = Gson()
    private val storageFile = File(context.filesDir, "alone_nexus_trusted_devices.json")
    private val devicesMap = ConcurrentHashMap<String, TrustedDevice>()

    private val _devicesFlow = MutableStateFlow<List<TrustedDevice>>(emptyList())
    val devicesFlow: StateFlow<List<TrustedDevice>> = _devicesFlow.asStateFlow()

    init {
        loadDevices()
    }

    private fun loadDevices() {
        try {
            if (storageFile.exists()) {
                val json = storageFile.readText()
                val type = object : TypeToken<List<TrustedDevice>>() {}.type
                val list: List<TrustedDevice> = gson.fromJson(json, type) ?: emptyList()
                devicesMap.clear()
                list.forEach { devicesMap[it.deviceId] = it }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        _devicesFlow.value = devicesMap.values.toList()
    }

    private fun saveDevices() {
        try {
            val list = devicesMap.values.toList()
            val json = gson.toJson(list)
            storageFile.writeText(json)
            _devicesFlow.value = list
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun getAllDevices(): List<TrustedDevice> {
        if (devicesMap.values.none { it.status == "ACTIVE" }) {
            syncFromCloud()
        }
        return devicesMap.values.toList()
    }

    fun getDevice(deviceId: String): TrustedDevice? {
        val dev = devicesMap[deviceId]
        if (dev != null) return dev
        syncFromCloud()
        return devicesMap[deviceId]
    }

    fun getActiveDevice(): TrustedDevice? {
        val active = devicesMap.values.firstOrNull { it.status == "ACTIVE" }
        if (active != null) return active
        syncFromCloud()
        return devicesMap.values.firstOrNull { it.status == "ACTIVE" }
    }

    fun syncFromCloud() {
        try {
            val supabaseManager = SupabaseDeviceManager.getInstance(context)
            val cloudList = supabaseManager.cloudDevicesFlow.value
            var updated = false
            for (cloudDev in cloudList) {
                if (cloudDev.deviceRole == "primary") continue
                if (cloudDev.authorizationStatus == "authorized") {
                    val existing = devicesMap[cloudDev.deviceId]
                    if (existing == null) {
                        val newDev = TrustedDevice(
                            deviceId = cloudDev.deviceId,
                            deviceName = cloudDev.deviceName.ifBlank { "ALONE macOS Agent" },
                            platform = cloudDev.platform.ifBlank { "macos" },
                            publicKey = cloudDev.deviceId,
                            fingerprint = cloudDev.deviceId,
                            grantedScopes = listOf(
                                "TASK_EXECUTION", "SYSTEM_CONTROL", "FILE_ACCESS", "AUDIO_STREAMING",
                                "device.status.read", "mac.status", "mac.info", "mac.notify", "app.launch"
                            ),
                            endpoint = "http://192.168.1.6:8443",
                            pairedAt = System.currentTimeMillis(),
                            lastSeenAt = System.currentTimeMillis(),
                            status = "ACTIVE",
                            activeSessionToken = "cloud_authorized_${cloudDev.deviceId}",
                            lastPowerState = "AWAKE"
                        )
                        devicesMap[cloudDev.deviceId] = newDev
                        updated = true
                    } else if (existing.status != "ACTIVE") {
                        existing.status = "ACTIVE"
                        if (existing.endpoint.isBlank()) {
                            existing.endpoint = "http://192.168.1.6:8443"
                        }
                        devicesMap[cloudDev.deviceId] = existing
                        updated = true
                    }
                } else if (cloudDev.authorizationStatus == "revoked") {
                    val existing = devicesMap[cloudDev.deviceId]
                    if (existing != null && existing.status == "ACTIVE") {
                        existing.status = "REVOKED"
                        devicesMap[cloudDev.deviceId] = existing
                        updated = true
                    }
                }
            }
            if (updated) {
                saveDevices()
            }
        } catch (_: Exception) {}
    }

    fun registerDevice(device: TrustedDevice) {
        devicesMap[device.deviceId] = device
        saveDevices()
    }

    fun updateDeviceScopes(deviceId: String, scopes: List<String>) {
        devicesMap[deviceId]?.let {
            it.grantedScopes = scopes
            it.lastSeenAt = System.currentTimeMillis()
            saveDevices()
        }
    }

    fun revokeDevice(deviceId: String) {
        devicesMap[deviceId]?.let {
            it.status = "REVOKED"
            it.activeSessionToken = null
            saveDevices()
        }
    }

    fun removeDevice(deviceId: String) {
        devicesMap.remove(deviceId)
        saveDevices()
    }

    fun updateSession(deviceId: String, token: String) {
        devicesMap[deviceId]?.let {
            it.activeSessionToken = token
            it.lastSeenAt = System.currentTimeMillis()
            saveDevices()
        }
    }

    fun validateSession(deviceId: String, token: String): TrustedDevice? {
        val dev = devicesMap[deviceId] ?: return null
        if (dev.status != "ACTIVE") return null
        if (dev.activeSessionToken != token) return null
        dev.lastSeenAt = System.currentTimeMillis()
        saveDevices()
        return dev
    }

    /**
     * Default-Deny Authorization Check:
     * Device must be present, ACTIVE, and explicitly granted the requested scope.
     */
    fun isAuthorized(deviceId: String, requiredScope: String): Boolean {
        val dev = devicesMap[deviceId] ?: return false
        if (dev.status != "ACTIVE") return false
        return dev.grantedScopes.contains(requiredScope)
    }

    companion object {
        @Volatile
        private var INSTANCE: TrustedDeviceRegistry? = null

        fun getInstance(context: Context): TrustedDeviceRegistry {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: TrustedDeviceRegistry(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
