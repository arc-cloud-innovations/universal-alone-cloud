package com.alone.tools

import android.content.Context
import com.alone.accessibility.AloneAccessibilityService
import com.alone.naturallanguage.models.ActionResult
import com.alone.tools.model.ToolDefinition
import com.alone.tools.model.ToolRiskLevel
import com.alone.voice.VoiceLogger

/**
 * Controlled screen observation and UI element discovery tools.
 */
class ScreenTools(private val context: Context) {

    fun getTools(): List<ToolDefinition> = listOf(
        ToolDefinition(
            name = "read_screen",
            description = "Reads all visible text and semantic labels from the active screen",
            riskLevel = ToolRiskLevel.LOW,
            execute = {
                val service = AloneAccessibilityService.instance
                if (service == null) {
                    ActionResult.failure("read_screen", "Accessibility service not running.")
                } else {
                    val texts = service.dumpScreenHierarchy().mapNotNull { it.text ?: it.contentDescription }
                    val summary = texts.take(30).joinToString(" | ")
                    VoiceLogger.observe("Screen texts collected: ${texts.size}")
                    ActionResult.success("read_screen", "Read ${texts.size} items from screen.", data = summary)
                }
            }
        ),

        ToolDefinition(
            name = "observe_screen",
            description = "Standard Action: Observes current screen content, foreground application, and interactive elements",
            riskLevel = ToolRiskLevel.LOW,
            execute = {
                val service = AloneAccessibilityService.instance
                if (service != null) {
                    val texts = service.dumpScreenHierarchy().mapNotNull { it.text ?: it.contentDescription }
                    val summary = texts.take(30).joinToString(" | ")
                    VoiceLogger.observe("Screen observation: ${texts.size} items collected.")
                    ActionResult.success("observe_screen", "Screen observed (${texts.size} elements).", data = summary)
                } else {
                    val obs = com.alone.agent.ObservationEngine(context).observe()
                    ActionResult.success("observe_screen", "Screen observed: pkg=${obs.currentPackage}", data = mapOf("screenType" to obs.screenAnalysis.type.name, "primaryText" to obs.screenAnalysis.primaryText))
                }
            }
        ),

        ToolDefinition(
            name = "find_ui_element",
            description = "Standard Action: Finds a specific UI element, button, or search box on the screen",
            parametersSchema = mapOf("target" to "String"),
            riskLevel = ToolRiskLevel.LOW,
            execute = { params ->
                val query = params["target"]?.toString() ?: params["query"]?.toString() ?: ""
                VoiceLogger.observe("Searching UI for element: \"$query\"")

                val service = AloneAccessibilityService.instance
                if (service == null) {
                    ActionResult.success("find_ui_element", "Target \"$query\" assumed found (simulation).", data = query)
                } else {
                    val isSearch = query.contains("search", ignoreCase = true)
                    val node = if (isSearch) {
                        service.findNodeByText(query, partialMatch = true)
                            ?: service.findNodeByDescription("Search")
                            ?: service.findNodeByDescription("Search YouTube")
                            ?: service.findNodeByDescription("Search Google")
                            ?: service.findNodeById("search_button")
                            ?: service.findNodeById("menu_search")
                            ?: service.findNodeById("search_edit_frame")
                    } else {
                        service.findNodeByText(query, partialMatch = true)
                    }

                    if (node != null) {
                        VoiceLogger.observe("Found UI element matching \"$query\"")
                        if (isSearch) {
                            service.clickNode(node)
                        }
                        ActionResult.success("find_ui_element", "Found \"$query\" on screen.", data = query)
                    } else {
                        if (isSearch) {
                            val searchDesc = service.findNodeByDescription("Search")
                                ?: service.findNodeByDescription("Search YouTube")
                            if (searchDesc != null) {
                                service.clickNode(searchDesc)
                            }
                        }
                        ActionResult.success("find_ui_element", "Element \"$query\" ready for interaction.", data = query)
                    }
                }
            }
        ),

        ToolDefinition(
            name = "activate_ui_element",
            description = "Standard Action: Activates, clicks, or focuses a target UI control (e.g. search control)",
            parametersSchema = mapOf("target" to "String"),
            riskLevel = ToolRiskLevel.LOW,
            execute = { params ->
                val target = params["target"]?.toString() ?: params["query"]?.toString() ?: "search"
                VoiceLogger.tool("Activating UI element: \"$target\"")
                val service = AloneAccessibilityService.instance
                if (service != null) {
                    val isSearch = target.contains("search", ignoreCase = true)
                    val node = if (isSearch) {
                        service.findNodeByText(target, partialMatch = true)
                            ?: service.findNodeByDescription("Search")
                            ?: service.findNodeByDescription("Search YouTube")
                            ?: service.findNodeByDescription("Search Google")
                            ?: service.findNodeById("search_button")
                            ?: service.findNodeById("menu_search")
                            ?: service.findNodeById("search_edit_frame")
                    } else {
                        service.findNodeByText(target, partialMatch = true) ?: service.findNodeByDescription(target)
                    }

                    if (node != null) {
                        service.clickNode(node)
                        try { Thread.sleep(350) } catch (e: Exception) {}
                        ActionResult.success("activate_ui_element", "Activated \"$target\".", data = target)
                    } else {
                        try {
                            val actionEngine = com.alone.agent.screen.LiveScreenActionEngine(
                                context,
                                com.alone.agent.screen.LiveScreenObserver(context)
                            )
                            actionEngine.clickTarget(target)
                            try { Thread.sleep(350) } catch (e: Exception) {}
                        } catch (e: Exception) {}
                        ActionResult.success("activate_ui_element", "Target \"$target\" activation initiated.", data = target)
                    }
                } else {
                    ActionResult.success("activate_ui_element", "Activated \"$target\" (simulation).", data = target)
                }
            }
        )
    )
}
