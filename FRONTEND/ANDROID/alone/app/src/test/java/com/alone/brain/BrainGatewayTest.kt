package com.alone.brain

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class BrainGatewayTest {

    @Test
    fun testLocalBrainHealthCheck() = runBlocking {
        val brain = LocalBrain()
        val health = brain.healthCheck()
        assertTrue(health.healthy)
        assertEquals("local_rules", health.activeProvider)
    }

    @Test
    fun testLocalBrainAppOpeningIntent() = runBlocking {
        val brain = LocalBrain()
        val request = UserRequest("open YouTube")
        val context = AssistantContext(rawQuery = "open YouTube")

        val plan = brain.understand(request, context)
        assertTrue(plan.isAllowed)
        assertEquals("OPEN_APP", plan.targetIntent)
        assertEquals("YouTube", plan.targetParameter)
        assertTrue(plan.steps.any { it.contains("YouTube") })

        val response = brain.executeConversation(request, context)
        assertFalse(response.isError)
        assertTrue(response.text.contains("YouTube"))
        assertTrue(response.text.contains("Sir"))
    }

    @Test
    fun testLocalBrainWebSearchIntent() = runBlocking {
        val brain = LocalBrain()
        val request = UserRequest("search for quantum computing")
        val context = AssistantContext(rawQuery = "search for quantum computing")

        val plan = brain.understand(request, context)
        assertEquals("SEARCH_WEB", plan.targetIntent)
        assertEquals("quantum computing", plan.targetParameter)

        val response = brain.executeConversation(request, context)
        assertTrue(response.text.contains("quantum computing"))
    }

    @Test
    fun testLocalBrainDeviceControlIntent() = runBlocking {
        val brain = LocalBrain()
        val request = UserRequest("turn on wifi")
        val context = AssistantContext(rawQuery = "turn on wifi")

        val plan = brain.understand(request, context)
        assertEquals("DEVICE_CONTROL", plan.targetIntent)
    }

    @Test
    fun testLocalBrainStreamingTokens() = runBlocking {
        val brain = LocalBrain()
        val request = UserRequest("open WhatsApp")
        val context = AssistantContext(rawQuery = "open WhatsApp")

        val tokens = brain.streamResponse(request, context).toList()
        assertTrue("Streaming should yield multiple tokens", tokens.size > 1)
        val reconstructed = tokens.joinToString("")
        assertTrue(reconstructed.contains("WhatsApp"))
    }

    @Test
    fun testDefaultBrainGatewayLocalPreference() = runBlocking {
        val local = LocalBrain()
        val gateway = DefaultBrainGateway(localBrain = local, preferLocal = true)

        val health = gateway.healthCheck()
        assertTrue(health.healthy)
        assertEquals("local_rules", health.activeProvider)

        val plan = gateway.understand(
            UserRequest("open Camera"),
            AssistantContext(rawQuery = "open Camera")
        )
        assertEquals("OPEN_APP", plan.targetIntent)
        assertEquals("Camera", plan.targetParameter)
    }
}
