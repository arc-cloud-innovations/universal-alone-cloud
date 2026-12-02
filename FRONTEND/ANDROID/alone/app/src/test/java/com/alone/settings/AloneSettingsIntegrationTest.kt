package com.alone.settings

import com.alone.brain.StoneConfig
import com.alone.ui.visualizer.LiquidState
import org.junit.Assert.*
import org.junit.Test

class AloneSettingsIntegrationTest {

    @Test
    fun testDefaultSettingsConfiguration() {
        val settings = AloneSettings()
        assertTrue(settings.assistantEnabled)
        assertTrue(settings.wakeWordEnabled)
        assertEquals("Medium", settings.wakeWordSensitivity)
        assertEquals(StoneConfig.MODEL_STONE_1_0, settings.selectedMistralModel)
        assertTrue(settings.reasoningMode)
        assertTrue(settings.toolCallingEnabled)
        assertTrue(settings.screenContextEnabled)
        assertTrue(settings.liquidVisualizerEnabled)
    }

    @Test
    fun testStoneModelTiers() {
        assertEquals(StoneConfig.MODEL_MINISTRAL_8B, StoneConfig.MODEL_STONE_1_0)
        assertEquals(StoneConfig.MODEL_MINISTRAL_3B, StoneConfig.MODEL_STONE_FAST)
        assertEquals(StoneConfig.MODEL_MISTRAL_SMALL, StoneConfig.MODEL_STONE_RESEARCH)
    }

    @Test
    fun testLiquidIntelligenceStates() {
        val states = LiquidState.values()
        assertTrue(states.contains(LiquidState.ALONE_IDLE))
        assertTrue(states.contains(LiquidState.WAKE_DETECTED))
        assertTrue(states.contains(LiquidState.LISTENING))
        assertTrue(states.contains(LiquidState.THINKING))
        assertTrue(states.contains(LiquidState.RESPONDING))
        assertTrue(states.contains(LiquidState.DISMISSING))

        // Shader index monotonic ordering
        assertTrue(LiquidState.ALONE_IDLE.shaderIndex < LiquidState.WAKE_DETECTED.shaderIndex)
        assertTrue(LiquidState.WAKE_DETECTED.shaderIndex < LiquidState.LISTENING.shaderIndex)
    }

    @Test
    fun testSystemStatusInitialState() {
        val status = SystemStatusState()
        assertFalse(status.isDefaultAssistant)
        assertFalse(status.isWakeWordModelInstalled)
        assertEquals("Wake-word model not installed", status.wakeWordModelDetail)
        assertTrue(status.isLiquidIntelligenceReady)
    }
}
