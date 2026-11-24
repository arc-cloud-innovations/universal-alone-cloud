package com.alone.nexus.model

import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.annotations.SerializedName
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/**
 * Payload generated and displayed as a QR code by external device agents (macOS, Windows, etc.)
 * The Android ALONE Brain is the ONLY device that scans this QR code.
 */
data class NexusQrPayload(
    @SerializedName("protocol") val protocolField: String? = null,
    @SerializedName("proto") val protoField: String? = null,
    @SerializedName("version") val version: String? = "1.0",
    @SerializedName("deviceId") val deviceId: String = "",
    @SerializedName("deviceName") val deviceName: String = "",
    @SerializedName("platform") val platformField: String? = null,
    @SerializedName("deviceType") val deviceTypeField: String? = null,
    @SerializedName("endpoints") val endpoints: List<String> = emptyList(),
    @SerializedName("port") val port: Int? = null,
    @SerializedName("sessionId") val sessionId: String = "",
    @SerializedName("nonce") val nonce: String? = null,
    @SerializedName("fingerprint") val fingerprintField: String? = null,
    @SerializedName("capabilities") val capabilitiesList: List<String>? = null,
    @SerializedName("caps") val capsList: List<String>? = null,
    @SerializedName("createdAt") val createdAt: Long = System.currentTimeMillis(),
    @SerializedName("expiresAt") val expiresAt: Long = 0L
) {
    val proto: String get() = protocolField ?: protoField ?: "STONE_NEXUS"
    val deviceType: String get() = platformField ?: deviceTypeField ?: "macOS"
    val caps: List<String> get() = capabilitiesList ?: capsList ?: emptyList()
    val fingerprint: String get() = fingerprintField ?: ""

    fun isExpired(): Boolean = expiresAt > 0 && System.currentTimeMillis() > expiresAt

    fun isValid(): Boolean {
        val p = proto
        val isProtoValid = p.contains("stone", ignoreCase = true) || p.contains("nexus", ignoreCase = true) || p.contains("alone", ignoreCase = true)
        return isProtoValid &&
                deviceId.isNotBlank() &&
                endpoints.isNotEmpty() &&
                sessionId.isNotBlank() &&
                !isExpired()
    }

    val primaryEndpoint: String?
        get() = endpoints.firstOrNull()

    companion object {
        private val gson = Gson()

        private fun parseTimestamp(element: com.google.gson.JsonElement?): Long {
            if (element == null || element.isJsonNull) return 0L
            return try {
                if (element.isJsonPrimitive) {
                    val prim = element.asJsonPrimitive
                    if (prim.isNumber) {
                        val num = prim.asLong
                        if (num in 1..9_999_999_999L) num * 1000L else num
                    } else {
                        val str = prim.asString.trim()
                        val num = str.toLongOrNull()
                        if (num != null) {
                            if (num in 1..9_999_999_999L) num * 1000L else num
                        } else {
                            val formats = listOf(
                                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                                "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
                                "yyyy-MM-dd'T'HH:mm:ssXXX",
                                "yyyy-MM-dd'T'HH:mm:ss"
                            )
                            var parsedTime: Long? = null
                            for (fmt in formats) {
                                try {
                                    val sdf = SimpleDateFormat(fmt, Locale.US).apply {
                                        timeZone = TimeZone.getTimeZone("UTC")
                                    }
                                    val date = sdf.parse(str)
                                    if (date != null) {
                                        parsedTime = date.time
                                        break
                                    }
                                } catch (_: Exception) {}
                            }
                            parsedTime ?: 0L
                        }
                    }
                } else {
                    0L
                }
            } catch (_: Exception) {
                0L
            }
        }

        private fun normalizeEndpoint(rawEp: String, defaultPort: Int?): String {
            val ep = rawEp.trim()
            if (ep.isBlank()) return ""
            val scheme = if (ep.startsWith("https://", ignoreCase = true)) {
                "https://"
            } else if (ep.startsWith("http://", ignoreCase = true)) {
                "http://"
            } else {
                "http://"
            }
            val noScheme = ep.removePrefix("http://").removePrefix("https://").trimEnd('/')
            val hostAndPort = if (!noScheme.contains(":") && defaultPort != null && defaultPort > 0) {
                "$noScheme:$defaultPort"
            } else {
                noScheme
            }
            return "$scheme$hostAndPort"
        }

        fun parse(rawString: String): Result<NexusQrPayload> {
            return try {
                var input = rawString.trim()
                if (input.isBlank()) {
                    return Result.failure(IllegalArgumentException("Payload string is empty"))
                }

                // Strip markdown code fences if pasted from documentation/terminal
                if (input.startsWith("```")) {
                    val lines = input.lines()
                    val filtered = lines.filterNot { it.trim().startsWith("```") }
                    input = filtered.joinToString("\n").trim()
                }

                // Parse URI scheme (e.g. stone-nexus://pair?payload=...)
                if (input.contains("://") && !input.startsWith("{")) {
                    try {
                        val uri = android.net.Uri.parse(input)
                        val payloadParam = uri.getQueryParameter("payload")
                            ?: uri.getQueryParameter("data")
                            ?: uri.getQueryParameter("code")
                            ?: uri.fragment
                        if (!payloadParam.isNullOrBlank()) {
                            input = try {
                                URLDecoder.decode(payloadParam, StandardCharsets.UTF_8.name())
                            } catch (_: Exception) {
                                payloadParam
                            }
                        }
                    } catch (_: Exception) {
                        // Not a standard Uri, proceed
                    }
                }

                // Check Base64 encoded JSON
                if (!input.startsWith("{") && input.length > 20 && !input.contains(" ")) {
                    try {
                        val decodedBytes = android.util.Base64.decode(input, android.util.Base64.DEFAULT)
                        val decodedStr = String(decodedBytes, StandardCharsets.UTF_8)
                        if (decodedStr.trim().startsWith("{")) {
                            input = decodedStr.trim()
                        }
                    } catch (_: Exception) {}
                }

                if (!input.startsWith("{")) {
                    return Result.failure(IllegalArgumentException("Payload is not a valid JSON structure"))
                }

                val jsonTree = JsonParser.parseString(input)
                if (!jsonTree.isJsonObject) {
                    return Result.failure(IllegalArgumentException("Parsed JSON is not an object"))
                }
                val obj = jsonTree.asJsonObject

                val proto = obj.get("proto")?.asString
                    ?: obj.get("protocol")?.asString
                    ?: "stone-nexus/1.0"

                val isProtoValid = proto.contains("stone", ignoreCase = true) ||
                        proto.contains("nexus", ignoreCase = true) ||
                        proto.contains("alone", ignoreCase = true)

                if (!isProtoValid) {
                    return Result.failure(IllegalArgumentException("Unsupported protocol version: $proto"))
                }

                val version = obj.get("version")?.asString
                    ?: obj.get("protocolVersion")?.asString
                    ?: "1.0"

                val deviceId = obj.get("deviceId")?.asString
                    ?: obj.get("device_id")?.asString
                    ?: obj.get("id")?.asString
                    ?: ""

                val deviceName = obj.get("deviceName")?.asString
                    ?: obj.get("device_name")?.asString
                    ?: obj.get("name")?.asString
                    ?: "Mac Device"

                val platform = obj.get("platform")?.asString
                    ?: obj.get("deviceType")?.asString
                    ?: obj.get("device_type")?.asString
                    ?: "macOS"

                val sessionId = obj.get("sessionId")?.asString
                    ?: obj.get("session_id")?.asString
                    ?: obj.get("pairingId")?.asString
                    ?: obj.get("pairing_id")?.asString
                    ?: UUID.randomUUID().toString()

                val nonce = obj.get("nonce")?.asString

                val fingerprint = obj.get("fingerprint")?.asString
                    ?: obj.get("brainFingerprint")?.asString
                    ?: ""

                val portVal = obj.get("port")?.let { if (it.isJsonPrimitive) it.asInt else null }

                val endpointsList = mutableListOf<String>()
                val epElement = obj.get("endpoints")
                if (epElement != null && epElement.isJsonArray) {
                    for (item in epElement.asJsonArray) {
                        if (item.isJsonPrimitive) {
                            val normalized = normalizeEndpoint(item.asString, portVal)
                            if (normalized.isNotBlank()) endpointsList.add(normalized)
                        }
                    }
                } else if (obj.has("endpoint") && obj.get("endpoint").isJsonPrimitive) {
                    val normalized = normalizeEndpoint(obj.get("endpoint").asString, portVal)
                    if (normalized.isNotBlank()) endpointsList.add(normalized)
                }

                val capsList = mutableListOf<String>()
                val capsElem = obj.get("capabilities") ?: obj.get("caps")
                if (capsElem != null && capsElem.isJsonArray) {
                    for (c in capsElem.asJsonArray) {
                        if (c.isJsonPrimitive) capsList.add(c.asString)
                    }
                }

                val createdAtVal = parseTimestamp(obj.get("createdAt") ?: obj.get("created_at"))
                val expiresAtVal = parseTimestamp(obj.get("expiresAt") ?: obj.get("expires_at"))

                val payload = NexusQrPayload(
                    protocolField = proto,
                    protoField = proto,
                    version = version,
                    deviceId = deviceId,
                    deviceName = deviceName,
                    platformField = platform,
                    deviceTypeField = platform,
                    endpoints = endpointsList,
                    port = portVal,
                    sessionId = sessionId,
                    nonce = nonce,
                    fingerprintField = fingerprint,
                    capabilitiesList = capsList,
                    capsList = capsList,
                    createdAt = if (createdAtVal > 0) createdAtVal else System.currentTimeMillis(),
                    expiresAt = expiresAtVal
                )

                if (payload.isExpired()) {
                    Result.failure(IllegalStateException("QR Code has expired (valid until ${payload.expiresAt})"))
                } else if (payload.endpoints.isEmpty()) {
                    Result.failure(IllegalArgumentException("No reachable endpoints provided in QR payload"))
                } else {
                    Result.success(payload)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }
}

data class PairingChallenge(
    @SerializedName("pairingId") val pairingId: String = UUID.randomUUID().toString(),
    @SerializedName("pairingCode") val pairingCode: String,
    @SerializedName("nonce") val nonce: String,
    @SerializedName("expiresAt") val expiresAt: Long,
    @SerializedName("host") val host: String,
    @SerializedName("port") val port: Int,
    @SerializedName("brainFingerprint") val brainFingerprint: String
)

/**
 * Initial pairing handshake submitted by Android ALONE Brain to the macOS agent endpoint.
 */
data class PairingInitiationRequest(
    @SerializedName("protocolVersion") val protocolVersion: String = "1.0",
    @SerializedName("sessionId") val sessionId: String,
    @SerializedName("androidDeviceId") val androidDeviceId: String,
    @SerializedName("androidPublicKey") val androidPublicKey: String,
    @SerializedName("androidNonce") val androidNonce: String,
    @SerializedName("timestamp") val timestamp: Long = System.currentTimeMillis(),
    @SerializedName("signature") val signature: String
)

/**
 * Presentation of identity & capabilities supplied by the macOS device agent.
 */
data class DeviceIdentityProof(
    @SerializedName("protocolVersion") val protocolVersion: String = "1.0",
    @SerializedName("pairingId") val pairingId: String,
    @SerializedName("pairingCode") val pairingCode: String = "QR",
    @SerializedName("agentCode") val agentCode: String = "",
    @SerializedName("deviceId") val deviceId: String,
    @SerializedName("deviceName") val deviceName: String,
    @SerializedName("platform") val platform: String = "macOS",
    @SerializedName("osVersion") val osVersion: String = "",
    @SerializedName("publicKey") val publicKey: String = "",
    @SerializedName("endpoint") val endpoint: String = "",
    @SerializedName("requestedScopes") val requestedScopes: List<String> = emptyList(),
    @SerializedName("timestamp") val timestamp: Long = System.currentTimeMillis(),
    @SerializedName("signature") val signature: String = ""
)

/**
 * Confirmation payload sent by Android upon explicit owner approval.
 */
data class PairingConfirmationRequest(
    @SerializedName("sessionId") val sessionId: String,
    @SerializedName("androidDeviceId") val androidDeviceId: String,
    @SerializedName("androidBrainFingerprint") val androidBrainFingerprint: String,
    @SerializedName("androidBrainName") val androidBrainName: String = "ALONE Brain",
    @SerializedName("sessionToken") val sessionToken: String,
    @SerializedName("grantedScopes") val grantedScopes: List<String>,
    @SerializedName("timestamp") val timestamp: Long = System.currentTimeMillis(),
    @SerializedName("signature") val signature: String
)

enum class PairingStatus {
    IDLE,
    QR_SCANNED,
    PAIRING_REQUESTED,
    PENDING_APPROVAL,
    APPROVED,
    AUTHENTICATING,
    CONNECTED,
    REJECTED,
    EXPIRED,
    INVALID_SIGNATURE,
    NOT_FOUND,
    FAILED,
    DISCONNECTED,
    REVOKED
}

data class PairingResponse(
    @SerializedName("status") val status: String,
    @SerializedName("sessionToken") val sessionToken: String? = null,
    @SerializedName("grantedScopes") val grantedScopes: List<String> = emptyList(),
    @SerializedName("expiresAt") val expiresAt: Long? = null,
    @SerializedName("message") val message: String = ""
)

data class PendingPairingRequest(
    val proof: DeviceIdentityProof,
    val receivedAt: Long = System.currentTimeMillis(),
    var status: PairingStatus = PairingStatus.PENDING_APPROVAL,
    var sessionToken: String? = null,
    var grantedScopes: List<String> = emptyList(),
    var clientHost: String = ""
)

data class TrustedDevice(
    val deviceId: String,
    val deviceName: String,
    val platform: String,
    val publicKey: String,
    val fingerprint: String,
    var grantedScopes: List<String> = emptyList(),
    var endpoint: String = "",
    val pairedAt: Long = System.currentTimeMillis(),
    var lastSeenAt: Long = System.currentTimeMillis(),
    var status: String = "ACTIVE", // ACTIVE or REVOKED
    var activeSessionToken: String? = null,
    var macAddresses: List<String> = emptyList(),
    var lastPowerState: String = "AWAKE"
)

data class OperationRequest(
    @SerializedName("operationId") val operationId: String = UUID.randomUUID().toString(),
    @SerializedName("capability") val capability: String,
    @SerializedName("parameters") val parameters: Map<String, Any?>? = null,
    @SerializedName("timestamp") val timestamp: Long = System.currentTimeMillis()
)

data class OperationResponse(
    @SerializedName("operationId") val operationId: String,
    @SerializedName("success") val success: Boolean,
    @SerializedName("result") val result: Map<String, Any?>? = null,
    @SerializedName("error") val error: String? = null
)

data class AuditEvent(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val eventType: String,
    val deviceId: String,
    val deviceName: String,
    val details: String
)

data class NexusCapability(
    @SerializedName("id") val id: String,
    @SerializedName("name") val name: String,
    @SerializedName("description") val description: String,
    @SerializedName("scopeRequired") val scopeRequired: String
)


enum class MacPowerState {
    AWAKE,
    SLEEP_SUSPECTED,
    CLAMSHELL_ACTIVE,
    OFFLINE,
    POWER_STATE_UNKNOWN,
    POWERED_OFF_OR_UNREACHABLE
}

enum class AutomationTaskState {
    WAITING,
    SCHEDULED_LOCALLY,
    EXECUTING,
    COMPLETED,
    FAILED,
    EXPIRED
}

data class ScheduledAutomationTask(
    val id: String = UUID.randomUUID().toString(),
    val deviceId: String,
    val capability: String,
    val parameters: Map<String, Any?> = emptyMap(),
    val runAtMillis: Long,
    val cronSchedule: String? = null,
    val repeatDaily: Boolean = false,
    val expiresAtMillis: Long = runAtMillis + (7 * 24 * 60 * 60 * 1000L),
    var state: AutomationTaskState = AutomationTaskState.WAITING,
    var createdAt: Long = System.currentTimeMillis(),
    var lastRunAt: Long? = null,
    var result: Map<String, Any?>? = null,
    var error: String? = null
)

data class MacPowerStatusResponse(
    @SerializedName("powerState") val powerState: String,
    @SerializedName("isClamshellClosed") val isClamshellClosed: Boolean = false,
    @SerializedName("isWakeOnNetworkAccessEnabled") val isWakeOnNetworkAccessEnabled: Boolean = false,
    @SerializedName("batteryPercent") val batteryPercent: Int = 100,
    @SerializedName("isCharging") val isCharging: Boolean = true,
    @SerializedName("macAddresses") val macAddresses: List<String> = emptyList(),
    @SerializedName("sleepProofActive") val sleepProofActive: Boolean = false,
    @SerializedName("wakeGuidance") val wakeGuidance: String = ""
)
