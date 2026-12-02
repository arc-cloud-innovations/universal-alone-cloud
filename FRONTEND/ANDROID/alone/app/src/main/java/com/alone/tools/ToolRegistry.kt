package com.alone.tools

import android.content.Context
import com.alone.brain.MistralClient
import com.alone.naturallanguage.models.ActionResult
import com.alone.tools.model.ToolDefinition
import com.alone.tools.providers.CalendarProvider
import com.alone.tools.providers.ContactsSearchProvider
import com.alone.tools.providers.FileSearchProvider
import com.alone.tools.providers.KnowledgeAnswerProvider
import com.alone.tools.providers.ScreenAnalysisProvider
import com.alone.voice.VoiceLogger
import java.util.concurrent.ConcurrentHashMap

/**
 * Central registry of all controlled Android tools available to the ALONE Agent.
 * The reasoning brain is strictly forbidden from executing arbitrary code;
 * all actions must be dispatched through this registry.
 */
class ToolRegistry(
    private val context: Context,
    val mistralClient: MistralClient = MistralClient()
) {

    val contactsProvider by lazy { ContactsSearchProvider(context) }
    val calendarProvider by lazy { CalendarProvider(context) }
    val fileProvider by lazy { FileSearchProvider(context) }
    val knowledgeProvider by lazy { KnowledgeAnswerProvider(context, mistralClient) }
    val screenProvider by lazy { ScreenAnalysisProvider(context) }

    private val tools = ConcurrentHashMap<String, ToolDefinition>()

    init {
        registerDefaults()
    }

    private fun registerDefaults() {
        val appTools = AppTools(context).getTools()
        val deviceTools = DeviceTools(context).getTools()
        val screenTools = ScreenTools(context).getTools()
        val a11yTools = AccessibilityTools(context).getTools()
        val mediaTools = MediaTools(context).getTools()
        val webTools = WebTools(context).getTools()

        (appTools + deviceTools + screenTools + a11yTools + mediaTools + webTools).forEach { register(it) }
        VoiceLogger.tool("ToolRegistry initialized with ${tools.size} controlled tools.")
    }

    fun register(tool: ToolDefinition) {
        tools[tool.name.lowercase()] = tool
    }

    fun getTool(name: String): ToolDefinition? = tools[name.lowercase()]

    fun getAllTools(): List<ToolDefinition> = tools.values.toList()

    suspend fun executeTool(name: String, parameters: Map<String, Any> = emptyMap()): ActionResult {
        val tool = getTool(name)
        if (tool == null) {
            VoiceLogger.error("TOOL", "Tool \"$name\" not found in registry.")
            return ActionResult.failure(name, "Tool \"$name\" is not registered in ALONE.")
        }

        VoiceLogger.tool("Dispatching execution for tool \"${tool.name}\" with params: $parameters")
        return try {
            val result = tool.execute(parameters)
            VoiceLogger.tool("Execution result for \"${tool.name}\": success=${result.success}")
            result
        } catch (e: Exception) {
            VoiceLogger.error("TOOL", "Execution exception in tool \"${tool.name}\": ${e.message}", e)
            ActionResult.failure(name, "Failed to execute ${tool.name}: ${e.message}")
        }
    }
}
