package com.alone

import com.alone.security.CommandPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandPolicyTest {

    @Test
    fun testConfirmationRequiredForDangerousActions() {
        assertTrue(CommandPolicy.requiresConfirmation("FACTORY_RESET"))
        assertTrue(CommandPolicy.requiresConfirmation("DELETE_FILE"))
        assertTrue(CommandPolicy.requiresConfirmation("SHUTDOWN"))
        assertFalse(CommandPolicy.requiresConfirmation("OPEN_APPLICATION"))
        assertFalse(CommandPolicy.requiresConfirmation("SYSTEM_INFO"))
    }
}
