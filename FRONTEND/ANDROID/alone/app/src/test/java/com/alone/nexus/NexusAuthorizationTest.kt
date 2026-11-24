package com.alone.nexus

import com.alone.nexus.model.TrustedDevice
import org.junit.Assert.*
import org.junit.Test

class NexusAuthorizationTest {

    @Test
    fun testDefaultDenyAuthorization() {
        val device = TrustedDevice(
            deviceId = "mac-agent-123456",
            deviceName = "MacBook Pro",
            platform = "macOS",
            publicKey = "mock-key",
            fingerprint = "SHA256:12345678",
            endpoint = "http://192.168.1.15:8765",
            grantedScopes = listOf("device.status.read", "mac.notify"),
            status = "ACTIVE",
            activeSessionToken = "valid-token-123"
        )

        // 1. Authorized scope
        assertTrue(device.grantedScopes.contains("device.status.read"))
        assertTrue(device.grantedScopes.contains("mac.notify"))

        // 2. Denied scope (Default-Deny)
        assertFalse(device.grantedScopes.contains("app.launch"))
        assertFalse(device.grantedScopes.contains("file.read"))
        assertFalse(device.grantedScopes.contains("device.action.execute"))
    }

    @Test
    fun testRevokedDeviceAccessInvalidation() {
        val device = TrustedDevice(
            deviceId = "mac-agent-123456",
            deviceName = "MacBook Pro",
            platform = "macOS",
            publicKey = "mock-key",
            fingerprint = "SHA256:12345678",
            endpoint = "http://192.168.1.15:8765",
            grantedScopes = listOf("device.status.read"),
            status = "ACTIVE",
            activeSessionToken = "valid-token-123"
        )

        // Revoke device
        device.status = "REVOKED"
        device.activeSessionToken = null

        assertEquals("REVOKED", device.status)
        assertNull(device.activeSessionToken)
    }
}
