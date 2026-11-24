package com.alone.agent.screen

/**
 * Capability Discovery Engine for ALONE.
 * Dynamically synthesizes discovered UI actions, options, and features from the live screen.
 */
object CapabilityDiscoveryEngine {

    /**
     * Formats a conversational, natural language capability report for "What can I do here?".
     */
    fun buildCapabilityReport(state: LiveScreenState): String {
        val appName = state.appName
        val title = state.screenTitle
        val capabilities = state.discoverCapabilities()

        if (capabilities.isEmpty()) {
            return "You're currently in $appName. I don't detect any interactive controls on this screen."
        }

        val header = if (title.isNotBlank() && !title.equals(appName, ignoreCase = true)) {
            "You're currently in $appName on the $title screen."
        } else {
            "You're currently in $appName."
        }

        val items = capabilities.take(6).joinToString("\n• ", prefix = "\n• ")

        return "$header\nHere's what you can do:$items\n\nTell me what you'd like me to do."
    }
}
