package com.alone

import com.alone.actions.ActionRegistry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActionRegistryTest {

    @Test
    fun testRegisteredActions() {
        val registry = ActionRegistry()
        assertTrue(registry.isRegistered("OPEN_APPLICATION"))
        assertTrue(registry.isRegistered("CLOSE_APPLICATION"))
        assertTrue(registry.isRegistered("SYSTEM_INFO"))
        assertTrue(registry.isRegistered("SEARCH_WEB"))
        assertFalse(registry.isRegistered("MALICIOUS_SHELL_CMD"))
    }
}
