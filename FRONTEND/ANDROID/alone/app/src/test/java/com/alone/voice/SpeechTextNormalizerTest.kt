package com.alone.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class SpeechTextNormalizerTest {

    @Test
    fun testNormalizePercentage() {
        val input = "Battery is at 25% now."
        val normalized = SpeechTextNormalizer.normalize(input)
        assertEquals("Battery is at 25 percent now.", normalized)
    }

    @Test
    fun testNormalizeRupeeSymbol() {
        val input = "Your balance is ₹500 today."
        val normalized = SpeechTextNormalizer.normalize(input)
        assertEquals("Your balance is 500 rupees today.", normalized)
    }

    @Test
    fun testNormalizeRupeeText() {
        val input = "You received Rs. 1500 from John."
        val normalized = SpeechTextNormalizer.normalize(input)
        assertEquals("You received 1500 rupees from John.", normalized)
    }

    @Test
    fun testNormalizeTime() {
        val input = "Meeting is at 12:30 tomorrow."
        val normalized = SpeechTextNormalizer.normalize(input)
        assertEquals("Meeting is at 12 30 tomorrow.", normalized)
    }

    @Test
    fun testNormalizeTimeExactHour() {
        val input = "Alarm set for 10:00 morning."
        val normalized = SpeechTextNormalizer.normalize(input)
        assertEquals("Alarm set for 10 o'clock morning.", normalized)
    }

    @Test
    fun testNormalizeUrls() {
        val input = "Check https://www.youtube.com/watch?v=123 for details."
        val normalized = SpeechTextNormalizer.normalize(input)
        assertEquals("Check youtube link for details.", normalized)
    }

    @Test
    fun testNormalizeMarkdownFormatting() {
        val input = "**Important:** Please check `system_log` and *confirm*."
        val normalized = SpeechTextNormalizer.normalize(input)
        assertEquals("Important: Please check system_log and confirm.", normalized)
    }

    @Test
    fun testNormalizeRepeatedPunctuationAndSpacing() {
        val input = "Task completed successfully!!!   Checking status..."
        val normalized = SpeechTextNormalizer.normalize(input)
        assertEquals("Task completed successfully! Checking status.", normalized)
    }
}
