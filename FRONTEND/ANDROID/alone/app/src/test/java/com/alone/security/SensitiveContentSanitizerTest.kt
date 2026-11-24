package com.alone.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SensitiveContentSanitizerTest {

    @Test
    fun testOtpRedaction() {
        val input = "Your verification OTP is 482910, please do not share."
        val sanitized = SensitiveContentSanitizer.sanitize(input)
        assertFalse(sanitized.contains("482910"))
        assertTrue(sanitized.contains("[REDACTED_OTP]"))
    }

    @Test
    fun testPasswordRedaction() {
        val input = "user password: SecretPassword123"
        val sanitized = SensitiveContentSanitizer.sanitize(input)
        assertFalse(sanitized.contains("SecretPassword123"))
        assertTrue(sanitized.contains("[REDACTED_PASSWORD]"))
    }

    @Test
    fun testCvvRedaction() {
        val input = "card security code CVV: 891"
        val sanitized = SensitiveContentSanitizer.sanitize(input)
        assertFalse(sanitized.contains("891"))
        assertTrue(sanitized.contains("[REDACTED_CVV]"))
    }

    @Test
    fun testNormalContentUnchanged() {
        val input = "Hey ALONE, play some relaxing music on YouTube."
        val sanitized = SensitiveContentSanitizer.sanitize(input)
        assertTrue(sanitized == input)
    }

    @Test
    fun testContainsSensitiveDataDetection() {
        assertTrue(SensitiveContentSanitizer.containsSensitiveData("Your OTP code is 123456"))
        assertFalse(SensitiveContentSanitizer.containsSensitiveData("What is the weather in Hyderabad?"))
    }
}
