package com.alone.ui

import android.widget.TextView
import com.alone.assistant.AssistantState

class AssistantScreen(
    private val voiceOrb: VoiceOrb,
    private val voiceWave: VoiceWave,
    private val transcriptView: TextView
) {
    fun onStateChanged(state: AssistantState, detail: String) {
        voiceOrb.updateState(state)
        voiceWave.renderState(state, detail)
    }

    fun onTranscript(speaker: String, text: String) {
        transcriptView.text = "$speaker: $text"
    }

    fun onRmsChanged(rmsdB: Float) {
        voiceOrb.onRmsChanged(rmsdB)
    }
}
