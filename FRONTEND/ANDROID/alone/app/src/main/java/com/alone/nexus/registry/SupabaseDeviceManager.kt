package com.alone.nexus.registry

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.alone.auth.SupabaseAuthManager
import com.alone.auth.SupabaseUser
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

data class PendingCloudEnrollment(
    @SerializedName("id") val id: String = "",
    @SerializedName("user_id") val userId: String = "",
    @SerializedName("requesting_device_id") val requestingDeviceId: String = "",
    @SerializedName("requesting_device_name") val requestingDeviceName: String = "",
    @SerializedName("platform") val platform: String = "macos",
    @SerializedName("target_primary_device_id") val targetPrimaryDeviceId: String? = null,
    @SerializedName("status") val status: String = "pending",
    @SerializedName("created_at") val createdAt: String? = null,
    @SerializedName("expires_at") val expiresAt: String? = null
)

data class CloudAuthorizedDevice(
    @SerializedName("id") val id: String = "",
    @SerializedName("user_id") val userId: String = "",
    @SerializedName("device_id") val deviceId: String = "",
    @SerializedName("device_name") val deviceName: String = "",
    @SerializedName("platform") val platform: String = "",
    @SerializedName("device_role") val deviceRole: String = "agent",
    @SerializedName("authorization_status") val authorizationStatus: String = "pending",
    @SerializedName("approved_by_device_id") val approvedByDeviceId: String? = null,
    @SerializedName("created_at") val createdAt: String? = null,
    @SerializedName("approved_at") val approvedAt: String? = null,
    @SerializedName("last_seen_at") val lastSeenAt: String? = null,
    @SerializedName("revoked_at") val revokedAt: String? = null,
    @SerializedName("metadata") val metadata: Map<String, Any?>? = null
)

class SupabaseDeviceManager private constructor(private val context: Context) {

    companion object {
        private const val TAG = "SupabaseDeviceManager"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        const val DEFAULT_OWNER_ID = "734e3bdb-6ba7-4390-b3eb-21ef7fe0fef0"

        @Volatile
        private var instance: SupabaseDeviceManager? = null

        fun getInstance(context: Context): SupabaseDeviceManager {
            return instance ?: synchronized(this) {
                instance ?: SupabaseDeviceManager(context.applicationContext).also { instance = it }
            }
        }
    }

    private val authManager = SupabaseAuthManager.getInstance(context)
    private val gson = Gson()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    val androidDeviceId: String by lazy {
        val raw = try {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        } catch (_: Exception) { null }
        if (!raw.isNullOrBlank()) {
            "android-${raw.take(12)}"
        } else {
            val prefs = context.getSharedPreferences("alone_device_prefs", Context.MODE_PRIVATE)
            var stored = prefs.getString("android_device_id", null)
            if (stored.isNullOrBlank()) {
                stored = "android-${UUID.randomUUID().toString().take(12)}"
                prefs.edit().putString("android_device_id", stored).apply()
            }
            stored
        }
    }

    val androidDeviceName: String by lazy {
        val manufacturer = Build.MANUFACTURER.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        val model = Build.MODEL
        if (model.startsWith(manufacturer, ignoreCase = true)) {
            model
        } else {
            "$manufacturer $model"
        }
    }

    private val _pendingEnrollmentsFlow = MutableStateFlow<List<PendingCloudEnrollment>>(emptyList())
    val pendingEnrollmentsFlow: StateFlow<List<PendingCloudEnrollment>> = _pendingEnrollmentsFlow.asStateFlow()

    private val _cloudDevicesFlow = MutableStateFlow<List<CloudAuthorizedDevice>>(emptyList())
    val cloudDevicesFlow: StateFlow<List<CloudAuthorizedDevice>> = _cloudDevicesFlow.asStateFlow()

    init {
        startSyncLoop()
    }

    private fun getAuthHeaders(user: SupabaseUser?): Pair<String, String> {
        val rawToken = user?.accessToken ?: ""
        val isJwt = rawToken.split(".").size == 3
        val bearerToken = if (isJwt) rawToken else authManager.anonKey
        return Pair(authManager.anonKey, bearerToken)
    }

    private fun startSyncLoop() {
        scope.launch {
            while (isActive) {
                try {
                    registerPrimaryDevice()
                    fetchPendingEnrollments()
                    fetchCloudDevices()
                } catch (e: Exception) {
                    Log.e(TAG, "Sync loop error: ${e.message}")
                }
                delay(3500) // Poll every 3.5 seconds
            }
        }
    }

    // MARK: - Register Android as Primary Device
    suspend fun registerPrimaryDevice(): Result<Boolean> = withContext(Dispatchers.IO) {
        val user = authManager.getCurrentUser()
        val userId = user?.id ?: DEFAULT_OWNER_ID

        try {
            val (apiKey, bearer) = getAuthHeaders(user)
            val url = "${authManager.supabaseUrl}/rest/v1/rpc/register_device"
            val bodyObj = JSONObject().apply {
                put("p_device_id", androidDeviceId)
                put("p_device_name", androidDeviceName)
                put("p_platform", "android")
                put("p_device_role", "primary")
                put("p_public_key", "ECDSA_P256_ANDROID_BRAIN")
                put("p_user_id", userId)
                put("p_metadata", JSONObject().apply {
                    put("model", Build.MODEL)
                    put("manufacturer", Build.MANUFACTURER)
                    put("sdk", Build.VERSION.SDK_INT)
                })
            }

            val request = Request.Builder()
                .url(url)
                .post(bodyObj.toString().toRequestBody(JSON_MEDIA))
                .header("apikey", apiKey)
                .header("Authorization", "Bearer $bearer")
                .header("Content-Type", "application/json")
                .build()

            val response = httpClient.newCall(request).execute()
            if (response.isSuccessful) {
                Log.d(TAG, "Android primary device registered successfully in Supabase.")
                Result.success(true)
            } else {
                val err = response.body?.string() ?: ""
                Log.w(TAG, "registerPrimaryDevice failed: $err")
                Result.failure(Exception("Registration failed: $err"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "registerPrimaryDevice error", e)
            Result.failure(e)
        }
    }

    // MARK: - Fetch Pending Enrollment Requests
    suspend fun fetchPendingEnrollments(): Result<List<PendingCloudEnrollment>> = withContext(Dispatchers.IO) {
        val user = authManager.getCurrentUser()
        val userId = user?.id ?: DEFAULT_OWNER_ID

        try {
            val (apiKey, bearer) = getAuthHeaders(user)
            val url = "${authManager.supabaseUrl}/rest/v1/rpc/get_user_pending_enrollments"
            val bodyObj = JSONObject().apply {
                put("p_user_id", userId)
            }

            val request = Request.Builder()
                .url(url)
                .post(bodyObj.toString().toRequestBody(JSON_MEDIA))
                .header("apikey", apiKey)
                .header("Authorization", "Bearer $bearer")
                .header("Content-Type", "application/json")
                .build()

            val response = httpClient.newCall(request).execute()
            if (response.isSuccessful) {
                val bodyStr = response.body?.string() ?: "[]"
                val type = object : TypeToken<List<PendingCloudEnrollment>>() {}.type
                val list: List<PendingCloudEnrollment> = gson.fromJson(bodyStr, type) ?: emptyList()
                _pendingEnrollmentsFlow.value = list
                Result.success(list)
            } else {
                Result.failure(Exception("Fetch enrollments failed: ${response.code}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // MARK: - Fetch All Cloud Authorized Devices
    suspend fun fetchCloudDevices(): Result<List<CloudAuthorizedDevice>> = withContext(Dispatchers.IO) {
        val user = authManager.getCurrentUser()
        val userId = user?.id ?: DEFAULT_OWNER_ID

        try {
            val (apiKey, bearer) = getAuthHeaders(user)
            val url = "${authManager.supabaseUrl}/rest/v1/rpc/get_user_authorized_devices"
            val bodyObj = JSONObject().apply {
                put("p_user_id", userId)
            }

            val request = Request.Builder()
                .url(url)
                .post(bodyObj.toString().toRequestBody(JSON_MEDIA))
                .header("apikey", apiKey)
                .header("Authorization", "Bearer $bearer")
                .header("Content-Type", "application/json")
                .build()

            val response = httpClient.newCall(request).execute()
            if (response.isSuccessful) {
                val bodyStr = response.body?.string() ?: "[]"
                val type = object : TypeToken<List<CloudAuthorizedDevice>>() {}.type
                val list: List<CloudAuthorizedDevice> = gson.fromJson(bodyStr, type) ?: emptyList()
                _cloudDevicesFlow.value = list
                syncToTrustedRegistry(list)
                Result.success(list)
            } else {
                Result.failure(Exception("Fetch cloud devices failed: ${response.code}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun syncToTrustedRegistry(cloudDevices: List<CloudAuthorizedDevice>) {
        try {
            val registry = TrustedDeviceRegistry.getInstance(context)
            for (cloudDev in cloudDevices) {
                if (cloudDev.deviceRole == "primary") continue
                if (cloudDev.authorizationStatus == "authorized") {
                    val existing = registry.getDevice(cloudDev.deviceId)
                    val endpoint = existing?.endpoint?.takeIf { it.isNotBlank() } ?: "http://192.168.1.6:8443"
                    val trusted = com.alone.nexus.model.TrustedDevice(
                        deviceId = cloudDev.deviceId,
                        deviceName = cloudDev.deviceName.ifBlank { "ALONE macOS Agent" },
                        platform = cloudDev.platform.ifBlank { "macos" },
                        publicKey = cloudDev.deviceId,
                        fingerprint = cloudDev.deviceId,
                        grantedScopes = listOf(
                            "TASK_EXECUTION", "SYSTEM_CONTROL", "FILE_ACCESS", "AUDIO_STREAMING",
                            "device.status.read", "mac.status", "mac.info", "mac.notify", "app.launch"
                        ),
                        endpoint = endpoint,
                        pairedAt = existing?.pairedAt ?: System.currentTimeMillis(),
                        lastSeenAt = System.currentTimeMillis(),
                        status = "ACTIVE",
                        activeSessionToken = existing?.activeSessionToken ?: "cloud_auth_${cloudDev.deviceId}",
                        macAddresses = existing?.macAddresses ?: emptyList(),
                        lastPowerState = "AWAKE"
                    )
                    registry.registerDevice(trusted)
                } else if (cloudDev.authorizationStatus == "revoked") {
                    registry.revokeDevice(cloudDev.deviceId)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "syncToTrustedRegistry error", e)
        }
    }

    // MARK: - Approve Device Enrollment
    suspend fun approveDevice(requestingDeviceId: String): Result<Boolean> = withContext(Dispatchers.IO) {
        val user = authManager.getCurrentUser()
        if (user == null) {
            return@withContext Result.failure(IllegalStateException("Not authenticated"))
        }

        try {
            val (apiKey, bearer) = getAuthHeaders(user)
            val url = "${authManager.supabaseUrl}/rest/v1/rpc/approve_device_enrollment"
            val bodyObj = JSONObject().apply {
                put("p_requesting_device_id", requestingDeviceId)
                put("p_approver_device_id", androidDeviceId)
                put("p_user_id", user.id)
            }

            val request = Request.Builder()
                .url(url)
                .post(bodyObj.toString().toRequestBody(JSON_MEDIA))
                .header("apikey", apiKey)
                .header("Authorization", "Bearer $bearer")
                .header("Content-Type", "application/json")
                .build()

            var response = httpClient.newCall(request).execute()
            if (!response.isSuccessful) {
                // Fallback to atomic accept_and_authorize_connection RPC which registers Android primary and authorizes Mac
                val fallbackUrl = "${authManager.supabaseUrl}/rest/v1/rpc/accept_and_authorize_connection"
                val fallbackBody = JSONObject().apply {
                    put("p_mac_device_id", requestingDeviceId)
                    put("p_android_device_id", androidDeviceId)
                    put("p_android_device_name", androidDeviceName)
                    put("p_user_id", user.id)
                }
                val fallbackReq = Request.Builder()
                    .url(fallbackUrl)
                    .post(fallbackBody.toString().toRequestBody(JSON_MEDIA))
                    .header("apikey", apiKey)
                    .header("Authorization", "Bearer $bearer")
                    .header("Content-Type", "application/json")
                    .build()
                response = httpClient.newCall(fallbackReq).execute()
            }

            if (response.isSuccessful) {
                Log.d(TAG, "Device $requestingDeviceId approved successfully in Supabase.")
                fetchPendingEnrollments()
                fetchCloudDevices()
                Result.success(true)
            } else {
                val err = response.body?.string() ?: ""
                Log.e(TAG, "approveDevice failed: $err")
                Result.failure(Exception("Approve failed: $err"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "approveDevice error", e)
            Result.failure(e)
        }
    }

    // MARK: - Reject Device Enrollment
    suspend fun rejectDevice(requestingDeviceId: String): Result<Boolean> = withContext(Dispatchers.IO) {
        val user = authManager.getCurrentUser()
        if (user == null) {
            return@withContext Result.failure(IllegalStateException("Not authenticated"))
        }

        try {
            val (apiKey, bearer) = getAuthHeaders(user)
            val url = "${authManager.supabaseUrl}/rest/v1/rpc/reject_device_enrollment"
            val bodyObj = JSONObject().apply {
                put("p_requesting_device_id", requestingDeviceId)
                put("p_approver_device_id", androidDeviceId)
                put("p_user_id", user.id)
            }

            val request = Request.Builder()
                .url(url)
                .post(bodyObj.toString().toRequestBody(JSON_MEDIA))
                .header("apikey", apiKey)
                .header("Authorization", "Bearer $bearer")
                .header("Content-Type", "application/json")
                .build()

            val response = httpClient.newCall(request).execute()
            if (response.isSuccessful) {
                fetchPendingEnrollments()
                fetchCloudDevices()
                Result.success(true)
            } else {
                val err = response.body?.string() ?: ""
                Result.failure(Exception("Reject failed: $err"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // MARK: - Revoke Device Authorization
    suspend fun revokeDevice(targetDeviceId: String): Result<Boolean> = withContext(Dispatchers.IO) {
        val user = authManager.getCurrentUser()
        if (user == null) {
            return@withContext Result.failure(IllegalStateException("Not authenticated"))
        }

        try {
            val (apiKey, bearer) = getAuthHeaders(user)
            val url = "${authManager.supabaseUrl}/rest/v1/rpc/revoke_device_authorization"
            val bodyObj = JSONObject().apply {
                put("p_target_device_id", targetDeviceId)
                put("p_actor_device_id", androidDeviceId)
                put("p_user_id", user.id)
            }

            val request = Request.Builder()
                .url(url)
                .post(bodyObj.toString().toRequestBody(JSON_MEDIA))
                .header("apikey", apiKey)
                .header("Authorization", "Bearer $bearer")
                .header("Content-Type", "application/json")
                .build()

            val response = httpClient.newCall(request).execute()
            if (response.isSuccessful) {
                Log.d(TAG, "Device $targetDeviceId revoked successfully.")
                fetchCloudDevices()
                Result.success(true)
            } else {
                val err = response.body?.string() ?: ""
                Result.failure(Exception("Revoke failed: $err"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // MARK: - Check Device Authorization Status in Supabase
    suspend fun checkDeviceAuthorizationStatus(deviceId: String): String = withContext(Dispatchers.IO) {
        val user = authManager.getCurrentUser() ?: return@withContext "unauthenticated"
        try {
            val (apiKey, bearer) = getAuthHeaders(user)
            val url = "${authManager.supabaseUrl}/rest/v1/rpc/get_device_authorization_status"
            val bodyObj = JSONObject().apply {
                put("p_device_id", deviceId)
                put("p_user_id", user.id)
            }
            val request = Request.Builder()
                .url(url)
                .post(bodyObj.toString().toRequestBody(JSON_MEDIA))
                .header("apikey", apiKey)
                .header("Authorization", "Bearer $bearer")
                .header("Content-Type", "application/json")
                .build()

            val response = httpClient.newCall(request).execute()
            if (response.isSuccessful) {
                val bodyStr = response.body?.string() ?: ""
                val json = JSONObject(bodyStr)
                json.optString("status", "unknown")
            } else {
                "unknown"
            }
        } catch (e: Exception) {
            "error"
        }
    }

    // MARK: - Log Device Security Event in Supabase Cloud Audit Logs
    suspend fun logDeviceSecurityEvent(
        action: String,
        status: String = "success",
        targetDeviceId: String? = null,
        targetPlatform: String? = null,
        eventCategory: String = "security",
        severity: String = "info",
        details: JSONObject = JSONObject()
    ): Boolean = withContext(Dispatchers.IO) {
        val user = authManager.getCurrentUser() ?: return@withContext false
        try {
            val (apiKey, bearer) = getAuthHeaders(user)
            val url = "${authManager.supabaseUrl}/rest/v1/rpc/log_device_security_event"
            val bodyObj = JSONObject().apply {
                put("p_action", action)
                put("p_status", status)
                put("p_actor_device_id", androidDeviceId)
                if (targetDeviceId != null) put("p_target_device_id", targetDeviceId)
                put("p_actor_platform", "android")
                if (targetPlatform != null) put("p_target_platform", targetPlatform)
                put("p_event_category", eventCategory)
                put("p_severity", severity)
                put("p_details", details)
                put("p_user_id", user.id)
            }
            val request = Request.Builder()
                .url(url)
                .post(bodyObj.toString().toRequestBody(JSON_MEDIA))
                .header("apikey", apiKey)
                .header("Authorization", "Bearer $bearer")
                .header("Content-Type", "application/json")
                .build()

            val response = httpClient.newCall(request).execute()
            response.isSuccessful
        } catch (_: Exception) {
            false
        }
    }

    // MARK: - Post Cloud Task to Supabase
    suspend fun postCloudTask(
        targetDeviceId: String,
        taskType: String,
        payload: Map<String, Any?> = emptyMap()
    ): Result<String> = withContext(Dispatchers.IO) {
        val user = authManager.getCurrentUser()
            ?: return@withContext Result.failure(IllegalStateException("Not authenticated"))

        try {
            val (apiKey, bearer) = getAuthHeaders(user)
            val url = "${authManager.supabaseUrl}/rest/v1/rpc/post_cloud_task"
            val bodyObj = JSONObject().apply {
                put("p_target_device_id", targetDeviceId)
                put("p_task_type", taskType)
                put("p_payload", JSONObject(payload))
                put("p_source_device_id", androidDeviceId)
                put("p_user_id", user.id)
            }

            val request = Request.Builder()
                .url(url)
                .post(bodyObj.toString().toRequestBody(JSON_MEDIA))
                .header("apikey", apiKey)
                .header("Authorization", "Bearer $bearer")
                .header("Content-Type", "application/json")
                .build()

            val response = httpClient.newCall(request).execute()
            if (response.isSuccessful) {
                val bodyStr = response.body?.string() ?: ""
                val json = JSONObject(bodyStr)
                val taskId = json.optString("task_id", "")
                if (taskId.isNotBlank()) {
                    Result.success(taskId)
                } else {
                    Result.failure(Exception("Missing task_id in response: $bodyStr"))
                }
            } else {
                val err = response.body?.string() ?: ""
                Result.failure(Exception("post_cloud_task failed: $err"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // MARK: - Poll Cloud Task Result
    suspend fun waitForCloudTaskResult(
        taskId: String,
        timeoutMs: Long = 5000
    ): Result<Map<String, Any?>> = withContext(Dispatchers.IO) {
        val user = authManager.getCurrentUser()
            ?: return@withContext Result.failure(IllegalStateException("Not authenticated"))

        val deadline = System.currentTimeMillis() + timeoutMs
        val (apiKey, bearer) = getAuthHeaders(user)
        val url = "${authManager.supabaseUrl}/rest/v1/cloud_tasks?id=eq.$taskId&select=id,status,result,error_message"

        while (System.currentTimeMillis() < deadline) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .get()
                    .header("apikey", apiKey)
                    .header("Authorization", "Bearer $bearer")
                    .header("Accept", "application/json")
                    .build()

                val response = httpClient.newCall(request).execute()
                if (response.isSuccessful) {
                    val bodyStr = response.body?.string() ?: "[]"
                    val arr = org.json.JSONArray(bodyStr)
                    if (arr.length() > 0) {
                        val taskObj = arr.getJSONObject(0)
                        val status = taskObj.optString("status", "pending")
                        if (status == "completed") {
                            val resObj = taskObj.optJSONObject("result")
                            val resultMap = mutableMapOf<String, Any?>()
                            if (resObj != null) {
                                val keys = resObj.keys()
                                while (keys.hasNext()) {
                                    val k = keys.next()
                                    resultMap[k] = resObj.get(k)
                                }
                            }
                            return@withContext Result.success(resultMap)
                        } else if (status == "failed") {
                            val errMsg = taskObj.optString("error_message", "Task failed on remote Mac")
                            return@withContext Result.failure(Exception(errMsg))
                        }
                    }
                }
            } catch (_: Exception) {}
            delay(500)
        }
        Result.failure(Exception("Cloud task timed out"))
    }
}
