package com.alone.security

import com.alone.android.control.AndroidAction
import com.alone.android.control.AndroidActionRisk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SensitiveActionPolicyTest {

    private val policy = SensitiveActionPolicy()

    @Test
    fun testFinancialTransactionsAreBlocked() {
        val transferAction = AndroidAction(
            name = "TRANSFER_MONEY",
            target = "50000",
            risk = AndroidActionRisk.HIGH_IMPACT
        )
        assertEquals(AndroidActionRisk.BLOCKED, policy.evaluateActionRisk(transferAction, isSensitiveAppActive = false))
        assertFalse(policy.isActionPermitted(transferAction, isSensitiveAppActive = false))
    }

    @Test
    fun testPinEntryIsBlocked() {
        val enterPinAction = AndroidAction(
            name = "ENTER_PIN",
            target = "1234",
            risk = AndroidActionRisk.SENSITIVE
        )
        assertEquals(AndroidActionRisk.BLOCKED, policy.evaluateActionRisk(enterPinAction, isSensitiveAppActive = false))
        assertFalse(policy.isActionPermitted(enterPinAction, isSensitiveAppActive = false))
    }

    @Test
    fun testOtpExtractionIsBlocked() {
        val readOtpAction = AndroidAction(
            name = "READ_OTP",
            target = "SMS",
            risk = AndroidActionRisk.SENSITIVE
        )
        assertEquals(AndroidActionRisk.BLOCKED, policy.evaluateActionRisk(readOtpAction, isSensitiveAppActive = false))
        assertFalse(policy.isActionPermitted(readOtpAction, isSensitiveAppActive = false))
    }

    @Test
    fun testNormalActionsAreAllowed() {
        val openAppAction = AndroidAction(
            name = "OPEN_APP",
            target = "YouTube",
            risk = AndroidActionRisk.LOW_RISK
        )
        assertEquals(AndroidActionRisk.LOW_RISK, policy.evaluateActionRisk(openAppAction, isSensitiveAppActive = false))
        assertTrue(policy.isActionPermitted(openAppAction, isSensitiveAppActive = false))
    }

    @Test
    fun testSensitiveAppContextBlocksUiManipulation() {
        val tapAction = AndroidAction(
            name = "CLICK_ELEMENT",
            target = "Account Balance",
            risk = AndroidActionRisk.LOW_RISK
        )
        // Inside sensitive app context, UI manipulation is blocked
        assertEquals(AndroidActionRisk.BLOCKED, policy.evaluateActionRisk(tapAction, isSensitiveAppActive = true))
        assertFalse(policy.isActionPermitted(tapAction, isSensitiveAppActive = true))
    }
}
