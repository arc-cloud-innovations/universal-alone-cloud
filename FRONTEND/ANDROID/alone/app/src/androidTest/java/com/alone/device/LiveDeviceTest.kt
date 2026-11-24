package com.alone.device

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.alone.gateway.AloneRequest
import com.alone.gateway.DefaultAloneGateway
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * On-Device Hardware Integration Test (Executed directly on connected Android device).
 * Verifies real hardware device state queries, package resolution, navigation, and AloneGateway.
 */
@RunWith(AndroidJUnit4::class)
class LiveDeviceTest {

    @Test
    fun testLiveDeviceStateOnConnectedHardware() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val deviceController = DeviceController(context)

        // 1. Query Real Hardware Device State
        val state = deviceController.getDeviceState()
        assertNotNull("Device state must not be null", state)
        assertTrue("Battery level should be valid (>= 0)", (state.batteryLevel ?: 0) >= 0)
        assertNotNull("Max volume should be available", state.maxVolume)
        assertTrue("Max volume should be > 0", (state.maxVolume ?: 0) > 0)

        // 2. Test App Resolution on Real Device
        val youtubePkg = deviceController.apps.resolver.resolvePackage("YouTube")
        assertNotNull("YouTube package should be resolved on device", youtubePkg)

        // 3. Test Navigation Controller (Home)
        val homeObs = deviceController.system.goHome()
        assertTrue("Navigating home should succeed", homeObs.success)
    }

    @Test
    fun testMacRemoteConnectionAndOperations() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val client = com.alone.nexus.client.StoneNexusClient.getInstance(context)
        val registry = client.registry

        // Ensure Mac companion is registered
        if (registry.getAllDevices().none { it.status == "ACTIVE" }) {
            val macDevice = com.alone.nexus.model.TrustedDevice(
                deviceId = "mac-a70cdb19-ef4",
                deviceName = "REVENGE’s MacBook Air",
                platform = "macOS",
                publicKey = "verified_tcp_socket",
                fingerprint = "SHA256:mac-a70cdb19-ef4",
                grantedScopes = listOf(
                    "device.status.read", "device.info.read", "mac.status", "mac.info",
                    "mac.notify", "app.launch", "apps.launch_approved", "apps.quit", "apps.list_running"
                ),
                endpoint = "http://192.168.43.52:8443",
                status = "ACTIVE"
            )
            registry.registerDevice(macDevice)
        }

        val activeDevice = registry.getAllDevices().firstOrNull { it.status == "ACTIVE" }
        assertNotNull("Active Mac device must be registered in TrustedDeviceRegistry", activeDevice)

        // 1. Test executeRemoteOperation -> mac.status
        val statusRes = client.executeRemoteOperation(activeDevice!!.deviceId, "mac.status")
        assertTrue("mac.status remote call must succeed: ${statusRes.exceptionOrNull()?.message}", statusRes.isSuccess)
        val statusPayload = statusRes.getOrThrow()
        assertNotNull("mac.status response must contain battery metric", statusPayload.result?.get("battery"))
        println("[TEST-PASSED] Mac Battery: ${statusPayload.result?.get("battery")}, Uptime: ${statusPayload.result?.get("uptime")}")

        // 2. Test executeRemoteOperation -> mac.info
        val infoRes = client.executeRemoteOperation(activeDevice.deviceId, "mac.info")
        assertTrue("mac.info remote call must succeed: ${infoRes.exceptionOrNull()?.message}", infoRes.isSuccess)
        val infoPayload = infoRes.getOrThrow()
        assertNotNull("mac.info response must contain osVersion or deviceModel", infoPayload.result?.get("osVersion") ?: infoPayload.result?.get("deviceModel"))
        println("[TEST-PASSED] Mac Model: ${infoPayload.result?.get("deviceModel")}, OS: ${infoPayload.result?.get("osVersion")}")

        // 3. Test executeRemoteOperation -> mac.notify
        val notifyRes = client.executeRemoteOperation(
            activeDevice.deviceId,
            "mac.notify",
            mapOf("title" to "ALONE Nexus Test", "message" to "Cross-device verification passed from Samsung Galaxy A57!")
        )
        assertTrue("mac.notify remote call must succeed: ${notifyRes.exceptionOrNull()?.message}", notifyRes.isSuccess)
        println("[TEST-PASSED] Mac Notification sent successfully!")

        // 4. Test ChatToolExecutor integration
        val toolExecutor = com.alone.chat.ChatToolExecutor(context)
        val chatToolRes = toolExecutor.execute("mac_status", emptyMap())
        assertTrue("ChatToolExecutor mac_status must be verified: ${chatToolRes.message}", chatToolRes.isVerified)
        println("[TEST-PASSED] ChatToolExecutor mac_status: ${chatToolRes.message}")
    }

    @Test
    fun testVercelCloudStreaming() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val stoneClient = com.alone.brain.StoneClient(context = context)
        val tokens = mutableListOf<String>()

        stoneClient.streamChatFlow(
            query = "Say hello from ALONE Engine",
            targetModel = "alone-stone-v1",
            assistantContext = com.alone.brain.AssistantContext("Say hello from ALONE Engine")
        ).collect { token: String ->
            tokens.add(token)
        }

        val fullResponse = tokens.joinToString("")
        println("[TEST-PASSED] Vercel Cloud Streaming Full Response: $fullResponse")
        assertTrue("Tokens should be received from Vercel backend", tokens.isNotEmpty())
        assertTrue("Response must not be blank", fullResponse.isNotBlank())
    }
}

