package com.alone.backend

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AloneBackendClientTest {

    @Test
    fun testDefaultBaseUrl() {
        val client = AloneBackendClient()
        assertEquals("http://10.0.2.2:8000", client.baseUrl)
        assertFalse(client.isConnected)
    }

    @Test
    fun testCustomBaseUrlConfiguration() {
        val client = AloneBackendClient(baseUrl = "http://192.168.1.100:8000")
        assertEquals("http://192.168.1.100:8000", client.baseUrl)
    }

    @Test
    fun testFailSafeWhenBackendOffline() = runBlocking {
        // Points to an unreachable non-existent local port
        val client = AloneBackendClient(baseUrl = "http://127.0.0.1:59999")
        val result = client.checkStatus()

        // Must return OfflineFallback, NOT throw an unhandled exception or crash
        assertTrue("Expected OfflineFallback result but got $result", result is BackendResult.OfflineFallback)
        val fallback = result as BackendResult.OfflineFallback
        assertNotNull(fallback.message)
        assertFalse(client.isConnected)
    }

    @Test
    fun testCommandFailSafeWhenBackendOffline() = runBlocking {
        val client = AloneBackendClient(baseUrl = "http://127.0.0.1:59999")
        val result = client.sendCommand("open camera")

        assertTrue("Expected OfflineFallback result but got $result", result is BackendResult.OfflineFallback)
        val fallback = result as BackendResult.OfflineFallback
        assertTrue(fallback.message.contains("unreachable") || fallback.message.contains("failed"))
    }

    @Test
    fun testChatFailSafeWhenBackendOffline() = runBlocking {
        val client = AloneBackendClient(baseUrl = "http://127.0.0.1:59999")
        val result = client.queryChat("hello")

        assertTrue(result is BackendResult.OfflineFallback)
    }

    @Test
    fun testWakeTriggerFailSafeWhenBackendOffline() = runBlocking {
        val client = AloneBackendClient(baseUrl = "http://127.0.0.1:59999")
        val result = client.triggerWake("test_source")

        assertTrue(result is BackendResult.OfflineFallback)
    }
}
