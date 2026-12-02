package com.alone.ui

import android.content.Context
import android.widget.TextView
import com.alone.assistant.AssistantState

class VoiceWave(private val statusTextView: TextView) {
    fun renderState(state: AssistantState, detail: String = "") {
        val label = when (state) {
            AssistantState.IDLE, AssistantState.LISTENING_FOR_WAKE_WORD -> if (detail.isNotBlank()) detail else "Waiting for 'Hey ALONE'..."
            AssistantState.WAKE_DETECTED -> "✦ Wake Detected: Hey ALONE ✦"
            AssistantState.ACTIVATING -> "✦ Activating... ✦"
            AssistantState.LISTENING -> "───∿∿ ( Listening... ) ∿∿───"
            AssistantState.PROCESSING, AssistantState.THINKING -> "✦ Thinking... ✦"
            AssistantState.PLANNING -> "✦ Planning task... ✦"
            AssistantState.EXECUTING -> "⚡ Executing action... ⚡"
            AssistantState.VERIFYING -> "🔍 Verifying state... 🔍"
            AssistantState.OBSERVING -> "👁 Observing screen... 👁"
            AssistantState.COMPLETED -> "✔ Done ✔"
            AssistantState.SPEAKING -> "«« ( ALONE Speaking ) »»"
            AssistantState.COOLDOWN -> "Ready"
            AssistantState.ERROR -> "✖ Issue: $detail"
            else -> "Ready"
        }
        statusTextView.text = label
    }
}
