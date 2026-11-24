package com.alone.brain.tools

import com.alone.brain.agent.ConfirmationManager
import org.junit.Assert.*
import org.junit.Test

class AloneToolRegistryTest {

    @Test
    fun testRiskClassificationTiers() {
        assertEquals(RiskLevel.LOW, RiskClassifier.classify("web_search"))
        assertEquals(RiskLevel.LOW, RiskClassifier.classify("open_website"))
        assertEquals(RiskLevel.LOW, RiskClassifier.classify("get_current_app"))
        assertEquals(RiskLevel.LOW, RiskClassifier.classify("get_screen_context"))
        assertEquals(RiskLevel.LOW, RiskClassifier.classify("search_files"))
        assertEquals(RiskLevel.LOW, RiskClassifier.classify("read_file"))

        assertEquals(RiskLevel.MEDIUM, RiskClassifier.classify("open_app"))
        assertEquals(RiskLevel.MEDIUM, RiskClassifier.classify("create_folder"))
        assertEquals(RiskLevel.MEDIUM, RiskClassifier.classify("write_file", mapOf("overwrite" to false)))

        assertEquals(RiskLevel.HIGH, RiskClassifier.classify("delete_file"))
        assertEquals(RiskLevel.HIGH, RiskClassifier.classify("wipe_data"))
    }

    @Test
    fun testConfirmationPromptBuilder() {
        val deletePrompt = RiskClassifier.buildConfirmationPrompt("delete_file", mapOf("file_name" to "financial_report.pdf"))
        assertTrue(deletePrompt.contains("financial_report.pdf"))
        assertTrue(deletePrompt.contains("cannot be undone", ignoreCase = true))

        val overwritePrompt = RiskClassifier.buildConfirmationPrompt("write_file", mapOf("file_name" to "notes.txt"))
        assertTrue(overwritePrompt.contains("notes.txt"))
        assertTrue(overwritePrompt.contains("overwrite", ignoreCase = true))
    }

    @Test
    fun testConfirmationManagerLifecycle() {
        val manager = ConfirmationManager()
        assertFalse(manager.hasPendingConfirmation)

        var executed = false
        val prompt = manager.stageAction(
            toolName = "delete_file",
            args = mapOf("file_name" to "temp.txt")
        ) {
            executed = true
            ToolExecutionResult.success("deleted")
        }

        assertTrue(manager.hasPendingConfirmation)
        assertTrue(prompt.contains("temp.txt"))

        // Cancel
        val cancelMsg = manager.cancelPending()
        assertFalse(manager.hasPendingConfirmation)
        assertFalse(executed)
        assertTrue(cancelMsg.contains("cancelled", ignoreCase = true))

        // Stage again and confirm
        manager.stageAction(
            toolName = "delete_file",
            args = mapOf("file_name" to "temp.txt")
        ) {
            executed = true
            ToolExecutionResult.success("deleted")
        }

        kotlinx.coroutines.runBlocking {
            val res = manager.executeConfirmed()
            assertTrue(res.success)
            assertTrue(executed)
            assertFalse(manager.hasPendingConfirmation)
        }
    }
}
