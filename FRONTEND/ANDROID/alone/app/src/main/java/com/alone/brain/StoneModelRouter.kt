package com.alone.brain

import android.util.Log

/**
 * Route Decision produced by the STONE 1.0 Model Router.
 */
data class ModelRouteDecision(
    val model: String,
    val endpointType: EndpointType,
    val effectiveMode: ChatMode,
    val enabledTools: List<String>,
    val requiresVision: Boolean = false,
    val requiresCodeInterpreter: Boolean = false,
    val requiresImageGeneration: Boolean = false,
    val requiresWebSearch: Boolean = false
)

enum class EndpointType {
    CHAT_COMPLETIONS,
    CONVERSATIONS_AGENTS,
    OCR,
    EMBEDDINGS
}

/**
 * Central ALONE STONE 1.0 Model Router.
 * Dynamically routes requests to STONE 1.0 Foundation Model or Research Intelligence Engine.
 * Zero external LLM dependencies.
 */
object StoneModelRouter {

    private const val TAG = "StoneModelRouter"

    fun route(
        userQuery: String,
        explicitMode: ChatMode = StoneConfig.activeChatMode,
        hasImage: Boolean = false,
        hasDocument: Boolean = false,
        hasAudio: Boolean = false
    ): ModelRouteDecision {
        val lower = userQuery.trim().lowercase()

        // 1. Explicit Mode Overrides
        if (explicitMode != ChatMode.AUTO) {
            return when (explicitMode) {
                ChatMode.CODE -> ModelRouteDecision(
                    model = StoneConfig.MODEL_CODESTRAL,
                    endpointType = EndpointType.CHAT_COMPLETIONS,
                    effectiveMode = ChatMode.CODE,
                    enabledTools = listOf(StoneConfig.TOOL_CODE_INTERPRETER, "gai_engine")
                )
                ChatMode.FAST -> ModelRouteDecision(
                    model = StoneConfig.MODEL_STONE_FAST,
                    endpointType = EndpointType.CHAT_COMPLETIONS,
                    effectiveMode = ChatMode.FAST,
                    enabledTools = emptyList()
                )
                ChatMode.SEARCH, ChatMode.RESEARCH, ChatMode.DEEP_RESEARCH -> ModelRouteDecision(
                    model = StoneConfig.MODEL_STONE_RESEARCH,
                    endpointType = EndpointType.CHAT_COMPLETIONS,
                    effectiveMode = explicitMode,
                    enabledTools = listOf(StoneConfig.TOOL_WEB_SEARCH, StoneConfig.TOOL_WEB_SEARCH_PREMIUM),
                    requiresWebSearch = true
                )
                else -> ModelRouteDecision(
                    model = StoneConfig.MODEL_STONE_1_0,
                    endpointType = EndpointType.CHAT_COMPLETIONS,
                    effectiveMode = explicitMode,
                    enabledTools = emptyList()
                )
            }
        }

        // 1.4. GitHub Automation Intelligence (GAI) & Code Intelligence -> CODESTRAL 22B
        val isGitHubOrCode = lower.contains("gai") || lower.contains("github") || lower.contains("repo") ||
                lower.contains("ugce") || lower.contains("codestral") || lower.contains("refactor") ||
                lower.contains("pull request") || lower.contains("commit") || lower.contains("branch")
        if (StoneConfig.activeModel == StoneConfig.MODEL_CODESTRAL || (isGitHubOrCode && !lower.contains("wifi") && !lower.contains("battery"))) {
            Log.d(TAG, "Routing to ALONE GAI 1.0 (Codestral 22B) Engineering Engine")
            return ModelRouteDecision(
                model = StoneConfig.MODEL_CODESTRAL,
                endpointType = EndpointType.CHAT_COMPLETIONS,
                effectiveMode = ChatMode.CODE,
                enabledTools = listOf("gai_plan", "gai_synthesize", "ugce_orchestrator")
            )
        }

        // 1.5. Stone Nexus Routing -> STONE NEXUS 1.0
        val isNexusAction = lower.contains("mac") || lower.contains("macbook") ||
                lower.contains("desktop") || lower.contains("nexus") || lower.contains("cross-device")
        if (StoneConfig.activeModel == StoneConfig.MODEL_STONE_NEXUS || (isNexusAction && !lower.contains("wifi"))) {
            Log.d(TAG, "Routing to STONE NEXUS 1.0 Execution Engine")
            return ModelRouteDecision(
                model = StoneConfig.MODEL_STONE_NEXUS,
                endpointType = EndpointType.CHAT_COMPLETIONS,
                effectiveMode = ChatMode.AUTO,
                enabledTools = listOf("stone_nexus", "stone_search")
            )
        }

        // 2. Android Control Actions Routing -> CONTROL STONE 1.0
        val isControlAction = lower.startsWith("open ") || lower.startsWith("launch ") ||
                lower.startsWith("turn on ") || lower.startsWith("turn off ") ||
                lower.startsWith("scroll ") || lower.startsWith("tap ") ||
                lower == "go back" || lower == "back" || lower == "home" ||
                lower.contains("wifi") || lower.contains("wi-fi") || lower.contains("battery")

        if (isControlAction && !lower.contains("research")) {
            Log.d(TAG, "Routing to CONTROL STONE 1.0 Execution Engine")
            return ModelRouteDecision(
                model = StoneConfig.MODEL_CONTROL_STONE,
                endpointType = EndpointType.CHAT_COMPLETIONS,
                effectiveMode = ChatMode.ANDROID_CONTROL,
                enabledTools = listOf("android_control")
            )
        }

        // 3. Research / Deep Search / Inquiry Routing -> STONE 1.0
        val isDeepResearch = lower.contains("deep research") || lower.contains("comprehensive report") ||
                lower.contains("exhaustive analysis")
        val isDeepSearch = lower.contains("compare") || lower.contains(" vs ") || lower.contains("versus")
        val isFactualInquiry = lower.contains("what is") || lower.contains("who is") ||
                lower.contains("revenue of") || lower.contains("history of") ||
                lower.contains("latest") || lower.contains("current price")

        if (isDeepResearch || isDeepSearch || isFactualInquiry) {
            Log.d(TAG, "Routing to STONE 1.0 Research Engine")
            val targetMode = if (isDeepResearch) ChatMode.DEEP_RESEARCH else if (isDeepSearch) ChatMode.DEEP_SEARCH else ChatMode.RESEARCH
            return ModelRouteDecision(
                model = StoneConfig.MODEL_STONE_RESEARCH,
                endpointType = EndpointType.CHAT_COMPLETIONS,
                effectiveMode = targetMode,
                enabledTools = listOf(StoneConfig.TOOL_WEB_SEARCH, StoneConfig.TOOL_WEB_SEARCH_PREMIUM),
                requiresWebSearch = true
            )
        }

        // Default: STONE 1.0 Foundation Model
        return ModelRouteDecision(
            model = StoneConfig.MODEL_STONE_1_0,
            endpointType = EndpointType.CHAT_COMPLETIONS,
            effectiveMode = ChatMode.AUTO,
            enabledTools = emptyList()
        )
    }
}

// Backward-compatibility alias
typealias MistralModelRouter = StoneModelRouter
