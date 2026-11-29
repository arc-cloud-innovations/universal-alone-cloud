package com.alone.backend

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Result wrapper for fail-safe backend operations.
 */
sealed class BackendResult<out T> {
    data class Success<out T>(val data: T) : BackendResult<T>()
    data class OfflineFallback(val message: String, val cause: Throwable? = null) : BackendResult<Nothing>()
}

data class BackendStatus(
    val status: String,
    val service: String,
    val version: String,
    val database: String,
    val activeClients: Int,
    val state: String,
    val brain: String
)

data class BackendCommandResponse(
    val command: String,
    val response: String,
    val state: String,
    val mode: String
)

interface BackendEventListener {
    fun onConnected()
    fun onEventReceived(event: String, payload: JSONObject)
    fun onDisconnected(reason: String)
    fun onError(error: Throwable)
}

/**
 * Robust, fail-safe HTTP and WebSocket client for communicating with the ALONE engine backend.
 * Default baseUrl targets https://aloneengine.vercel.app for cloud backend connection.
 */
class AloneBackendClient(
    var baseUrl: String = DEFAULT_BASE_URL,
    private val client: OkHttpClient = defaultHttpClient()
) {
    companion object {
        private const val TAG = "AloneBackendClient"
        const val DEFAULT_BASE_URL = "https://aloneengine.vercel.app"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        private fun defaultHttpClient(): OkHttpClient {
            return OkHttpClient.Builder()
                .connectTimeout(3, TimeUnit.SECONDS)
                .readTimeout(8, TimeUnit.SECONDS)
                .writeTimeout(5, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .build()
        }
    }

    var authToken: String? = null
    var clientSecret: String? = null
    var deviceId: String = "android-device-primary"

    private var webSocket: WebSocket? = null
    @Volatile var isConnected: Boolean = false
        private set

    /**
     * Checks backend connectivity and database health (/api/status or /health).
     */
    suspend fun checkStatus(): BackendResult<BackendStatus> = withContext(Dispatchers.IO) {
        val targetUrl = "${baseUrl.trimEnd('/')}/api/status"
        try {
            val reqBuilder = Request.Builder().url(targetUrl).get()
            authToken?.let { reqBuilder.addHeader("Authorization", "Bearer $it") }
            val request = reqBuilder.build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string() ?: ""
                    val json = JSONObject(body)
                    val status = BackendStatus(
                        status = json.optString("status", "online"),
                        service = json.optString("service", "ALONE AI Backend"),
                        version = json.optString("version", "3.0.0"),
                        database = json.optString("database", "unknown"),
                        activeClients = json.optInt("active_clients", 0),
                        state = json.optString("state", "READY"),
                        brain = json.optString("brain", "Online")
                    )
                    isConnected = true
                    Log.i(TAG, "Backend status check succeeded: $status")
                    BackendResult.Success(status)
                } else {
                    isConnected = false
                    Log.w(TAG, "Backend status returned HTTP ${response.code}")
                    BackendResult.OfflineFallback("Backend returned HTTP ${response.code}")
                }
            }
        } catch (e: Exception) {
            isConnected = false
            Log.w(TAG, "Backend unreachable at $targetUrl: ${e.message}. Falling back to local offline mode.")
            BackendResult.OfflineFallback("Backend offline at $targetUrl: ${e.message}", e)
        }
    }

    /**
     * Sends a command to the backend engine for autonomous execution and AI response.
     * Automatically signs outgoing payloads with HMAC-SHA256 if clientSecret is configured.
     */
    suspend fun sendCommand(commandText: String, speakAudio: Boolean = false): BackendResult<BackendCommandResponse> =
        withContext(Dispatchers.IO) {
            val targetUrl = "${baseUrl.trimEnd('/')}/command"
            try {
                val jsonPayload = JSONObject().apply {
                    put("command", commandText)
                    put("speak_audio", speakAudio)
                }
                val payloadString = jsonPayload.toString()
                val body = payloadString.toRequestBody(JSON_MEDIA)
                val reqBuilder = Request.Builder().url(targetUrl).post(body)

                authToken?.let {
                    reqBuilder.addHeader("Authorization", "Bearer $it")
                }

                clientSecret?.let { secret ->
                    val signed = com.alone.security.RequestSigner.sign(payloadString, secret)
                    reqBuilder.addHeader("x-alone-timestamp", signed.timestamp.toString())
                    reqBuilder.addHeader("x-alone-nonce", signed.nonce)
                    reqBuilder.addHeader("x-alone-signature", signed.signature)
                    reqBuilder.addHeader("x-alone-device-id", deviceId)
                }

                val request = reqBuilder.build()

                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val respStr = response.body?.string() ?: ""
                        val json = JSONObject(respStr)
                        val cmdResp = BackendCommandResponse(
                            command = json.optString("command", commandText),
                            response = json.optString("response", ""),
                            state = json.optString("state", "COMPLETE"),
                            mode = json.optString("mode", "standby")
                        )
                        BackendResult.Success(cmdResp)
                    } else {
                        Log.w(TAG, "Command execution failed with code ${response.code}")
                        BackendResult.OfflineFallback("Backend command failed with HTTP ${response.code}")
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error executing command against backend: ${e.message}. Falling back to on-device brain.")
                BackendResult.OfflineFallback("Backend execution unreachable: ${e.message}", e)
            }
        }

    /**
     * Sends a chat prompt to the backend brain (/brain/chat).
     */
    suspend fun queryChat(prompt: String): BackendResult<String> = withContext(Dispatchers.IO) {
        val targetUrl = "${baseUrl.trimEnd('/')}/brain/chat"
        try {
            val jsonPayload = JSONObject().apply {
                put("prompt", prompt)
            }
            val body = jsonPayload.toString().toRequestBody(JSON_MEDIA)
            val request = Request.Builder().url(targetUrl).post(body).build()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val respStr = response.body?.string() ?: ""
                    val json = JSONObject(respStr)
                    val reply = json.optString("response", json.optString("reply", ""))
                    BackendResult.Success(reply)
                } else {
                    BackendResult.OfflineFallback("Backend chat failed: HTTP ${response.code}")
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Backend chat offline: ${e.message}")
            BackendResult.OfflineFallback("Backend chat unreachable: ${e.message}", e)
        }
    }

    /**
     * Triggers the wake-word event on the backend (/wake/trigger).
     */
    suspend fun triggerWake(source: String = "android_client"): BackendResult<Boolean> = withContext(Dispatchers.IO) {
        val targetUrl = "${baseUrl.trimEnd('/')}/wake/trigger"
        try {
            val jsonPayload = JSONObject().apply {
                put("source", source)
            }
            val body = jsonPayload.toString().toRequestBody(JSON_MEDIA)
            val request = Request.Builder().url(targetUrl).post(body).build()

            client.newCall(request).execute().use { response ->
                BackendResult.Success(response.isSuccessful)
            }
        } catch (e: Exception) {
            BackendResult.OfflineFallback("Wake trigger failed: ${e.message}", e)
        }
    }

    /**
     * Opens a WebSocket connection to the backend (/ws) for realtime event push.
     */
    fun connectWebSocket(listener: BackendEventListener) {
        disconnectWebSocket()

        val wsUrl = baseUrl
            .replace("http://", "ws://")
            .replace("https://", "wss://")
            .trimEnd('/') + "/ws"

        Log.i(TAG, "Connecting WebSocket to $wsUrl")
        val request = Request.Builder().url(wsUrl).build()

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                isConnected = true
                Log.i(TAG, "WebSocket connected successfully to $wsUrl")
                listener.onConnected()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val json = JSONObject(text)
                    val event = json.optString("event", "message")
                    listener.onEventReceived(event, json)
                } catch (e: Exception) {
                    Log.w(TAG, "Error parsing WebSocket event: ${e.message}")
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                isConnected = false
                Log.i(TAG, "WebSocket closing: $reason (code $code)")
                listener.onDisconnected(reason)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                isConnected = false
                Log.w(TAG, "WebSocket failure: ${t.message}")
                listener.onError(t)
            }
        })
    }

    /**
     * Disconnects the active WebSocket if open.
     */
    fun disconnectWebSocket() {
        try {
            webSocket?.close(1000, "App closed")
        } catch (ignored: Exception) {
        } finally {
            webSocket = null
            isConnected = false
        }
    }
}
