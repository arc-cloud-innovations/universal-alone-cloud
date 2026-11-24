package com.alone.stone

import com.alone.device.DeviceAction
import com.alone.device.DeviceActionType
import com.alone.device.DeviceActionVerifier
import com.alone.device.DeviceObservation
import com.alone.device.DevicePermissionManager
import com.alone.device.DeviceToolRegistry
import com.alone.device.RiskLevel
import com.alone.gateway.AloneRequest
import com.alone.gateway.AloneResponse
import com.alone.stone.gateway.RequestSource
import com.alone.stone.gateway.ResponseType
import com.alone.stone.gateway.StoneAction
import com.alone.stone.gateway.StoneRequest
import com.alone.stone.gateway.StoneResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedAssistantUpgradeTest {

    @Test
    fun testDeviceToolRegistryContainsEssentialTools() {
        val openAppTool = DeviceToolRegistry.findTool("android.open_app")
        assertNotNull("android.open_app must be registered", openAppTool)
        assertEquals(RiskLevel.LOW_RISK, openAppTool?.riskLevel)

        val batteryTool = DeviceToolRegistry.findTool("android.get_battery")
        assertNotNull("android.get_battery must be registered", batteryTool)
        assertEquals(RiskLevel.READ_ONLY, batteryTool?.riskLevel)

        val clickTool = DeviceToolRegistry.findTool("android.click_element")
        assertNotNull("android.click_element must be registered", clickTool)

        val typeTool = DeviceToolRegistry.findTool("android.type_text")
        assertNotNull("android.type_text must be registered", typeTool)

        assertTrue(DeviceToolRegistry.tools.size >= 15)
    }

    @Test
    fun testDeviceActionVerifierOpenApp() {
        val verifier = DeviceActionVerifier()
        val action = DeviceAction(
            actionId = "act_1",
            type = DeviceActionType.OPEN_APP,
            target = "YouTube",
            arguments = mapOf("package" to "com.google.android.youtube")
        )

        // Matching package observation
        val successfulObservation = DeviceObservation(
            success = true,
            currentPackage = "com.google.android.youtube",
            targetFound = true
        )
        assertTrue(verifier.verify(action, successfulObservation))

        // Mismatch package observation
        val mismatchedObservation = DeviceObservation(
            success = true,
            currentPackage = "com.android.settings",
            targetFound = false
        )
        assertFalse(verifier.verify(action, mismatchedObservation))

        // Failed action observation
        val failedObservation = DeviceObservation(
            success = false,
            details = "App not installed"
        )
        assertFalse(verifier.verify(action, failedObservation))
    }

    @Test
    fun testDeviceActionVerifierSystemActions() {
        val verifier = DeviceActionVerifier()

        val homeAction = DeviceAction(
            actionId = "act_home",
            type = DeviceActionType.HOME
        )
        val homeObs = DeviceObservation(success = true, details = "Navigated home")
        assertTrue(verifier.verify(homeAction, homeObs))

        val clickAction = DeviceAction(
            actionId = "act_click",
            type = DeviceActionType.CLICK,
            target = "Search"
        )
        val clickObs = DeviceObservation(success = true, targetFound = true)
        assertTrue(verifier.verify(clickAction, clickObs))
    }

    @Test
    fun testStoneRequestAndResponseModels() {
        val req = StoneRequest(
            input = "Open YouTube and search for Telugu movies",
            source = RequestSource.VOICE
        )
        assertEquals("Open YouTube and search for Telugu movies", req.input)
        assertEquals(RequestSource.VOICE, req.source)

        val res = StoneResponse(
            type = ResponseType.TASK,
            text = "Opening YouTube...",
            actions = listOf(
                StoneAction(type = "OPEN_APP", target = "YouTube"),
                StoneAction(type = "CLICK", target = "Search")
            )
        )
        assertEquals(ResponseType.TASK, res.type)
        assertEquals(2, res.actions.size)
        assertEquals("OPEN_APP", res.actions[0].type)
        assertEquals("CLICK", res.actions[1].type)
    }

    @Test
    fun testAloneRequestAndResponseModels() {
        val req = AloneRequest(
            text = "Tell me about Google",
            source = "CHAT"
        )
        assertEquals("Tell me about Google", req.text)

        val res = AloneResponse(
            text = "Here is information about Google.",
            verified = true,
            executedActions = emptyList()
        )
        assertTrue(res.verified)
        assertEquals("Here is information about Google.", res.text)
    }
}
