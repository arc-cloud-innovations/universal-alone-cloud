package com.alone.accessibility

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Rect
import com.alone.brain.tools.AloneToolRegistry
import com.alone.control.AppTarget
import com.alone.control.ControlTask
import com.alone.control.capabilities.CapabilityType
import com.alone.control.planner.Action
import com.alone.control.planner.ActionPlan
import com.alone.control.planner.ActionType
import com.alone.control.task.PendingTask
import com.alone.control.task.TaskStatus
import com.alone.security.PaymentProtectionAgent
import com.alone.security.PaymentProtectionMode
import com.alone.security.ProtectedApplicationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SmartAccessibilityAgentTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = object : ContextWrapper(null) {
            override fun getApplicationContext(): Context = this
            override fun getPackageName(): String = "com.alone"
        }
    }

    // ─────────────────────────────────────────────────────────────
    // 1. CAPABILITY REQUIREMENT TESTS
    // ─────────────────────────────────────────────────────────────

    @Test
    fun testIntentOnlyTaskRequiresNoAccessibility() {
        val actions = listOf(
            Action(id = "1", type = ActionType.OPEN_APPLICATION, target = "com.google.android.youtube"),
            Action(id = "2", type = ActionType.WAIT, target = "wait_2s")
        )
        val plan = ActionPlan(taskId = "task_intent", actions = actions)

        assertFalse("Intent-only task must NOT require accessibility", plan.requiresAccessibility())
        assertTrue(plan.requiredCapabilities().contains(CapabilityType.INTENT))
        assertFalse(plan.requiredCapabilities().contains(CapabilityType.ACCESSIBILITY))
    }

    @Test
    fun testUIInteractionTaskRequiresAccessibility() {
        val actions = listOf(
            Action(id = "1", type = ActionType.OPEN_APPLICATION, target = "com.google.android.youtube"),
            Action(id = "2", type = ActionType.CLICK_ELEMENT, target = "search_button"),
            Action(id = "3", type = ActionType.INPUT_TEXT, target = "search_field", parameters = mapOf("text" to "AI Intro"))
        )
        val plan = ActionPlan(taskId = "task_ui", actions = actions)

        assertTrue("Task with clicks and typing must require accessibility", plan.requiresAccessibility())
        assertTrue(plan.requiredCapabilities().contains(CapabilityType.INTENT))
        assertTrue(plan.requiredCapabilities().contains(CapabilityType.ACCESSIBILITY))
    }

    @Test
    fun testActionDefaultCapabilities() {
        assertEquals(CapabilityType.INTENT, Action.defaultCapabilityFor(ActionType.OPEN_APPLICATION))
        assertEquals(CapabilityType.INTENT, Action.defaultCapabilityFor(ActionType.OPEN_URL))
        assertEquals(CapabilityType.NATIVE_ANDROID_API, Action.defaultCapabilityFor(ActionType.WAIT))
        assertEquals(CapabilityType.ACCESSIBILITY, Action.defaultCapabilityFor(ActionType.CLICK))
        assertEquals(CapabilityType.ACCESSIBILITY, Action.defaultCapabilityFor(ActionType.TYPE_TEXT))
        assertEquals(CapabilityType.ACCESSIBILITY, Action.defaultCapabilityFor(ActionType.SCROLL))
    }

    // ─────────────────────────────────────────────────────────────
    // 2. VOICE CONFIRMATION RECOGNITION TESTS
    // ─────────────────────────────────────────────────────────────

    @Test
    fun testVoiceConfirmationNaturalAffirmations() {
        val manager = AccessibilityStateManager.getInstance(context)

        val positiveInputs = listOf(
            "Move on",
            "move on",
            "Hey ALONE, move on please",
            "Enable it",
            "Continue",
            "Go ahead",
            "Proceed",
            "Yes",
            "Allow it",
            "Turn it on",
            "Let's continue",
            "Sure",
            "Ok",
            "Okay"
        )

        for (input in positiveInputs) {
            val result = manager.evaluateVoiceConfirmation(input)
            assertEquals("Input '$input' should be CONFIRMED", VoiceConfirmationResult.CONFIRMED, result)
        }
    }

    @Test
    fun testVoiceConfirmationNaturalCancellations() {
        val manager = AccessibilityStateManager.getInstance(context)

        val negativeInputs = listOf(
            "No",
            "Cancel",
            "Stop",
            "Not now",
            "Don't enable it",
            "Forget it",
            "No thanks",
            "Abort",
            "Leave it"
        )

        for (input in negativeInputs) {
            val result = manager.evaluateVoiceConfirmation(input)
            assertEquals("Input '$input' should be CANCELLED", VoiceConfirmationResult.CANCELLED, result)
        }
    }

    @Test
    fun testVoiceConfirmationAmbiguousHandling() {
        val manager = AccessibilityStateManager.getInstance(context)

        val ambiguousInputs = listOf(
            "What did you say",
            "Who are you",
            "Tell me a joke",
            "Maybe later tomorrow"
        )

        for (input in ambiguousInputs) {
            val result = manager.evaluateVoiceConfirmation(input)
            assertEquals("Input '$input' should be AMBIGUOUS", VoiceConfirmationResult.AMBIGUOUS, result)
        }
    }

    // ─────────────────────────────────────────────────────────────
    // 3. ACCESSIBILITY REQUEST STATE MACHINE TESTS
    // ─────────────────────────────────────────────────────────────

    @Test
    fun testAccessibilityRequestStateMachineLifecycle() {
        val manager = AccessibilityStateManager.getInstance(context)
        manager.resetRequestState()
        assertEquals(AccessibilityRequestState.NONE, manager.requestState.value)

        // Stage request
        var spokenMessage = ""
        manager.requestUserEnableService { spokenMessage = it }

        assertEquals(AccessibilityRequestState.WAITING_FOR_CONFIRMATION, manager.requestState.value)
        assertTrue(manager.isWaitingForConfirmation())
        assertEquals(AccessibilityStateManager.PROMPT_REQUEST_ACCESSIBILITY, spokenMessage)

        // User says cancel
        manager.onUserCancelled()
        assertEquals(AccessibilityRequestState.CANCELLED, manager.requestState.value)

        // Reset
        manager.resetRequestState()
        assertEquals(AccessibilityRequestState.NONE, manager.requestState.value)
    }

    // ─────────────────────────────────────────────────────────────
    // 4. TASK PERSISTENCE AND SERIALIZATION TESTS
    // ─────────────────────────────────────────────────────────────

    @Test
    fun testPendingTaskSerializationRoundTrip() {
        val original = PendingTask(
            taskId = "task_yt_123",
            originalCommand = "Open YouTube and search for AI Introduction",
            domain = "application_control",
            appName = "YouTube",
            appPackage = "com.google.android.youtube",
            operation = "search_and_play",
            parameters = mapOf("query" to "AI Introduction", "selection" to "any"),
            currentStep = 3,
            status = TaskStatus.WAITING_FOR_ACCESSIBILITY,
            resumeAfterAccessibilityEnabled = true,
            requiredCapabilities = setOf(CapabilityType.INTENT, CapabilityType.ACCESSIBILITY)
        )

        val jsonStr = original.toJson()
        val reconstructed = PendingTask.fromJson(jsonStr)

        assertNotNull(reconstructed)
        assertEquals(original.taskId, reconstructed!!.taskId)
        assertEquals(original.originalCommand, reconstructed.originalCommand)
        assertEquals(original.appName, reconstructed.appName)
        assertEquals(original.appPackage, reconstructed.appPackage)
        assertEquals(original.parameters["query"], reconstructed.parameters["query"])
        assertEquals(original.currentStep, reconstructed.currentStep)
        assertEquals(original.status, reconstructed.status)
        assertEquals(original.resumeAfterAccessibilityEnabled, reconstructed.resumeAfterAccessibilityEnabled)
        assertTrue(reconstructed.requiredCapabilities.contains(CapabilityType.ACCESSIBILITY))
    }

    @Test
    fun testPendingTaskToControlTaskReconstruction() {
        val pending = PendingTask(
            taskId = "task_pending_456",
            originalCommand = "Play Telugu Songs",
            domain = "application_control",
            appName = "YouTube",
            appPackage = "com.google.android.youtube",
            operation = "search_and_play",
            parameters = mapOf("query" to "Telugu Songs")
        )

        val controlTask = pending.toControlTask()
        assertEquals("task_pending_456", controlTask.taskId)
        assertEquals("YouTube", controlTask.application.name)
        assertEquals("com.google.android.youtube", controlTask.application.packageName)
        assertEquals("Telugu Songs", controlTask.parameters["query"])
    }

    // ─────────────────────────────────────────────────────────────
    // 5. PAYMENT AND SENSITIVE UI PROTECTION TESTS
    // ─────────────────────────────────────────────────────────────

    @Test
    fun testProtectedApplicationRegistryDetectsFinancialApps() {
        val registry = ProtectedApplicationRegistry.getInstance(context)

        assertTrue(registry.isProtected("com.google.android.apps.nbu.paisa.user")) // Google Pay
        assertTrue(registry.isProtected("com.phonepe.app"))                        // PhonePe
        assertTrue(registry.isProtected("net.one97.paytm"))                        // Paytm
        assertTrue(registry.isProtected("in.org.npci.upiapp"))                     // BHIM
        assertTrue(registry.isProtected("com.sbi.lotusintouch"))                   // YONO SBI
        assertTrue(registry.isProtected("com.x8bit.bitwarden"))                    // Bitwarden

        assertFalse(registry.isProtected("com.google.android.youtube"))
        assertFalse(registry.isProtected("com.android.chrome"))
    }

    @Test
    fun testPaymentProtectionAgentBlocksProtectedForegroundApp() {
        val agent = PaymentProtectionAgent.getInstance(context)
        agent.mode = PaymentProtectionMode.STRICT

        // Payment app in foreground -> automation strictly blocked
        assertFalse(agent.isAutomationPermitted("com.phonepe.app"))
        assertFalse(agent.isAutomationPermitted("com.sbi.lotusintouch"))

        val report = agent.getSecurityReport("com.phonepe.app")
        assertEquals("PROTECTED_APP_ACTIVE", report["security_state"])
        assertEquals("BLOCKED", report["accessibility_automation"])

        // Non-sensitive app in foreground -> automation permitted
        assertTrue(agent.isAutomationPermitted("com.google.android.youtube"))
    }

    @Test
    fun testPaymentProtectionAgentDetectsSensitiveUiElements() {
        val agent = PaymentProtectionAgent.getInstance(context)

        val sensitiveNodeList = listOf(
            UiNodeInfo(
                text = "Enter 6-digit UPI PIN",
                contentDescription = null,
                viewIdResourceName = "pin_input_view",
                className = "android.widget.EditText",
                isClickable = true,
                isEditable = true,
                isScrollable = false,
                bounds = Rect(0, 0, 100, 100)
            )
        )

        assertTrue("Must detect sensitive UPI PIN prompt in UI", agent.containsSensitiveUiContent(sensitiveNodeList))
        assertFalse("Must block automation when sensitive UI is present", agent.isAutomationPermitted("com.example.store", sensitiveNodeList))

        val safeNodeList = listOf(
            UiNodeInfo(
                text = "Search YouTube",
                contentDescription = "Search",
                viewIdResourceName = "search_button",
                className = "android.widget.ImageView",
                isClickable = true,
                isEditable = false,
                isScrollable = false,
                bounds = Rect(0, 0, 50, 50)
            )
        )

        assertFalse(agent.containsSensitiveUiContent(safeNodeList))
        assertTrue(agent.isAutomationPermitted("com.google.android.youtube", safeNodeList))
    }

    // ─────────────────────────────────────────────────────────────
    // 6. TOOL REGISTRY INTEGRATION TESTS
    // ─────────────────────────────────────────────────────────────

    @Test
    fun testAccessibilityToolsAreRegisteredInToolRegistry() {
        val registry = AloneToolRegistry.getOrCreate(context)

        val requiredTools = listOf(
            "accessibility.check_state",
            "accessibility.read_ui",
            "accessibility.find_element",
            "accessibility.click",
            "accessibility.type",
            "accessibility.scroll",
            "accessibility.swipe",
            "accessibility.verify"
        )

        for (toolName in requiredTools) {
            val tool = registry.getTool(toolName)
            assertNotNull("Tool '$toolName' must be registered in AloneToolRegistry", tool)
            assertEquals(toolName, tool!!.name)
        }
    }
}
