package com.alone.brain.tools

import java.io.File

/**
 * Evaluates risk levels for assistant actions and tools.
 * Safeguards sensitive, destructive, or privacy-impacting actions.
 */
object RiskClassifier {

    private val HIGH_RISK_TOOLS = setOf(
        "delete_file",
        "wipe_data",
        "factory_reset",
        "send_sms",
        "make_call",
        "purchase"
    )

    private val MEDIUM_RISK_TOOLS = setOf(
        "open_app",
        "open_application",
        "open_and_search",
        "app_search",
        "close_app",
        "create_folder",
        "write_file",
        "enable_wifi",
        "disable_wifi",
        "enable_bluetooth",
        "disable_bluetooth",
        "set_volume",
        "set_brightness"
    )

    private val LOW_RISK_TOOLS = setOf(
        "web_search",
        "open_website",
        "read_url",
        "get_current_app",
        "get_screen_context",
        "get_current_screen",
        "search_files",
        "read_file",
        "list_storage_files",
        "get_notifications",
        "alone_settings",
        "wait_for_application",
        "observe_screen",
        "find_ui_element",
        "activate_ui_element",
        "click_ui_element",
        "type_text",
        "clear_text",
        "submit_search",
        "select_result",
        "back",
        "home",
        "verify",
        "verify_search"
    )

    /**
     * Classifies a tool by name and arguments into a RiskLevel.
     */
    fun classify(toolName: String, args: Map<String, Any?> = emptyMap()): RiskLevel {
        val normalized = toolName.lowercase().trim()

        if (normalized in HIGH_RISK_TOOLS) {
            return RiskLevel.HIGH
        }

        // Contextual escalation: write_file to an existing file with overwrite = true is HIGH risk
        if (normalized == "write_file" || normalized == "save_file") {
            val overwrite = args["overwrite"] as? Boolean ?: false
            val filePath = args["file_path"] as? String ?: args["file_name"] as? String
            if (overwrite && !filePath.isNullOrBlank() && File(filePath).exists()) {
                return RiskLevel.HIGH
            }
        }

        if (normalized in MEDIUM_RISK_TOOLS) {
            return RiskLevel.MEDIUM
        }

        if (normalized in LOW_RISK_TOOLS) {
            return RiskLevel.LOW
        }

        // Unknown tools default to MEDIUM for safety
        return RiskLevel.MEDIUM
    }

    /**
     * Generates a clear, user-facing prompt for actions requiring confirmation.
     */
    fun buildConfirmationPrompt(toolName: String, args: Map<String, Any?>): String {
        return when (toolName.lowercase().trim()) {
            "delete_file" -> {
                val target = args["file_path"] as? String ?: args["file_name"] as? String ?: "this file"
                "Are you sure you want to delete $target? This action cannot be undone."
            }
            "write_file", "save_file" -> {
                val target = args["file_path"] as? String ?: args["file_name"] as? String ?: "the file"
                "This will overwrite the existing content in $target. Do you want me to proceed?"
            }
            "send_sms" -> {
                val recipient = args["recipient"] as? String ?: "the contact"
                "Are you sure you want to send this text message to $recipient?"
            }
            "make_call" -> {
                val recipient = args["recipient"] as? String ?: "this number"
                "Are you sure you want to place a call to $recipient?"
            }
            else -> {
                "This action ($toolName) may modify or delete your data. Are you sure you want to proceed?"
            }
        }
    }
}
