package com.alone

import com.alone.security.ActionRiskLevel
import com.alone.security.AuditLogger
import com.alone.security.CommandPolicy
import com.alone.security.ConfirmationManager
import com.alone.security.RequestSigner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityTest {

    @Test
    fun testRequestSigningGeneratesValidHeaders() {
        val payload = """{"command": "open YouTube", "timestamp": 12345678}"""
        val secret = "test-secret-key-32-chars-minimum-123"

        val signed = RequestSigner.sign(payload, secret)

        assertTrue(signed.timestamp > 0)
        assertNotNull(signed.nonce)
        assertTrue(signed.nonce.isNotBlank())
        assertNotNull(signed.signature)
        assertTrue(signed.signature.isNotBlank())

        // Re-signing with the same payload produces a fresh nonce
        val signed2 = RequestSigner.sign(payload, secret)
        assertFalse(signed.nonce == signed2.nonce)
    }

    @Test
    fun testCommandPolicyRiskLevels() {
        assertEquals(ActionRiskLevel.CRITICAL, CommandPolicy.getRiskLevel("DELETE_FILE"))
        assertEquals(ActionRiskLevel.CRITICAL, CommandPolicy.getRiskLevel("FACTORY_RESET"))
        assertEquals(ActionRiskLevel.CRITICAL, CommandPolicy.getRiskLevel("MAKE_PAYMENT"))
        assertEquals(ActionRiskLevel.MEDIUM, CommandPolicy.getRiskLevel("TOGGLE_WIFI"))
        assertEquals(ActionRiskLevel.LOW, CommandPolicy.getRiskLevel("OPEN_APPLICATION"))
    }

    @Test
    fun testCustomConfirmationHandlerInvocation() {
        var handlerCalled = false
        var approvedAction = false

        ConfirmationManager.setConfirmationHandler { action, risk, onResult ->
            handlerCalled = true
            assertEquals("MAKE_PAYMENT", action)
            assertEquals(ActionRiskLevel.CRITICAL, risk)
            onResult(true)
        }

        ConfirmationManager.requestUserConfirmation("MAKE_PAYMENT") { confirmed ->
            approvedAction = confirmed
        }

        assertTrue(handlerCalled)
        assertTrue(approvedAction)
    }

    @Test
    fun testAuditLoggerRecordsEvents() {
        AuditLogger.log("TEST_SECURITY_EVENT", "Command security check completed", "WARN")
        val records = AuditLogger.getRecentAuditRecords()
        assertTrue(records.any { it.event == "TEST_SECURITY_EVENT" && it.level == "WARN" })
    }
}
