package com.alone.chat

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AgentMode {
    GENERAL;

    val isGitHub: Boolean get() = false
    val isGeneral: Boolean get() = true
}

/**
 * Manages active ALONE Execution Mode (always GENERAL).
 */
class AgentModeManager private constructor(private val context: Context) {

    private val _mode = MutableStateFlow(AgentMode.GENERAL)
    val mode: StateFlow<AgentMode> = _mode.asStateFlow()

    companion object {
        @Volatile
        private var instance: AgentModeManager? = null

        fun getInstance(context: Context): AgentModeManager {
            return instance ?: synchronized(this) {
                instance ?: AgentModeManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
