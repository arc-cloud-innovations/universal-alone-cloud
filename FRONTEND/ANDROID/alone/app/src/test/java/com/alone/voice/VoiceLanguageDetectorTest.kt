package com.alone.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceLanguageDetectorTest {

    @Test
    fun testDetectEnglish() {
        val text = "Good morning sir, how can I help you today?"
        val detected = VoiceLanguageDetector.detectLanguage(text)
        assertEquals(VoiceLanguage.ENGLISH, detected)
    }

    @Test
    fun testDetectTelugu() {
        val text = "శుభోదయం సర్, నేను మీకు ఎలా సహాయపడగలను?"
        val detected = VoiceLanguageDetector.detectLanguage(text)
        assertEquals(VoiceLanguage.TELUGU, detected)
    }

    @Test
    fun testDetectMixed() {
        val text = "Sir, YouTube open చేశాను."
        val detected = VoiceLanguageDetector.detectLanguage(text)
        assertEquals(VoiceLanguage.MIXED, detected)
    }

    @Test
    fun testDetectBlankDefaultsToEnglish() {
        assertEquals(VoiceLanguage.ENGLISH, VoiceLanguageDetector.detectLanguage(""))
        assertEquals(VoiceLanguage.ENGLISH, VoiceLanguageDetector.detectLanguage("   "))
    }

    @Test
    fun testSegmentationPureEnglish() {
        val text = "Battery level is eighty percent."
        val segments = VoiceLanguageDetector.segment(text)
        assertEquals(1, segments.size)
        assertEquals("Battery level is eighty percent.", segments[0].text)
        assertEquals(VoiceLanguage.ENGLISH, segments[0].language)
    }

    @Test
    fun testSegmentationPureTelugu() {
        val text = "బ్యాటరీ స్థాయి ఎనభై శాతం ఉంది."
        val segments = VoiceLanguageDetector.segment(text)
        assertEquals(1, segments.size)
        assertEquals("బ్యాటరీ స్థాయి ఎనభై శాతం ఉంది.", segments[0].text)
        assertEquals(VoiceLanguage.TELUGU, segments[0].language)
    }

    @Test
    fun testSegmentationMixedSentence() {
        val text = "Sir, YouTube open చేశాను."
        val segments = VoiceLanguageDetector.segment(text)
        assertTrue("Expected at least 2 segments for mixed sentence", segments.size >= 2)
        assertEquals(VoiceLanguage.ENGLISH, segments[0].language)
        assertEquals(VoiceLanguage.TELUGU, segments.last().language)
    }

    @Test
    fun testSegmentationMultiSwitchSentence() {
        val text = "Sir, YouTube open చేశాను. Telugu movies కోసం search చేస్తున్నాను."
        val segments = VoiceLanguageDetector.segment(text)
        assertTrue("Should have multiple segments", segments.size >= 2)
        // Verify no empty segments exist
        for (seg in segments) {
            assertTrue("Segment text should not be blank", seg.text.isNotBlank())
        }
    }

    @Test
    fun testUnicodeRangeTelugu() {
        assertTrue(VoiceLanguageDetector.isTeluguChar('అ'))
        assertTrue(VoiceLanguageDetector.isTeluguChar('క'))
        assertTrue(VoiceLanguageDetector.isTeluguChar('్'))
        assertTrue(VoiceLanguageDetector.isTeluguChar('ం'))
        org.junit.Assert.assertFalse(VoiceLanguageDetector.isTeluguChar('A'))
        org.junit.Assert.assertFalse(VoiceLanguageDetector.isTeluguChar('1'))
    }
}
