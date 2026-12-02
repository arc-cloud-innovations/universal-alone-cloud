package com.alone.agent.screen

/**
 * Structured snapshot of the currently visible screen.
 */
data class LiveScreenState(
    val packageName: String = "",
    val appName: String = "System",
    val activityName: String = "",
    val screenTitle: String = "",
    val elements: List<UiElement> = emptyList(),
    val timestamp: Long = System.currentTimeMillis()
) {
    val clickableElements: List<UiElement>
        get() = elements.filter {
            it.clickable || it.role in listOf(
                UiElementRole.BUTTON,
                UiElementRole.IMAGE_BUTTON,
                UiElementRole.SWITCH,
                UiElementRole.CHECKBOX,
                UiElementRole.TAB,
                UiElementRole.MENU_ITEM,
                UiElementRole.VIDEO_CARD,
                UiElementRole.MEDIA_ITEM,
                UiElementRole.SUBMIT_BUTTON
            )
        }

    val editableElements: List<UiElement>
        get() = elements.filter { it.editable || it.role == UiElementRole.EDIT_TEXT || it.role == UiElementRole.SEARCH_FIELD }

    val scrollableElements: List<UiElement>
        get() = elements.filter { it.scrollable || it.role == UiElementRole.CONTAINER }

    val switches: List<UiElement>
        get() = elements.filter { it.role == UiElementRole.SWITCH || it.role == UiElementRole.CHECKBOX || it.checkable }

    val tabs: List<UiElement>
        get() = elements.filter { it.role == UiElementRole.TAB || (it.clickable && it.className.contains("tab", ignoreCase = true)) }

    val mediaCards: List<UiElement>
        get() = elements.filter { it.isMediaCard }

    val visibleTexts: List<String>
        get() = elements.map { it.text.trim() }
            .filter { it.isNotBlank() && it.length > 1 }
            .distinct()

    /**
     * Deduces the functional role of the screen (Home, Search, Results, Settings, etc.).
     */
    val screenRole: ScreenRole
        get() {
            val titleLower = screenTitle.lowercase()
            val textBlob = visibleTexts.joinToString(" ").lowercase()

            return when {
                // 1. Search screen (has search edit text and not many result cards yet)
                editableElements.any { it.matchesQuery("search") } && mediaCards.isEmpty() -> ScreenRole.SEARCH

                // 2. Search results (media cards present and title or edit text indicates search)
                mediaCards.isNotEmpty() && (titleLower.contains("search") || textBlob.contains("filters") || editableElements.isNotEmpty()) ->
                    ScreenRole.SEARCH_RESULTS

                // 3. Settings screen
                titleLower.contains("settings") || appName.contains("Settings", ignoreCase = true) -> ScreenRole.SETTINGS

                // 4. Form input / Compose
                editableElements.size >= 2 || titleLower.contains("compose") || titleLower.contains("new") -> ScreenRole.FORM_INPUT

                // 5. Media playback screen
                titleLower.contains("player") || textBlob.contains("subscribe") && textBlob.contains("views") -> ScreenRole.MEDIA_VIEW

                // 6. Home screen (has home tab or home title)
                tabs.any { it.matchesQuery("home") } || titleLower == "home" || titleLower.isBlank() -> ScreenRole.HOME

                // 7. General list/feed
                scrollableElements.isNotEmpty() && elements.size > 8 -> ScreenRole.LIST_FEED

                else -> ScreenRole.GENERIC
            }
        }

    /**
     * Converts this raw screen snapshot into a structured ApplicationCapabilityMap.
     */
    fun toCapabilityMap(): ApplicationCapabilityMap {
        val navControls = mutableListOf<DiscoveredControl>()
        val actionControls = mutableListOf<DiscoveredControl>()
        val contentControls = mutableListOf<DiscoveredControl>()
        val inputControls = mutableListOf<DiscoveredControl>()
        val menuControls = mutableListOf<DiscoveredControl>()

        // 1. Navigation options (Tabs, Home, Shorts, Subscriptions, Library, etc.)
        for (tab in tabs) {
            navControls.add(
                DiscoveredControl(
                    capability = SemanticAction.SELECT_TAB,
                    label = tab.semanticLabel,
                    role = UiElementRole.TAB,
                    element = tab,
                    description = "Switch to ${tab.semanticLabel} tab"
                )
            )
        }

        // Navigation back button if present
        elements.find { it.matchesQuery("back") }?.let { backElem ->
            navControls.add(
                DiscoveredControl(
                    capability = SemanticAction.NAVIGATE_BACK,
                    label = "Back",
                    role = UiElementRole.BUTTON,
                    element = backElem,
                    description = "Navigate back to previous screen"
                )
            )
        }

        // 2. Primary Actions
        // Search action
        val searchElement = clickableElements.find { it.matchesQuery("search") }
        if (searchElement != null) {
            actionControls.add(
                DiscoveredControl(
                    capability = SemanticAction.SEARCH,
                    label = searchElement.semanticLabel.ifBlank { "Search" },
                    role = searchElement.role,
                    element = searchElement,
                    description = "Search or find content in $appName"
                )
            )
        }

        // Create / New / + action
        val createElement = clickableElements.find { it.matchesQuery("create") || it.matchesQuery("new") || it.matchesQuery("add") }
        if (createElement != null) {
            actionControls.add(
                DiscoveredControl(
                    capability = SemanticAction.CREATE,
                    label = createElement.semanticLabel.ifBlank { "Create" },
                    role = createElement.role,
                    element = createElement,
                    description = "Create or compose a new item"
                )
            )
        }

        // Submit action
        val submitElement = clickableElements.find { it.matchesQuery("submit") || it.matchesQuery("send") }
        if (submitElement != null) {
            actionControls.add(
                DiscoveredControl(
                    capability = SemanticAction.SUBMIT,
                    label = submitElement.semanticLabel.ifBlank { "Submit" },
                    role = submitElement.role,
                    element = submitElement,
                    description = "Submit or send current form or query"
                )
            )
        }

        // Menu / Options
        val menuElement = clickableElements.find { it.matchesQuery("menu") || it.matchesQuery("more options") }
        if (menuElement != null) {
            menuControls.add(
                DiscoveredControl(
                    capability = SemanticAction.OPEN_MENU,
                    label = menuElement.semanticLabel.ifBlank { "Menu" },
                    role = UiElementRole.MENU_ITEM,
                    element = menuElement,
                    description = "Open menu or additional settings"
                )
            )
        }

        // Toggles / Switches
        for (switchElem in switches.take(4)) {
            actionControls.add(
                DiscoveredControl(
                    capability = SemanticAction.TOGGLE,
                    label = switchElem.semanticLabel,
                    role = switchElem.role,
                    element = switchElem,
                    description = "Toggle ${switchElem.semanticLabel} (currently ${if (switchElem.isChecked) "ON" else "OFF"})"
                )
            )
        }

        // Other clickable buttons & options (e.g. Saved networks)
        val otherClickables = clickableElements.filter {
            it != searchElement && it != createElement && it != submitElement && it != menuElement &&
                    it !in switches && it !in tabs && !it.isMediaCard && it.semanticLabel.isNotBlank() && it.semanticLabel.length in 2..35
        }
        for (btn in otherClickables.take(6)) {
            actionControls.add(
                DiscoveredControl(
                    capability = SemanticAction.CUSTOM,
                    label = btn.semanticLabel,
                    role = btn.role,
                    element = btn,
                    description = "Select or tap \"${btn.semanticLabel}\""
                )
            )
        }

        // Scroll action
        if (scrollableElements.isNotEmpty()) {
            actionControls.add(
                DiscoveredControl(
                    capability = SemanticAction.SCROLL,
                    label = "Scroll feed",
                    role = UiElementRole.CONTAINER,
                    element = scrollableElements.first(),
                    description = "Scroll up or down to view more content"
                )
            )
        }

        // 3. Input fields
        for (field in editableElements) {
            inputControls.add(
                DiscoveredControl(
                    capability = SemanticAction.ENTER_TEXT,
                    label = field.semanticLabel.ifBlank { "Input field" },
                    role = UiElementRole.EDIT_TEXT,
                    element = field,
                    description = "Enter or edit text in ${field.semanticLabel}"
                )
            )
        }

        // 4. Content items / Cards (Videos, list items)
        for (card in mediaCards.take(5)) {
            contentControls.add(
                DiscoveredControl(
                    capability = SemanticAction.OPEN_MEDIA,
                    label = card.semanticLabel.ifBlank { "Video item" },
                    role = UiElementRole.VIDEO_CARD,
                    element = card,
                    description = "Open and play ${card.semanticLabel}"
                )
            )
        }

        return ApplicationCapabilityMap(
            appName = appName,
            packageName = packageName,
            activityName = activityName,
            screenTitle = screenTitle.ifBlank { screenRole.name.lowercase().replaceFirstChar { it.uppercase() } },
            screenRole = screenRole,
            navigationControls = navControls,
            actionControls = actionControls,
            contentItems = contentControls,
            inputFields = inputControls,
            menuControls = menuControls,
            rawElements = elements,
            timestamp = timestamp
        )
    }

    /**
     * Produces a natural, conversational summary of the screen content (for "Read this screen").
     */
    fun summarizeContent(): String {
        if (elements.isEmpty()) {
            return "I cannot detect any visible elements on the current screen."
        }

        val titlePart = if (screenTitle.isNotBlank()) "on the $screenTitle page in $appName" else "in $appName"
        val topTexts = visibleTexts.take(6).joinToString(". ")

        val interactive = mutableListOf<String>()
        val buttons = clickableElements.filter { it.role == UiElementRole.BUTTON || it.role == UiElementRole.IMAGE_BUTTON }
            .map { it.semanticLabel }
            .filter { it.isNotBlank() && it.length < 30 }
            .distinct()
            .take(4)
        if (buttons.isNotEmpty()) {
            interactive.add("buttons such as ${buttons.joinToString(", ")}")
        }

        if (switches.isNotEmpty()) {
            val switchNames = switches.map { "${it.semanticLabel} (${if (it.isChecked) "ON" else "OFF"})" }.take(3)
            interactive.add("switches for ${switchNames.joinToString(", ")}")
        }

        if (mediaCards.isNotEmpty()) {
            interactive.add("${mediaCards.size} video items")
        }

        val textSummary = if (topTexts.isNotBlank()) "Content visible includes: $topTexts." else ""
        val controlsSummary = if (interactive.isNotEmpty()) "Interactive controls include ${interactive.joinToString(" and ")}." else ""

        return "You're currently $titlePart. $textSummary $controlsSummary".trim()
    }

    /**
     * Discovers all actionable capabilities currently available on screen (for "What can I do here?").
     */
    fun discoverCapabilities(): List<String> {
        val map = toCapabilityMap()
        val capabilities = mutableListOf<String>()

        map.actionControls.forEach {
            capabilities.add(it.description.ifBlank { it.label })
        }
        map.navigationControls.forEach {
            if (it.capability == SemanticAction.NAVIGATE_BACK) {
                capabilities.add("Navigate back or return to previous screen")
            } else {
                capabilities.add("Navigate to ${it.label}")
            }
        }
        if (map.navigationControls.none { it.capability == SemanticAction.NAVIGATE_BACK }) {
            capabilities.add("Navigate back or return to previous screen")
        }
        map.inputFields.forEach {
            capabilities.add("Type text into ${it.label}")
        }
        if (map.contentItems.isNotEmpty()) {
            capabilities.add("Open video or media item")
        }

        return capabilities.distinct()
    }

    /**
     * Finds the best matching UI element for a user request.
     */
    fun findBestMatch(query: String): UiElement? {
        val cleanQuery = query.trim().lowercase()
        if (cleanQuery.isBlank()) return null

        // 0. Use capability map first for high-level semantic actions
        val map = toCapabilityMap()
        val ctrl = map.findControlForQuery(cleanQuery)
        if (ctrl != null) return ctrl.element

        // 1. Exact or direct match on clickable elements
        val clickableMatch = clickableElements.find { it.matchesQuery(cleanQuery) }
        if (clickableMatch != null) return clickableMatch

        // 2. Any element direct match
        val anyMatch = elements.find { it.matchesQuery(cleanQuery) }
        if (anyMatch != null) return anyMatch

        // 3. Fallback: partial match on words
        val words = cleanQuery.split(" ").filter { it.length > 2 }
        if (words.isNotEmpty()) {
            val bestWordMatch = clickableElements.find { elem ->
                val label = elem.semanticLabel.lowercase()
                words.any { label.contains(it) }
            }
            if (bestWordMatch != null) return bestWordMatch
        }

        return null
    }
}
