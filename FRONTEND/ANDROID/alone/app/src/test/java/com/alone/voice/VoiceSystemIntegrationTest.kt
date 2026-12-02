package com.alone.voice

import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

class VoiceSystemIntegrationTest {

    @Test
    fun testVoiceProfileCharacteristics() {
        val profile = AloneVoiceProfile()
        // Calm, deep, controlled futuristic characteristics
        assertEquals(0.92f, profile.speakingRate, 0.001f)
        assertEquals(0.82f, profile.pitch, 0.001f)
        assertEquals(Locale("en", "IN"), profile.getLocaleFor(VoiceLanguage.ENGLISH))
        assertEquals(Locale("te", "IN"), profile.getLocaleFor(VoiceLanguage.TELUGU))

        val customized = profile.copy(speakingRate = 1.0f, pitch = 0.9f)
        assertEquals(1.0f, customized.clampedSpeakingRate(), 0.001f)
        assertEquals(0.9f, customized.clampedPitch(), 0.001f)
    }

    @Test
    fun testVoiceResultStatus() {
        val success = VoiceResult.Success("Completed")
        assertTrue(success.isSuccess)
        assertFalse(success.isError)

        val error = VoiceResult.Error(
            VoiceErrorCode.VOICE_LANGUAGE_UNAVAILABLE,
            "Telugu voice data missing"
        )
        assertFalse(error.isSuccess)
        assertTrue(error.isError)
        assertEquals(VoiceErrorCode.VOICE_LANGUAGE_UNAVAILABLE, error.code)
    }

    @Test
    fun testVoiceLanguageTagsAndPreferences() {
        assertEquals("en-IN", VoiceLanguage.ENGLISH.tag)
        assertEquals("te-IN", VoiceLanguage.TELUGU.tag)
        assertEquals("en-IN+te-IN", VoiceLanguage.MIXED.tag)

        assertEquals(VoiceLanguage.ENGLISH, VoiceLanguage.fromPreference("ENGLISH"))
        assertEquals(VoiceLanguage.TELUGU, VoiceLanguage.fromPreference("TELUGU"))
        assertEquals(VoiceLanguage.MIXED, VoiceLanguage.fromPreference("MIXED"))
        assertEquals(VoiceLanguage.MIXED, VoiceLanguage.fromPreference("ENGLISH + TELUGU"))
        assertNull(VoiceLanguage.fromPreference("UNKNOWN"))
    }

    @Test
    fun testMockVoiceProviderExecution() {
        var energyPulseReceived = false
        val mockProvider = object : VoiceProvider {
            override val name: String = "MockProvider"
            override val isInitialized: Boolean = true

            override suspend fun initialize(): VoiceResult = VoiceResult.Success()

            override suspend fun speak(
                text: String,
                language: VoiceLanguage,
                profile: AloneVoiceProfile,
                onAudioEnergy: ((Float) -> Unit)?,
                onComplete: (() -> Unit)?
            ): VoiceResult {
                onAudioEnergy?.invoke(0.8f)
                energyPulseReceived = true
                onComplete?.invoke()
                return VoiceResult.Success()
            }

            override fun stop() {}
            override fun pause() {}
            override fun resume() {}
            override fun isSpeaking(): Boolean = false
            override fun supports(language: VoiceLanguage): Boolean = true
            override fun release() {}
        }

        assertTrue(mockProvider.isInitialized)
        assertEquals("MockProvider", mockProvider.name)
        assertTrue(mockProvider.supports(VoiceLanguage.TELUGU))
    }

    @Test
    fun testComplexMixedSentenceSegmentation() {
        val input = "Sir, I opened YouTube and searched for తెలుగు పాటలు."
        val normalized = SpeechTextNormalizer.normalize(input)
        val segments = VoiceLanguageDetector.segment(normalized)

        assertTrue(segments.size >= 2)
        assertEquals(VoiceLanguage.ENGLISH, segments[0].language)
        assertTrue(segments[0].text.contains("Sir"))
        assertEquals(VoiceLanguage.TELUGU, segments.last().language)
        assertTrue(segments.last().text.contains("తెలుగు"))
    }

    @Test
    fun testMixedSentenceWithNumbersAndTelugu() {
        val input = "Battery is at 50% now, దయచేసి charge చేయండి."
        val normalized = SpeechTextNormalizer.normalize(input)
        assertEquals("Battery is at 50 percent now, దయచేసి charge చేయండి.", normalized)

        val segments = VoiceLanguageDetector.segment(normalized)
        assertTrue(segments.isNotEmpty())
        assertEquals(VoiceLanguage.ENGLISH, segments[0].language)
    }
}
