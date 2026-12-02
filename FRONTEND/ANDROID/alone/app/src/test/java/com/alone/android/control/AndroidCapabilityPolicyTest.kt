package com.alone.android.control

import android.content.Context
import android.content.ContextWrapper
import com.alone.security.SensitiveAppDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AndroidCapabilityPolicyTest {

    private lateinit var context: Context
    private lateinit var policy: AndroidCapabilityPolicy
    private lateinit var detector: SensitiveAppDetector

    @Before
    fun setUp() {
        context = object : ContextWrapper(null) {
            override fun getApplicationContext(): Context = this
        }
        detector = SensitiveAppDetector.getInstance(context)
        policy = AndroidCapabilityPolicy(context, detector)
    }

    @Test
    fun testSystemApiPreference() {
        val batteryAction = AndroidAction(name = "BATTERY_INFO", risk = AndroidActionRisk.READ_ONLY)
        val flashlightAction = AndroidAction(name = "FLASHLIGHT_CONTROL", risk = AndroidActionRisk.REVERSIBLE)

        assertEquals(AndroidCapability.SYSTEM_API, policy.selectCapability(batteryAction))
        assertEquals(AndroidCapability.SYSTEM_API, policy.selectCapability(flashlightAction))
    }

    @Test
    fun testIntentPreference() {
        val openAppAction = AndroidAction(name = "OPEN_APP", target = "YouTube", risk = AndroidActionRisk.LOW_RISK)
        val searchWebAction = AndroidAction(name = "SEARCH_WEB", target = "Android 15", risk = AndroidActionRisk.LOW_RISK)

        assertEquals(AndroidCapability.INTENT, policy.selectCapability(openAppAction))
        assertEquals(AndroidCapability.INTENT, policy.selectCapability(searchWebAction))
    }

    @Test
    fun testAccessibilityFallbackForInAppAutomation() {
        val youtubeSearchAction = AndroidAction(
            name = "YOUTUBE_SEARCH",
            target = "YouTube",
            targetPackage = "com.google.android.youtube",
            risk = AndroidActionRisk.LOW_RISK
        )

        assertEquals(AndroidCapability.ACCESSIBILITY, policy.selectCapability(youtubeSearchAction, "com.google.android.youtube"))
    }

    @Test
    fun testSensitiveAppBlocksAccessibility() {
        val clickAction = AndroidAction(
            name = "CLICK_ELEMENT",
            target = "Submit Payment",
            targetPackage = "org.altruist.BajajExperia",
            risk = AndroidActionRisk.BLOCKED
        )

        assertFalse(policy.isActionAllowed(clickAction, "org.altruist.BajajExperia"))
        assertEquals(AndroidCapability.NONE, policy.selectCapability(clickAction, "org.altruist.BajajExperia"))
    }
}
