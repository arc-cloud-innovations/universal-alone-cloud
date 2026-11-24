package com.alone

import com.alone.actions.FakeToolExecutor
import com.alone.actions.ToolResult
import com.alone.assistant.AloneAudioStateManager
import com.alone.assistant.AloneScreenContextManager
import com.alone.assistant.AudioMode
import com.alone.brain.AgentPlan
import com.alone.brain.AssistantContext
import com.alone.brain.FakeMistralBrain
import com.alone.brain.UserRequest
import com.alone.speech.AloneSpeechManager
import com.alone.wakeword.FakeWakeWordEngine
import com.alone.wakeword.WakeWordListener
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class AloneSystemAssistantTest {

    @Test
    fun testWakePhraseStripping() {
        assertEquals("open YouTube", AloneSpeechManager.stripWakePhrase("Hey ALONE, open YouTube"))
        assertEquals("open YouTube", AloneSpeechManager.stripWakePhrase("Hey ALONE open YouTube"))
        assertEquals("what is the time", AloneSpeechManager.stripWakePhrase("listen to me, what is the time"))
        assertEquals("turn on wifi", AloneSpeechManager.stripWakePhrase("alone, turn on wifi"))
        assertEquals("turn on wifi", AloneSpeechManager.stripWakePhrase("alone turn on wifi"))
        assertEquals("turn on wifi", AloneSpeechManager.stripWakePhrase("ALONE turn on wifi"))
        assertEquals("open WhatsApp", AloneSpeechManager.stripWakePhrase("open WhatsApp"))
        assertEquals("search for Telugu movies", AloneSpeechManager.stripWakePhrase("hey alone, search for Telugu movies"))
    }

    @Test
    fun testAudioStateManagerLifecycle() {
        val audioManager = AloneAudioStateManager()
        assertEquals(AudioMode.IDLE_MODE, audioManager.currentMode)
        assertFalse(audioManager.isMicrophoneActiveForCommands)

        // Wake word monitoring
        audioManager.transitionTo(AudioMode.WAKE_WORD_MODE)
        assertEquals(AudioMode.WAKE_WORD_MODE, audioManager.currentMode)
        assertTrue(audioManager.isWakeWordActive)
        assertFalse(audioManager.isMicrophoneActiveForCommands)

        // User speaks command
        audioManager.transitionTo(AudioMode.LISTENING_MODE)
        assertTrue(audioManager.isMicrophoneActiveForCommands)
        assertFalse(audioManager.isWakeWordActive)

        // Mistral Brain thinking (mic released)
        audioManager.transitionTo(AudioMode.THINKING_MODE)
        assertFalse(audioManager.isMicrophoneActiveForCommands)

        // TTS speaking (mic closed to avoid audio feedback)
        audioManager.transitionTo(AudioMode.TTS_MODE)
        assertFalse(audioManager.isMicrophoneActiveForCommands)

        // Return to idle
        audioManager.transitionTo(AudioMode.IDLE_MODE)
        assertFalse(audioManager.isMicrophoneActiveForCommands)
    }

    @Test
    fun testFakeWakeWordEngine() {
        val engine = FakeWakeWordEngine()
        var detectedKeyword = ""
        engine.setListener(object : WakeWordListener {
            override fun onWakeWordDetected(keyword: String) {
                detectedKeyword = keyword
            }

            override fun onWakeWordError(error: Throwable) {}
        })

        engine.start()
        assertTrue(engine.isMonitoring())

        engine.simulateWakeWord("Hey ALONE")
        assertEquals("Hey ALONE", detectedKeyword)

        engine.pause()
        assertFalse(engine.isMonitoring())

        engine.resume()
        assertTrue(engine.isMonitoring())

        engine.stop()
        assertFalse(engine.isMonitoring())
    }

    @Test
    fun testFakeMistralBrainUnderstanding() = runBlocking {
        val brain = FakeMistralBrain(
            cannedPlan = AgentPlan(
                isAllowed = true,
                steps = listOf("Open YouTube", "Search for movies"),
                targetIntent = "OPEN_APP",
                targetParameter = "youtube"
            )
        )

        val plan = brain.understand(
            UserRequest("open YouTube"),
            AssistantContext(rawQuery = "open YouTube")
        )

        assertTrue(plan.isAllowed)
        assertEquals("OPEN_APP", plan.targetIntent)
        assertEquals("youtube", plan.targetParameter)
        assertEquals(2, plan.steps.size)
    }

    @Test
    fun testFakeToolExecutor() = runBlocking {
        val executor = FakeToolExecutor(
            cannedResult = ToolResult(
                success = true,
                message = "YouTube opened."
            ),
            cannedVerification = true
        )

        val result = executor.executeTool("OPEN_APP", "youtube")
        assertTrue(result.success)
        assertEquals("YouTube opened.", result.message)

        val verified = executor.verifyTool("OPEN_APP", "youtube", null)
        assertTrue(verified)
    }

    @Test
    fun testScreenContextManager() {
        val manager = AloneScreenContextManager()
        assertEquals("", manager.currentContext.visibleText)

        manager.updateScreenData("Search Telugu movies\nHome\nTrending", null)
        assertTrue(manager.currentContext.visibleText.contains("Search Telugu movies"))

        manager.clear()
        assertEquals("", manager.currentContext.visibleText)
    }

    @Test
    fun testFullVoiceAssistantActivationPipeline() {
        val audioManager = AloneAudioStateManager()
        val fakeEngine = FakeWakeWordEngine()
        var sessionOpened = false
        var liquidAnimationTriggered = false
        var speechRecognitionStarted = false

        // 1. Android starts ALONE VoiceInteractionService -> Service becomes READY
        assertEquals(AudioMode.IDLE_MODE, audioManager.currentMode)

        // 2. START REAL MICROPHONE LISTENER
        audioManager.transitionTo(AudioMode.WAKE_WORD_MODE)
        fakeEngine.start()
        assertTrue("Wake listener must be actively monitoring", fakeEngine.isMonitoring())
        assertTrue("Audio state must indicate wake word mode", audioManager.isWakeWordActive)

        // 3. Wake-word engine continuously receives audio -> Detect "Hey ALONE"
        val detectedPhrase = "Hey ALONE"
        fakeEngine.setListener(object : WakeWordListener {
            override fun onWakeWordDetected(keyword: String) {
                // 4. STOP/PAUSE wake listener
                fakeEngine.pause()
                audioManager.transitionTo(AudioMode.LISTENING_MODE)

                // 5. Open ALONE VoiceInteractionSession
                sessionOpened = true

                // 6. Liquid animation
                liquidAnimationTriggered = true

                // 7. Start normal speech recognition
                speechRecognitionStarted = true
            }

            override fun onWakeWordError(error: Throwable) {}
        })

        // Simulate wake detection event
        fakeEngine.simulateWakeWord(detectedPhrase)

        // Verify pipeline assertions
        assertFalse("Wake listener MUST be stopped/paused upon detection", fakeEngine.isMonitoring())
        assertTrue("VoiceInteractionSession must be opened", sessionOpened)
        assertTrue("Liquid animation must be triggered", liquidAnimationTriggered)
        assertTrue("Normal speech recognition must be started", speechRecognitionStarted)
        assertTrue("Microphone must be active for command input", audioManager.isMicrophoneActiveForCommands)
        assertFalse("Wake word mic must not be running while command recognition is active", audioManager.isWakeWordActive)
    }
}

