package com.alone.security

import android.content.Context
import android.content.ContextWrapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SensitiveAppDetectorTest {

    private lateinit var context: Context
    private lateinit var detector: SensitiveAppDetector

    @Before
    fun setUp() {
        context = object : ContextWrapper(null) {
            override fun getApplicationContext(): Context = this
        }
        detector = SensitiveAppDetector.getInstance(context)
    }

    @Test
    fun testNormalApplicationsAreNotSensitive() {
        assertFalse(detector.isSensitive("com.google.android.youtube"))
        assertFalse(detector.isSensitive("com.android.chrome"))
        assertFalse(detector.isSensitive("com.android.settings"))
        assertFalse(detector.isSensitive("com.whatsapp"))
    }

    @Test
    fun testBankingApplicationsDetected() {
        assertTrue(detector.isSensitive("org.altruist.BajajExperia"))
        assertTrue(detector.isSensitive("com.bfl.finserv"))
        assertTrue(detector.isSensitive("com.sbi.lotusintouch"))
        assertTrue(detector.isSensitive("com.csam.icici.bank.imobile"))
        assertTrue(detector.isSensitive("com.hdfcbank.android"))
        assertTrue(detector.isSensitive("com.axis.mobile"))
        assertEquals(SensitiveAppCategory.BANKING, detector.getCategory("org.altruist.BajajExperia"))
    }

    @Test
    fun testPaymentApplicationsDetected() {
        assertTrue(detector.isSensitive("com.phonepe.app"))
        assertTrue(detector.isSensitive("net.one97.paytm"))
        assertTrue(detector.isSensitive("com.google.android.apps.nbu.paisa.user"))
        assertEquals(SensitiveAppCategory.PAYMENT, detector.getCategory("com.phonepe.app"))
    }

    @Test
    fun testPasswordManagersDetected() {
        assertTrue(detector.isSensitive("com.x8bit.bitwarden"))
        assertTrue(detector.isSensitive("com.onepassword.android"))
        assertTrue(detector.isSensitive("com.lastpass.lpandroid"))
        assertEquals(SensitiveAppCategory.PASSWORD_MANAGER, detector.getCategory("com.x8bit.bitwarden"))
    }

    @Test
    fun testAuthenticatorsDetected() {
        assertTrue(detector.isSensitive("com.google.android.apps.authenticator2"))
        assertTrue(detector.isSensitive("com.authy.authy"))
        assertEquals(SensitiveAppCategory.AUTHENTICATOR, detector.getCategory("com.authy.authy"))
    }

    @Test
    fun testCustomRulesCanBeRegistered() {
        val rule = SensitiveAppRule(
            packageName = "com.custom.secretapp",
            category = SensitiveAppCategory.ENTERPRISE,
            restrictScreenReading = true,
            restrictAccessibilityActions = true
        )
        detector.registerRule(rule)
        assertTrue(detector.isSensitive("com.custom.secretapp"))
        assertEquals(SensitiveAppCategory.ENTERPRISE, detector.getCategory("com.custom.secretapp"))
    }
}
