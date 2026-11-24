package com.alone.nexus

import com.alone.nexus.model.NexusQrPayload
import org.junit.Assert.*
import org.junit.Test

class NexusQrPayloadTest {

    @Test
    fun testValidQrPayloadParsing() {
        val validJson = """
            {
                "proto": "stone-nexus/1.0",
                "deviceId": "mac-agent-123456",
                "deviceName": "MacBook Pro",
                "deviceType": "MACOS",
                "endpoints": ["http://192.168.1.15:8765"],
                "sessionId": "session-uuid-789",
                "expiresAt": ${System.currentTimeMillis() + 180000},
                "fingerprint": "SHA256:12345678",
                "caps": ["device.status.read", "mac.notify"]
            }
        """.trimIndent()

        val result = NexusQrPayload.parse(validJson)
        assertTrue(result.isSuccess)
        val payload = result.getOrNull()
        assertNotNull(payload)
        assertEquals("stone-nexus/1.0", payload?.proto)
        assertEquals("mac-agent-123456", payload?.deviceId)
        assertEquals("MacBook Pro", payload?.deviceName)
        assertEquals("MACOS", payload?.deviceType)
        assertEquals("http://192.168.1.15:8765", payload?.primaryEndpoint)
        assertFalse(payload!!.isExpired())
        assertTrue(payload.isValid())
    }

    @Test
    fun testIso8601TimestampAndPortParsing() {
        val isoJson = """
            {
                "proto": "stone-nexus/1.0",
                "deviceId": "mac-desktop-849201",
                "deviceName": "Revenge's Mac Desktop",
                "platform": "macOS",
                "sessionId": "sess-abc-xyz",
                "nonce": "a1b2c3d4e5f60718",
                "endpoints": ["192.168.1.100"],
                "port": 8443,
                "fingerprint": "SHA256:abcdef123456",
                "createdAt": "2026-10-17T07:03:00Z",
                "expiresAt": "2029-10-17T07:18:00Z"
            }
        """.trimIndent()

        val result = NexusQrPayload.parse(isoJson)
        assertTrue(result.isSuccess)
        val payload = result.getOrNull()
        assertNotNull(payload)
        assertEquals("http://192.168.1.100:8443", payload?.primaryEndpoint)
        assertEquals(8443, payload?.port)
        assertEquals("macOS", payload?.deviceType)
        assertFalse(payload!!.isExpired())
    }

    @Test
    fun testExpiredQrPayloadRejection() {
        val expiredJson = """
            {
                "proto": "stone-nexus/1.0",
                "deviceId": "mac-agent-123456",
                "deviceName": "MacBook Pro",
                "deviceType": "MACOS",
                "endpoints": ["http://192.168.1.15:8765"],
                "sessionId": "session-uuid-789",
                "expiresAt": ${System.currentTimeMillis() - 10000},
                "fingerprint": "SHA256:12345678",
                "caps": ["device.status.read"]
            }
        """.trimIndent()

        val result = NexusQrPayload.parse(expiredJson)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("expired") == true)
    }

    @Test
    fun testInvalidProtocolVersionRejection() {
        val invalidProtoJson = """
            {
                "proto": "invalid-protocol/2.0",
                "deviceId": "mac-agent-123456",
                "deviceName": "MacBook Pro",
                "deviceType": "MACOS",
                "endpoints": ["http://192.168.1.15:8765"],
                "sessionId": "session-uuid-789",
                "expiresAt": ${System.currentTimeMillis() + 180000},
                "fingerprint": "SHA256:12345678",
                "caps": ["device.status.read"]
            }
        """.trimIndent()

        val result = NexusQrPayload.parse(invalidProtoJson)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("Unsupported protocol") == true)
    }

    @Test
    fun testMissingEndpointsRejection() {
        val noEndpointsJson = """
            {
                "proto": "stone-nexus/1.0",
                "deviceId": "mac-agent-123456",
                "deviceName": "MacBook Pro",
                "deviceType": "MACOS",
                "endpoints": [],
                "sessionId": "session-uuid-789",
                "expiresAt": ${System.currentTimeMillis() + 180000},
                "fingerprint": "SHA256:12345678",
                "caps": ["device.status.read"]
            }
        """.trimIndent()

        val result = NexusQrPayload.parse(noEndpointsJson)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("No reachable") == true)
    }

    @Test
    fun testMalformedJsonRejection() {
        val malformed = "NOT_A_JSON_STRING"
        val result = NexusQrPayload.parse(malformed)
        assertTrue(result.isFailure)
    }
}
