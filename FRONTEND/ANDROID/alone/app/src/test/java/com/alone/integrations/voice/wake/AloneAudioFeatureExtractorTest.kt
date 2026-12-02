package com.alone.integrations.voice.wake

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.sin
import kotlin.math.PI

class AloneAudioFeatureExtractorTest {

    @Test
    fun testFeatureShapeAndStandardization() {
        val sampleRate = 16000
        val testAudio = FloatArray(sampleRate) { i ->
            (0.5 * sin(2.0 * PI * 1000.0 * i / sampleRate)).toFloat()
        }

        val features = AloneAudioFeatureExtractor.extractFeatures(testAudio)

        // Features must flatten to exactly 100 frames * 40 mel bands = 4000 values
        assertEquals(4000, features.size)

        // Verify standardization (mean ~ 0, std ~ 1)
        var sum = 0.0
        for (v in features) sum += v
        val mean = sum / features.size
        assertEquals(0.0, mean, 0.05)

        var varSum = 0.0
        for (v in features) {
            val d = v - mean
            varSum += d * d
        }
        val std = Math.sqrt(varSum / features.size)
        assertEquals(1.0, std, 0.05)
    }

    @Test
    fun testShortAudioPaddedProperly() {
        val shortAudio = FloatArray(8000) { 0.1f } // 0.5s audio
        val features = AloneAudioFeatureExtractor.extractFeatures(shortAudio)
        assertEquals(4000, features.size)
    }

    @Test
    fun testLongAudioCroppedProperly() {
        val longAudio = FloatArray(32000) { 0.1f } // 2.0s audio
        val features = AloneAudioFeatureExtractor.extractFeatures(longAudio)
        assertEquals(4000, features.size)
    }
}
