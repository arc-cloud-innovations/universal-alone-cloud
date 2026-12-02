package com.alone.integrations.voice.wake

import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class AloneWakeControllerTest {

    private lateinit var controller: AloneWakeController
    private lateinit var testAdapter: TestWakeDetectionAdapter
    private var activatedKeyword: String? = null
    private var activationCount = 0
    private var sessionCompletedCount = 0
    private var lastError: AloneWakeError? = null
    private var sessionCoordinatorActive = false
    private var coordinatorStartVoiceSessionCalled = false

    private val testHandler = object : AloneWakeActivationHandler {
        override fun onWakeActivated(activation: AloneWakeActivation) {
            activatedKeyword = activation.keyword
            activationCount++
        }

        override fun onSessionCompleted() {
            sessionCompletedCount++
        }

        override fun onWakeError(error: AloneWakeError) {
            lastError = error
        }
    }

    private val testCoordinator = object : AloneWakeSessionCoordinator {
        override fun isVoiceSessionActive(): Boolean = sessionCoordinatorActive

        override fun startVoiceSession(activation: AloneWakeActivation): Boolean {
            coordinatorStartVoiceSessionCalled = true
            return true
        }

        override fun onSessionFinished() {
            // Coordinator session finished
        }
    }

    @Before
    fun setup() {
        activationCount = 0
        sessionCompletedCount = 0
        activatedKeyword = null
        lastError = null
        sessionCoordinatorActive = false
        coordinatorStartVoiceSessionCalled = false

        testAdapter = TestWakeDetectionAdapter(hardwareSupported = false)
        val config = AloneWakeConfig(
            primaryWakeWord = "ALONE",
            secondaryWakeWords = listOf("Hey ALONE"),
            isEnabled = true,
            debounceWindowMs = 500L
        )
        controller = AloneWakeController(
            context = null,
            config = config,
            detectionAdapter = testAdapter
        )
        controller.setActivationHandler(testHandler)
        controller.setSessionCoordinator(testCoordinator)
    }

    // 1. Initial State Disabled
    @Test
    fun test1_InitialStateDisabled() {
        assertEquals(AloneWakeState.DISABLED, controller.currentState)
        assertFalse(controller.isInStandby)
    }

    // 2. Enable transitions to SOFTWARE_STANDBY or HARDWARE_STANDBY
    @Test
    fun test2_EnableTransitionsToStandby() {
        assertTrue(controller.enable())
        assertEquals(AloneWakeState.SOFTWARE_STANDBY, controller.currentState)
        assertTrue(controller.isInStandby)
    }

    // 3. Disable transitions back to DISABLED
    @Test
    fun test3_DisableTransitionsToDisabled() {
        controller.enable()
        controller.disable()
        assertEquals(AloneWakeState.DISABLED, controller.currentState)
        assertFalse(testAdapter.isMonitoring())
    }

    // 4. Missing permission transitions to PERMISSION_REQUIRED
    @Test
    fun test4_MissingPermissionTransitions() {
        val deniedPermissionManager = object : AloneWakePermissionManager(null) {
            override val hasMicrophonePermission: Boolean
                get() = false
        }
        val permissionController = AloneWakeController(
            context = null,
            permissionManager = deniedPermissionManager,
            detectionAdapter = testAdapter
        )
        permissionController.setActivationHandler(testHandler)
        val enabled = permissionController.enable()
        assertFalse(enabled)
        assertEquals(AloneWakeState.PERMISSION_REQUIRED, permissionController.currentState)
        assertNotNull(lastError)
        assertTrue(lastError is AloneWakeError.PermissionDenied)
    }

    // 5. Hardware unsupported transitions cleanly to SOFTWARE_STANDBY
    @Test
    fun test5_HardwareUnsupportedFallsBackToSoftwareStandby() {
        testAdapter.hardwareSupported = false
        controller.enable()
        assertEquals(AloneWakeState.SOFTWARE_STANDBY, controller.currentState)
    }

    // 6. Hardware supported transitions to HARDWARE_STANDBY
    @Test
    fun test6_HardwareSupportedTransitionsToHardwareStandby() {
        val hwAdapter = TestWakeDetectionAdapter(hardwareSupported = true)
        val hwController = AloneWakeController(context = null, detectionAdapter = hwAdapter)
        hwController.enable()
        assertEquals(AloneWakeState.HARDWARE_STANDBY, hwController.currentState)
    }

    // 7. Duplicate activation rejected within debounce window
    @Test
    fun test7_DuplicateActivationRejectedWithinDebounce() {
        controller.enable()
        assertTrue(controller.onKeywordDetected("ALONE"))
        assertEquals(1, activationCount)
        assertEquals(AloneWakeState.LISTENING, controller.currentState)

        // Attempt second activation immediately
        val second = controller.onKeywordDetected("ALONE")
        assertFalse(second)
        assertEquals(1, activationCount)
    }

    // 8. Active voice session collision rejected / deferred
    @Test
    fun test8_ActiveVoiceSessionCollisionRejected() {
        controller.enable()
        sessionCoordinatorActive = true // Voice pipeline is already active

        val accepted = controller.onKeywordDetected("ALONE")
        assertFalse(accepted)
        assertEquals(0, activationCount)
        assertNotNull(lastError)
        assertTrue(lastError is AloneWakeError.SessionCollision)
    }

    // 9. Accepted activation triggers coordinator and enters LISTENING
    @Test
    fun test9_AcceptedActivationTriggersCoordinatorAndListening() {
        controller.enable()
        val accepted = controller.onKeywordDetected("ALONE")
        assertTrue(accepted)
        assertTrue(coordinatorStartVoiceSessionCalled)
        assertEquals(1, activationCount)
        assertEquals("ALONE", activatedKeyword)
        assertEquals(AloneWakeState.LISTENING, controller.currentState)
    }

    // 10. Permission revocation transitions to PERMISSION_REQUIRED
    @Test
    fun test10_PermissionRevocationTransitions() {
        controller.enable()
        assertTrue(controller.isInStandby)
        controller.notifyPermissionRevoked()
        assertEquals(AloneWakeState.PERMISSION_REQUIRED, controller.currentState)
    }

    // 11. Microphone busy state transitions and safe resume
    @Test
    fun test11_MicrophoneBusyStateAndResume() {
        controller.enable()
        controller.notifyMicrophoneBusy()
        assertEquals(AloneWakeState.MICROPHONE_BUSY, controller.currentState)

        // Wake detection should be rejected when mic is busy
        val rejected = controller.onKeywordDetected("ALONE")
        assertFalse(rejected)

        // Release mic -> returns to standby
        controller.notifyMicrophoneReleased()
        assertEquals(AloneWakeState.SOFTWARE_STANDBY, controller.currentState)
    }

    // 12. Full lifecycle: STANDBY -> WAKE_DETECTED -> ACTIVATING -> LISTENING -> PROCESSING -> RESPONDING -> RETURNING_TO_STANDBY -> STANDBY
    @Test
    fun test12_FullLifecycleTransition() {
        controller.enable()
        assertEquals(AloneWakeState.SOFTWARE_STANDBY, controller.currentState)

        // Wake detected & activated
        assertTrue(controller.onKeywordDetected("ALONE"))
        assertEquals(AloneWakeState.LISTENING, controller.currentState)

        // STT finishes, Mistral starts
        controller.notifyProcessing()
        assertEquals(AloneWakeState.PROCESSING, controller.currentState)

        // Mistral produces answer, TTS starts speaking
        controller.notifyResponding()
        assertEquals(AloneWakeState.RESPONDING, controller.currentState)

        // Response concludes
        controller.notifySessionEnded()
        assertEquals(AloneWakeState.SOFTWARE_STANDBY, controller.currentState)
        assertEquals(1, sessionCompletedCount)
    }

    // 13. Case-insensitivity and variant matching
    @Test
    fun test13_CaseInsensitiveAndVariantMatching() {
        controller.enable()
        assertTrue(controller.onKeywordDetected("alone"))
        assertEquals("alone", activatedKeyword)

        controller.notifySessionEnded()
        Thread.sleep(600) // Exceed debounce window

        assertTrue(controller.onKeywordDetected("Hey ALONE"))
        assertEquals("Hey ALONE", activatedKeyword)
    }

    // 14. Unknown keywords ignored
    @Test
    fun test14_UnknownKeywordIgnored() {
        controller.enable()
        val accepted = controller.onKeywordDetected("Hey Google")
        assertFalse(accepted)
        assertEquals(0, activationCount)
        assertEquals(AloneWakeState.SOFTWARE_STANDBY, controller.currentState)
    }

    // 15. Disabled in config cannot be enabled
    @Test
    fun test15_DisabledConfigPreventsEnable() {
        val disabledConfig = AloneWakeConfig(isEnabled = false)
        val disabledController = AloneWakeController(config = disabledConfig)
        val enabled = disabledController.enable()
        assertFalse(enabled)
        assertEquals(AloneWakeState.DISABLED, disabledController.currentState)
    }

    // 16. Simulated adapter detection triggers controller
    @Test
    fun test16_SimulatedAdapterDetectionTriggersController() {
        controller.enable()
        testAdapter.emitTestActivation(keyword = "ALONE", confidence = 0.95f)
        assertEquals(1, activationCount)
        assertEquals("ALONE", activatedKeyword)
        assertEquals(AloneWakeState.LISTENING, controller.currentState)
    }
}
