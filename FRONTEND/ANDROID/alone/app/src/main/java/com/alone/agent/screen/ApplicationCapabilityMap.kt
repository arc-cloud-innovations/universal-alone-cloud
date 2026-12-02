package com.alone.agent.screen

/**
 * High-level semantic actions recognized across applications.
 */
enum class SemanticAction {
    SEARCH,
    CREATE,
    OPEN_MEDIA,
    SCROLL,
    SUBMIT,
    ENTER_TEXT,
    CLEAR_TEXT,
    TOGGLE,
    OPEN_MENU,
    SELECT_TAB,
    NAVIGATE_BACK,
    NAVIGATE_HOME,
    CUSTOM
}

/**
 * Screen role/category deduced from UI elements and structure.
 */
enum class ScreenRole {
    HOME,
    SEARCH,
    SEARCH_RESULTS,
    MEDIA_VIEW,
    FORM_INPUT,
    SETTINGS,
    MENU_DRAWER,
    LIST_FEED,
    GENERIC
}

/**
 * A discrete actionable control discovered on the live screen.
 */
data class DiscoveredControl(
    val capability: SemanticAction,
    val label: String,
    val role: UiElementRole,
    val element: UiElement,
    val description: String = ""
)

/**
 * Internal capability map representing what the application exposes on the current live screen.
 * Dynamically generated and refreshed whenever screens transition.
 */
data class ApplicationCapabilityMap(
    val appName: String,
    val packageName: String,
    val activityName: String = "",
    val screenTitle: String = "Main",
    val screenRole: ScreenRole = ScreenRole.GENERIC,
    val navigationControls: List<DiscoveredControl> = emptyList(),
    val actionControls: List<DiscoveredControl> = emptyList(),
    val contentItems: List<DiscoveredControl> = emptyList(),
    val inputFields: List<DiscoveredControl> = emptyList(),
    val menuControls: List<DiscoveredControl> = emptyList(),
    val rawElements: List<UiElement> = emptyList(),
    val timestamp: Long = System.currentTimeMillis()
) {
    /**
     * All actionable controls discovered on this screen.
     */
    val allDiscoveredControls: List<DiscoveredControl>
        get() = (navigationControls + actionControls + contentItems + inputFields + menuControls).distinctBy {
            it.element.id.ifBlank { "${it.element.bounds.left}_${it.element.bounds.top}_${it.label}" }
        }

    /**
     * Finds a discovered control that fulfills a semantic capability (e.g. SEARCH).
     */
    fun findControlForCapability(capability: SemanticAction): DiscoveredControl? {
        // Priority 1: Check action controls
        actionControls.find { it.capability == capability }?.let { return it }
        // Priority 2: Check all controls
        return allDiscoveredControls.find { it.capability == capability }
    }

    /**
     * Finds the best matching control given a user query (e.g. "search", "shorts", "settings").
     */
    fun findControlForQuery(query: String): DiscoveredControl? {
        val q = query.trim().lowercase()
        if (q.isBlank()) return null

        // 1. Direct label match
        allDiscoveredControls.find { it.label.equals(q, ignoreCase = true) }?.let { return it }

        // 2. Query matches semantic capability
        when {
            q.contains("search") || q.contains("find") ->
                findControlForCapability(SemanticAction.SEARCH)?.let { return it }
            q.contains("create") || q.contains("new") || q.contains("add") || q == "+" ->
                findControlForCapability(SemanticAction.CREATE)?.let { return it }
            q.contains("menu") || q.contains("more options") || q.contains("overflow") ->
                findControlForCapability(SemanticAction.OPEN_MENU)?.let { return it }
            q.contains("back") || q.contains("return") ->
                findControlForCapability(SemanticAction.NAVIGATE_BACK)?.let { return it }
            q.contains("video") || q.contains("play") ->
                findControlForCapability(SemanticAction.OPEN_MEDIA)?.let { return it }
        }

        // 3. Partial substring match on label or description
        allDiscoveredControls.find {
            it.label.contains(q, ignoreCase = true) || it.description.contains(q, ignoreCase = true)
        }?.let { return it }

        // 4. Element level query match
        return allDiscoveredControls.find { it.element.matchesQuery(q) }
    }

    /**
     * Builds the visual tree representation specified in Section 7 of the design.
     */
    fun toVisualTreeString(): String {
        val sb = StringBuilder()
        sb.appendLine(appName)
        sb.appendLine("│")
        sb.appendLine("├── Current Screen")
        sb.appendLine("│   └── ${if (screenTitle.isNotBlank()) screenTitle else screenRole.name}")
        sb.appendLine("│")

        if (navigationControls.isNotEmpty()) {
            sb.appendLine("├── Navigation")
            navigationControls.forEachIndexed { index, ctrl ->
                sb.appendLine("│   ├── ${ctrl.label}")
            }
            sb.appendLine("│")
        }

        if (actionControls.isNotEmpty()) {
            sb.appendLine("├── Actions")
            actionControls.forEach { ctrl ->
                sb.appendLine("│   ├── ${ctrl.label} (${ctrl.capability.name})")
            }
            sb.appendLine("│")
        }

        if (inputFields.isNotEmpty()) {
            sb.appendLine("├── Input Fields")
            inputFields.forEach { ctrl ->
                sb.appendLine("│   ├── ${ctrl.label}")
            }
            sb.appendLine("│")
        }

        sb.appendLine("└── UI Elements")
        val summaryItems = (actionControls.map { it.label } +
                navigationControls.map { it.label } +
                contentItems.take(3).map { it.label } +
                inputFields.map { it.label }).distinct().filter { it.isNotBlank() }.take(5)

        summaryItems.forEachIndexed { i, item ->
            val branch = if (i == summaryItems.lastIndex) "    └──" else "    ├──"
            sb.appendLine("$branch $item")
        }

        return sb.toString().trimEnd()
    }

    /**
     * Produces a conversational summary for ALONE TTS and voice response.
     */
    fun summarizeForVoice(): String {
        val navLabels = navigationControls.map { it.label }.filter { it.isNotBlank() }.take(4)
        val actionLabels = actionControls.map { it.label }.filter { it.isNotBlank() }.take(4)

        val parts = mutableListOf<String>()
        if (screenTitle.isNotBlank()) {
            parts.add("You're on the $screenTitle screen of $appName.")
        } else {
            parts.add("You're currently in $appName.")
        }

        if (actionLabels.isNotEmpty()) {
            parts.add("Actions available include: ${actionLabels.joinToString(", ")}.")
        }
        if (navLabels.isNotEmpty()) {
            parts.add("Navigation tabs include: ${navLabels.joinToString(", ")}.")
        }
        if (inputFields.isNotEmpty()) {
            parts.add("There is an input field ready for text entry.")
        }

        return parts.joinToString(" ")
    }
}
