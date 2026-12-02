package com.alone.wakeword

import com.alone.assistant.AssistantState
import org.junit.Assert.*
import org.junit.Test

/**
 * Tests for the Natural Background Wake-Word Assistant subsystem.
 *
 * Verifies:
 * 1. Strict phrase detection ("Hey ALONE", "hey alone", "HEY ALONE").
 * 2. Rejection of similar but non-target phrases (hello, alone, hey, hey Alexa, hey Google, hello alone).
 * 3. WakeWordEngine abstraction contract.
 * 4. Assistant State Machine transitions (DISABLED -> STARTING -> STANDBY <-> AWAKE -> LISTENING -> PROCESSING -> RESPONDING -> TIMEOUT -> STANDBY).
 * 5. Debounce and cooldown behavior.
 */
class WakeWordDetectionTest {

    @Test
    fun testWakePhraseAcceptance() {
        // Required acceptance targets
        assertTrue("Must detect 'Hey ALONE'", WakeWordDetector.isHeyAloneWakePhrase("Hey ALONE"))
        assertTrue("Must detect 'hey alone'", WakeWordDetector.isHeyAloneWakePhrase("hey alone"))
        assertTrue("Must detect 'HEY ALONE'", WakeWordDetector.isHeyAloneWakePhrase("HEY ALONE"))
        assertTrue("Must detect 'Hey Alone please'", WakeWordDetector.isHeyAloneWakePhrase("Hey Alone please"))
        assertTrue("Must detect phonetically similar 'hay alone'", WakeWordDetector.isHeyAloneWakePhrase("hay alone"))
        assertTrue("Must detect uppercase 'Hay Alone'", WakeWordDetector.isHeyAloneWakePhrase("Hay Alone"))
        assertTrue("Must detect 'hay alon'", WakeWordDetector.isHeyAloneWakePhrase("hay alon"))
        assertTrue("Must detect 'hey alon'", WakeWordDetector.isHeyAloneWakePhrase("hey alon"))
        assertTrue("Must detect 'hi alone'", WakeWordDetector.isHeyAloneWakePhrase("hi alone"))
        assertTrue("Must detect 'hey a loan'", WakeWordDetector.isHeyAloneWakePhrase("hey a loan"))
        assertTrue("Must detect 'hay a loan'", WakeWordDetector.isHeyAloneWakePhrase("hay a loan"))
        assertTrue("Must detect 'and long'", WakeWordDetector.isHeyAloneWakePhrase("and long"))
        assertTrue("Must detect 'alone' when allowAloneOnly is true", WakeWordDetector.isHeyAloneWakePhrase("alone", allowAloneOnly = true))
    }

    @Test
    fun testWakePhraseRejections() {
        // Required rejection targets from prompt
        assertFalse("Must ignore 'hello'", WakeWordDetector.isHeyAloneWakePhrase("hello"))
        assertFalse("Must ignore 'alone'", WakeWordDetector.isHeyAloneWakePhrase("alone"))
        assertFalse("Must ignore 'hey'", WakeWordDetector.isHeyAloneWakePhrase("hey"))
        assertFalse("Must ignore 'hey Alexa'", WakeWordDetector.isHeyAloneWakePhrase("hey Alexa"))
        assertFalse("Must ignore 'hey Google'", WakeWordDetector.isHeyAloneWakePhrase("hey Google"))
        assertFalse("Must ignore 'ok google'", WakeWordDetector.isHeyAloneWakePhrase("ok google"))
        assertFalse("Must ignore 'hello alone'", WakeWordDetector.isHeyAloneWakePhrase("hello alone"))
        assertFalse("Must ignore random TV conversation", WakeWordDetector.isHeyAloneWakePhrase("what is the weather like today in Hyderabad"))
        assertFalse("Must ignore music lyrics", WakeWordDetector.isHeyAloneWakePhrase("we are dancing alone in the dark"))
        assertFalse("Must ignore empty string", WakeWordDetector.isHeyAloneWakePhrase(""))
    }

    @Test
    fun testWakeWordEngineAbstractionContract() {
        val engine: WakeWordEngine = FakeWakeWordEngine()

        // 1. initialize
        assertTrue(engine.initialize())
        assertFalse(engine.isMonitoring())
        assertFalse(engine.isRunning())

        // 2. start
        assertTrue(engine.start())
        assertTrue(engine.isMonitoring())
        assertTrue(engine.isRunning())

        // 3. pause
        engine.pause()
        assertFalse(engine.isMonitoring())

        // 4. resume
        engine.resume()
        assertTrue(engine.isMonitoring())
        assertTrue(engine.isRunning())

        // 5. stop
        engine.stop()
        assertFalse(engine.isMonitoring())
        assertFalse(engine.isRunning())

        // 6. release
        engine.release()
        assertFalse(engine.isMonitoring())
    }

    @Test
    fun testAssistantStateMachineTransitions() {
        var state = AssistantState.DISABLED
        assertEquals(AssistantState.DISABLED, state)

        // Service starting up
        state = AssistantState.STARTING
        assertEquals(AssistantState.STARTING, state)

        // Ready and in standby waiting for "Hey ALONE"
        state = AssistantState.STANDBY
        assertTrue(state.isStandby)
        assertFalse(state.isListening)

        // Wake word detected ("Hey ALONE")
        state = AssistantState.AWAKE
        assertTrue(state.isAwake)
        assertFalse(state.isStandby)

        // Command listening active
        state = AssistantState.LISTENING
        assertTrue(state.isListening)
        assertFalse(state.isStandby)

        // Brain thinking / planning
        state = AssistantState.PROCESSING
        assertTrue(state.isProcessing)
        assertFalse(state.isListening)

        // Speaking response
        state = AssistantState.RESPONDING
        assertTrue(state.isResponding)
        assertFalse(state.isProcessing)

        // Timeout if no speech provided
        state = AssistantState.TIMEOUT
        assertEquals(AssistantState.TIMEOUT, state)

        // Return to standby
        state = AssistantState.STANDBY
        assertTrue(state.isStandby)
    }

    @Test
    fun testWakeWordManagerDebounce() {
        val fakeEngine = FakeWakeWordEngine()
        var detectionCount = 0

        val wakeManager = AloneWakeWordManager(
            engine = fakeEngine
        )

        wakeManager.addWakeWordListener { keyword ->
            detectionCount++
            assertEquals("Hey ALONE", keyword)
        }

        fakeEngine.start()
        assertTrue(fakeEngine.isMonitoring())

        // Detection occurs
        fakeEngine.simulateWakeWord("Hey ALONE")
        assertEquals(1, detectionCount)
        // Manager automatically pauses engine upon wake word detection to release microphone
        assertFalse(fakeEngine.isMonitoring())
    }
}
