package com.alone.tools

import android.content.Context
import com.alone.assistant.results.AssistantResult

/**
 * Interface representing an executable assistant capability/tool.
 */
interface AssistantTool {
    val name: String
    val description: String
    val requiredPermissions: List<String>
    val requiresConfirmation: Boolean

    suspend fun execute(context: Context, parameters: Map<String, Any>): AssistantResult
}
