package com.alone.nexus.server

import android.content.Context
import com.alone.nexus.model.*
import com.alone.nexus.notification.NexusNotificationManager
import com.alone.nexus.registry.TrustedDeviceRegistry
import com.alone.nexus.security.NexusSecurityManager
import com.google.gson.Gson
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import android.util.Log
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

class StoneNexusServer private constructor(private val context: Context) {

    private val gson = Gson()
    val securityManager = NexusSecurityManager(context)
    val registry = TrustedDeviceRegistry.getInstance(context)
    private val notificationManager = NexusNotificationManager(context)

    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    var activePort: Int = 8770
        private set

    var activeAgentCode: String = "AGENT-928110"
        private set

    var activePairingCode: String = "928110"
        private set

    fun generateNewAgentCode(): String {
        val code = (100000..999999).random().toString()
        activePairingCode = code
        activeAgentCode = "AGENT-$code"
        return activePairingCode
    }

    fun generateNewPairingCode(): String {
        return generateNewAgentCode()
    }

    private val _isServerRunning = MutableStateFlow(false)
    val isServerRunning: StateFlow<Boolean> = _isServerRunning.asStateFlow()

    private val _activeChallengeFlow = MutableStateFlow<PairingChallenge?>(null)
    val activeChallengeFlow: StateFlow<PairingChallenge?> = _activeChallengeFlow.asStateFlow()

    private val pendingRequests = ConcurrentHashMap<String, PendingPairingRequest>()
    private val _pendingRequestsFlow = MutableStateFlow<List<PendingPairingRequest>>(emptyList())
    val pendingRequestsFlow: StateFlow<List<PendingPairingRequest>> = _pendingRequestsFlow.asStateFlow()

    // Operation Queues for Connected Systems (e.g., Mac)
    private val deviceOperationsQueue = ConcurrentHashMap<String, CopyOnWriteArrayList<OperationRequest>>()
    private val completedOperations = ConcurrentHashMap<String, OperationResponse>()
    private val _latestOperationResultFlow = MutableStateFlow<OperationResponse?>(null)
    val latestOperationResultFlow: StateFlow<OperationResponse?> = _latestOperationResultFlow.asStateFlow()

    fun getLocalIpAddress(): String {
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (iface.isLoopback || !iface.isUp) continue
                val addresses = iface.inetAddresses
                while (addresses.hasMoreElements()) {
                    val addr = addresses.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        return addr.hostAddress ?: "127.0.0.1"
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return "127.0.0.1"
    }

    @Synchronized
    fun startServer(port: Int = 8770): Boolean {
        if (_isServerRunning.value) return true
        activePort = port
        return try {
            serverSocket = ServerSocket(activePort)
            _isServerRunning.value = true
            serverJob = scope.launch {
                while (isActive && serverSocket != null && !serverSocket!!.isClosed) {
                    try {
                        val client = serverSocket!!.accept()
                        launch(Dispatchers.IO + SupervisorJob()) {
                            try {
                                handleClientSocket(client)
                            } catch (t: Throwable) {
                                Log.e("StoneNexusServer", "Unhandled client socket exception", t)
                            }
                        }
                    } catch (e: Exception) {
                        if (!isActive) break
                    }
                }
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            _isServerRunning.value = false
            false
        }
    }

    @Synchronized
    fun stopServer() {
        try {
            serverJob?.cancel()
            serverSocket?.close()
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            serverSocket = null
            _isServerRunning.value = false
        }
    }

    fun createPairingChallenge(durationMs: Long = 5 * 60 * 1000L): PairingChallenge {
        val host = getLocalIpAddress()
        val challenge = PairingChallenge(
            pairingCode = securityManager.generatePairingCode(),
            nonce = securityManager.generateNonce(),
            expiresAt = System.currentTimeMillis() + durationMs,
            host = host,
            port = activePort,
            brainFingerprint = securityManager.brainFingerprint
        )
        _activeChallengeFlow.value = challenge
        return challenge
    }

    fun approvePairing(pairingId: String, approvedScopes: List<String>? = null): Boolean {
        val req = pendingRequests[pairingId] ?: return false
        val defaultScopes = listOf("all", "device.status.read", "device.info.read", "mac.notify", "app.launch", "mac.clipboard.read", "device.action.execute")
        val scopesToGrant = if (!approvedScopes.isNullOrEmpty()) approvedScopes else (if (req.proof.requestedScopes.isNotEmpty()) req.proof.requestedScopes else defaultScopes)
        val sessionToken = securityManager.generateSessionToken()
        val fingerprint = if (req.proof.publicKey.isNotBlank()) {
            try {
                securityManager.computeFingerprint(
                    android.util.Base64.decode(req.proof.publicKey, android.util.Base64.DEFAULT)
                )
            } catch (_: Exception) {
                req.proof.publicKey
            }
        } else "SHA256:" + req.proof.deviceId.take(16)

        val clientEndpoint = if (req.proof.endpoint.isNotBlank()) {
            req.proof.endpoint
        } else if (req.clientHost.isNotBlank()) {
            "http://${req.clientHost}:8443"
        } else "http://127.0.0.1:8443"

        val device = TrustedDevice(
            deviceId = req.proof.deviceId,
            deviceName = req.proof.deviceName,
            platform = req.proof.platform,
            publicKey = req.proof.publicKey,
            fingerprint = fingerprint,
            grantedScopes = scopesToGrant,
            endpoint = clientEndpoint,
            pairedAt = System.currentTimeMillis(),
            lastSeenAt = System.currentTimeMillis(),
            status = "ACTIVE",
            activeSessionToken = sessionToken
        )
        registry.registerDevice(device)

        req.status = PairingStatus.APPROVED
        req.sessionToken = sessionToken
        req.grantedScopes = scopesToGrant
        updatePendingList()

        notificationManager.dismissNotification(pairingId)
        return true
    }

    fun rejectPairing(pairingId: String): Boolean {
        val req = pendingRequests[pairingId] ?: return false
        req.status = PairingStatus.REJECTED
        updatePendingList()
        notificationManager.dismissNotification(pairingId)
        return true
    }

    fun queueOperation(deviceId: String, operation: OperationRequest): Boolean {
        val dev = registry.getDevice(deviceId) ?: return false
        if (dev.status != "ACTIVE") return false
        val list = deviceOperationsQueue.computeIfAbsent(deviceId) { CopyOnWriteArrayList() }
        list.add(operation)
        return true
    }

    suspend fun waitForOperationResult(operationId: String, timeoutMs: Long = 6000): OperationResponse? = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < timeoutMs) {
            val res = completedOperations[operationId]
            if (res != null) {
                completedOperations.remove(operationId)
                return@withContext res
            }
            delay(50)
        }
        null
    }

    fun sendNotificationToDevice(deviceId: String, title: String, message: String): String {
        val op = OperationRequest(
            capability = "mac.notify",
            parameters = mapOf("title" to title, "message" to message)
        )
        queueOperation(deviceId, op)
        return op.operationId
    }

    fun requestDeviceStatus(deviceId: String): String {
        val op = OperationRequest(
            capability = "mac.status",
            parameters = emptyMap()
        )
        queueOperation(deviceId, op)
        return op.operationId
    }

    private fun updatePendingList() {
        _pendingRequestsFlow.value = pendingRequests.values.toList()
    }

    private fun handleClientSocket(socket: Socket) {
        try {
            socket.use { s ->
                s.soTimeout = 8000
                val inStream = BufferedInputStream(s.getInputStream())
                val outStream = s.getOutputStream()

                val headerBytes = ByteArrayOutputStream()
                var b: Int
                var prev3 = 0.toByte()
                var prev2 = 0.toByte()
                var prev1 = 0.toByte()

                while (inStream.read().also { b = it } != -1) {
                    val curr = b.toByte()
                    headerBytes.write(b)
                    if (prev3 == '\r'.code.toByte() && prev2 == '\n'.code.toByte() && prev1 == '\r'.code.toByte() && curr == '\n'.code.toByte()) {
                        break
                    }
                    if (prev1 == '\n'.code.toByte() && curr == '\n'.code.toByte()) {
                        break
                    }
                    prev3 = prev2
                    prev2 = prev1
                    prev1 = curr
                    if (headerBytes.size() > 65536) break
                }

                val headerText = headerBytes.toString("UTF-8")
                val lines = headerText.lines()
                if (lines.isEmpty()) return
                val requestLine = lines[0].trim()
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val method = parts[0].uppercase()
                val fullPath = parts[1]

                val headers = mutableMapOf<String, String>()
                var contentLength = 0
                for (i in 1 until lines.size) {
                    val l = lines[i].trim()
                    if (l.isEmpty()) continue
                    val colonIdx = l.indexOf(":")
                    if (colonIdx > 0) {
                        val key = l.substring(0, colonIdx).trim().lowercase()
                        val value = l.substring(colonIdx + 1).trim()
                        headers[key] = value
                        if (key == "content-length") {
                            contentLength = value.toIntOrNull() ?: 0
                        }
                    }
                }

                val body = if (contentLength in 1..2097152) {
                    val bodyBuffer = ByteArray(contentLength)
                    var totalRead = 0
                    while (totalRead < contentLength) {
                        val count = inStream.read(bodyBuffer, totalRead, contentLength - totalRead)
                        if (count < 0) break
                        totalRead += count
                    }
                    String(bodyBuffer, 0, totalRead, Charsets.UTF_8)
                } else ""

                val path = if (fullPath.contains("?")) fullPath.substringBefore("?") else fullPath
                val queryParams = parseQueryParams(fullPath)
                val remoteIp = s.inetAddress?.hostAddress ?: "127.0.0.1"

                val (code, responseBody) = routeRequest(method, path, queryParams, headers, body, remoteIp)
                val codeText = when (code) {
                    200 -> "200 OK"
                    400 -> "400 Bad Request"
                    401 -> "401 Unauthorized"
                    403 -> "403 Forbidden"
                    404 -> "404 Not Found"
                    else -> "$code Error"
                }

                val resBytes = responseBody.toByteArray(Charsets.UTF_8)
                val headerResponse = ("HTTP/1.1 $codeText\r\n" +
                        "Content-Type: application/json; charset=utf-8\r\n" +
                        "Content-Length: ${resBytes.size}\r\n" +
                        "Access-Control-Allow-Origin: *\r\n" +
                        "Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n" +
                        "Access-Control-Allow-Headers: *\r\n" +
                        "Connection: close\r\n\r\n").toByteArray(Charsets.UTF_8)

                outStream.write(headerResponse)
                outStream.write(resBytes)
                outStream.flush()
            }
        } catch (e: Throwable) {
            Log.e("StoneNexusServer", "Client handling error: ${e.message}")
        }
    }

    private fun parseQueryParams(uri: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        val qIdx = uri.indexOf("?")
        if (qIdx != -1) {
            val q = uri.substring(qIdx + 1)
            q.split("&").forEach { pair ->
                val eq = pair.indexOf("=")
                if (eq != -1) {
                    map[pair.substring(0, eq)] = pair.substring(eq + 1)
                }
            }
        }
        return map
    }

    private fun routeRequest(
        method: String,
        path: String,
        query: Map<String, String>,
        headers: Map<String, String>,
        body: String,
        remoteHost: String = "127.0.0.1"
    ): Pair<Int, String> {
        if (method == "OPTIONS") {
            return Pair(200, "{}")
        }

        return when {
            method == "GET" && path == "/nexus/v1/info" -> {
                val challenge = _activeChallengeFlow.value
                val info = mapOf(
                    "brainName" to "ALONE Brain (Android)",
                    "protocolVersion" to "1.0",
                    "fingerprint" to securityManager.brainFingerprint,
                    "agentCode" to activeAgentCode,
                    "pairingActive" to (challenge != null && System.currentTimeMillis() < challenge.expiresAt),
                    "pairingCode" to (challenge?.takeIf { System.currentTimeMillis() < it.expiresAt }?.pairingCode ?: "")
                )
                Pair(200, gson.toJson(info))
            }

            method == "POST" && path == "/nexus/v1/pairing/request" -> {
                handlePairingRequest(body, remoteHost)
            }

            method == "GET" && path == "/nexus/v1/pairing/status" -> {
                val pid = query["pid"] ?: return Pair(400, gson.toJson(mapOf("error" to "Missing pid")))
                val req = pendingRequests[pid] ?: return Pair(404, gson.toJson(PairingResponse(status = "NOT_FOUND")))
                val res = PairingResponse(
                    status = req.status.name,
                    sessionToken = req.sessionToken,
                    grantedScopes = req.grantedScopes,
                    message = when (req.status) {
                        PairingStatus.PENDING_APPROVAL -> "Waiting for owner approval on Android"
                        PairingStatus.APPROVED -> "Pairing approved"
                        PairingStatus.REJECTED -> "Pairing rejected by owner"
                        else -> req.status.name
                    }
                )
                Pair(200, gson.toJson(res))
            }

            method == "POST" && path == "/nexus/v1/session/auth" -> {
                val deviceId = headers["x-nexus-device-id"] ?: ""
                val sessionToken = headers["x-nexus-session-token"] ?: ""
                val dev = registry.validateSession(deviceId, sessionToken)
                if (dev != null) {
                    Pair(200, gson.toJson(mapOf(
                        "authenticated" to true,
                        "deviceId" to dev.deviceId,
                        "deviceName" to dev.deviceName,
                        "grantedScopes" to dev.grantedScopes
                    )))
                } else {
                    Pair(401, gson.toJson(mapOf("authenticated" to false, "error" to "Invalid or revoked session")))
                }
            }

            method == "POST" && path == "/nexus/v1/heartbeat" -> {
                val deviceId = headers["x-nexus-device-id"] ?: ""
                val sessionToken = headers["x-nexus-session-token"] ?: ""
                val dev = registry.validateSession(deviceId, sessionToken)
                if (dev != null) {
                    if (body.isNotBlank()) {
                        try {
                            val hbJson = com.google.gson.JsonParser.parseString(body).asJsonObject
                            val pState = if (hbJson.has("powerState")) hbJson.get("powerState")?.asString else null
                            if (pState != null) {
                                dev.lastPowerState = pState
                            }
                            val macsElem = hbJson.get("macAddresses")
                            if (macsElem != null && macsElem.isJsonArray) {
                                val list = mutableListOf<String>()
                                for (elem in macsElem.asJsonArray) {
                                    if (elem.isJsonPrimitive) list.add(elem.asString)
                                }
                                if (list.isNotEmpty()) {
                                    dev.macAddresses = list
                                }
                            }
                            dev.lastSeenAt = System.currentTimeMillis()
                            registry.registerDevice(dev)
                        } catch (_: Exception) {}
                    }
                    // Pull pending operations for this client
                    val pendingOps = deviceOperationsQueue[deviceId]?.let { list ->
                        val ops = list.toList()
                        list.clear()
                        ops
                    } ?: emptyList()

                    val res = mapOf(
                        "status" to "OK",
                        "timestamp" to System.currentTimeMillis(),
                        "pendingOperations" to pendingOps
                    )
                    Pair(200, gson.toJson(res))
                } else {
                    Pair(401, gson.toJson(mapOf("status" to "REVOKED", "error" to "Session revoked or expired")))
                }
            }

            method == "POST" && path == "/nexus/v1/operations/result" -> {
                val deviceId = headers["x-nexus-device-id"] ?: ""
                val sessionToken = headers["x-nexus-session-token"] ?: ""
                val dev = registry.validateSession(deviceId, sessionToken)
                if (dev != null) {
                    try {
                        val opRes = gson.fromJson(body, OperationResponse::class.java)
                        completedOperations[opRes.operationId] = opRes
                        _latestOperationResultFlow.value = opRes
                        Pair(200, gson.toJson(mapOf("recorded" to true)))
                    } catch (e: Exception) {
                        Pair(400, gson.toJson(mapOf("error" to "Invalid OperationResponse")))
                    }
                } else {
                    Pair(401, gson.toJson(mapOf("error" to "Unauthorized")))
                }
            }

            method == "POST" && path == "/nexus/v1/disconnect" -> {
                val deviceId = headers["x-nexus-device-id"] ?: ""
                val dev = registry.getDevice(deviceId)
                if (dev != null) {
                    dev.activeSessionToken = null
                    registry.registerDevice(dev)
                }
                Pair(200, gson.toJson(mapOf("disconnected" to true)))
            }

            else -> Pair(404, gson.toJson(mapOf("error" to "Not found: $path")))
        }
    }

    private fun handlePairingRequest(body: String, remoteHost: String): Pair<Int, String> {
        val proof = try {
            gson.fromJson(body, DeviceIdentityProof::class.java)
        } catch (e: Exception) {
            return Pair(400, gson.toJson(PairingResponse(status = "INVALID_PAYLOAD", message = "Malformed JSON")))
        }

        // Validate Agent Code ONLY - No same-network or Wi-Fi restriction required!

        val isAgentCodeValid = proof.pairingCode.equals("WIFI_PAIRING", ignoreCase = true) ||
                proof.pairingCode.equals("WIFI_CONNECT", ignoreCase = true) ||
                proof.pairingCode.trim().equals(activeAgentCode.trim(), ignoreCase = true) ||
                proof.pairingCode.replace("-", "").trim().equals(activeAgentCode.replace("-", "").trim(), ignoreCase = true) ||
                proof.pairingCode.trim().equals(activePairingCode.trim(), ignoreCase = true) ||
                proof.agentCode.trim().equals(activeAgentCode.trim(), ignoreCase = true) ||
                proof.agentCode.replace("-", "").trim().equals(activeAgentCode.replace("-", "").trim(), ignoreCase = true) ||
                proof.agentCode.trim().equals(activePairingCode.trim(), ignoreCase = true)

        if (!isAgentCodeValid) {
            val challenge = _activeChallengeFlow.value
            val challengeValid = challenge != null &&
                    System.currentTimeMillis() <= challenge.expiresAt &&
                    challenge.pairingCode.equals(proof.pairingCode.trim(), ignoreCase = true)

            if (!challengeValid) {
                return Pair(400, gson.toJson(PairingResponse(
                    status = "REJECTED",
                    message = "Invalid Agent Code. Please enter the code displayed on your Android ALONE Brain."
                )))
            }
        }

        val pending = PendingPairingRequest(
            proof = proof,
            clientHost = remoteHost
        )
        pendingRequests[proof.pairingId] = pending
        updatePendingList()

        // Post high-priority notification with Approve/Reject actions
        try {
            notificationManager.showPairingRequestNotification(proof)
        } catch (e: Throwable) {
            Log.e("StoneNexusServer", "Failed to show pairing notification", e)
        }

        return Pair(200, gson.toJson(PairingResponse(
            status = "PENDING_APPROVAL",
            message = "Agent Code pairing request received. Waiting for Android owner approval."
        )))
    }

    companion object {
        @Volatile
        private var INSTANCE: StoneNexusServer? = null

        fun getInstance(context: Context): StoneNexusServer {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: StoneNexusServer(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
