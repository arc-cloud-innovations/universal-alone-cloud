package com.alone.device

data class ToolDefinition(
    val name: String,
    val description: String,
    val inputSchema: Map<String, String>,
    val outputSchema: Map<String, String>,
    val permission: String,
    val riskLevel: RiskLevel,
    val verificationMethod: String
)

/**
 * Registers Android device capabilities with Stone Tool Intelligence 2.0 (Section 13).
 */
object DeviceToolRegistry {

    val tools: List<ToolDefinition> = listOf(
        ToolDefinition(
            name = "android.open_app",
            description = "Resolves package and launches an application on Android",
            inputSchema = mapOf("app_name" to "string"),
            outputSchema = mapOf("success" to "boolean", "package" to "string"),
            permission = "NONE",
            riskLevel = RiskLevel.LOW_RISK,
            verificationMethod = "CHECK_FOREGROUND_PACKAGE"
        ),
        ToolDefinition(
            name = "android.close_app",
            description = "Closes application or navigates to home",
            inputSchema = mapOf("app_name" to "string?"),
            outputSchema = mapOf("success" to "boolean"),
            permission = "NONE",
            riskLevel = RiskLevel.LOW_RISK,
            verificationMethod = "CHECK_HOME_SCREEN"
        ),
        ToolDefinition(
            name = "android.get_installed_apps",
            description = "Lists launchable applications installed on device",
            inputSchema = mapOf("only_user" to "boolean?"),
            outputSchema = mapOf("apps" to "list<string>"),
            permission = "NONE",
            riskLevel = RiskLevel.READ_ONLY,
            verificationMethod = "NON_EMPTY_LIST"
        ),
        ToolDefinition(
            name = "android.get_battery",
            description = "Queries current battery percentage and charging state",
            inputSchema = emptyMap(),
            outputSchema = mapOf("level" to "integer", "is_charging" to "boolean"),
            permission = "NONE",
            riskLevel = RiskLevel.READ_ONLY,
            verificationMethod = "VALID_LEVEL"
        ),
        ToolDefinition(
            name = "android.get_device_info",
            description = "Returns hardware model, manufacturer, and Android OS version",
            inputSchema = emptyMap(),
            outputSchema = mapOf("model" to "string", "version" to "string"),
            permission = "NONE",
            riskLevel = RiskLevel.READ_ONLY,
            verificationMethod = "NON_EMPTY_VALUES"
        ),
        ToolDefinition(
            name = "android.get_network_state",
            description = "Returns WiFi/Cellular internet connectivity status",
            inputSchema = emptyMap(),
            outputSchema = mapOf("connected" to "boolean", "is_wifi" to "boolean"),
            permission = "ACCESS_NETWORK_STATE",
            riskLevel = RiskLevel.READ_ONLY,
            verificationMethod = "NON_NULL"
        ),
        ToolDefinition(
            name = "android.get_volume",
            description = "Returns current media volume level",
            inputSchema = emptyMap(),
            outputSchema = mapOf("level" to "integer", "max" to "integer"),
            permission = "NONE",
            riskLevel = RiskLevel.READ_ONLY,
            verificationMethod = "VALID_RANGE"
        ),
        ToolDefinition(
            name = "android.set_volume",
            description = "Sets or steps media volume up/down",
            inputSchema = mapOf("direction" to "integer?", "level" to "integer?"),
            outputSchema = mapOf("level" to "integer"),
            permission = "NONE",
            riskLevel = RiskLevel.LOW_RISK,
            verificationMethod = "VOLUME_DELTA"
        ),
        ToolDefinition(
            name = "android.get_brightness",
            description = "Returns current screen brightness level",
            inputSchema = emptyMap(),
            outputSchema = mapOf("brightness" to "integer"),
            permission = "NONE",
            riskLevel = RiskLevel.READ_ONLY,
            verificationMethod = "VALID_RANGE"
        ),
        ToolDefinition(
            name = "android.go_home",
            description = "Navigates to the Android home screen",
            inputSchema = emptyMap(),
            outputSchema = mapOf("success" to "boolean"),
            permission = "ACCESSIBILITY",
            riskLevel = RiskLevel.LOW_RISK,
            verificationMethod = "CHECK_HOME_SCREEN"
        ),
        ToolDefinition(
            name = "android.go_back",
            description = "Performs Android back navigation",
            inputSchema = emptyMap(),
            outputSchema = mapOf("success" to "boolean"),
            permission = "ACCESSIBILITY",
            riskLevel = RiskLevel.LOW_RISK,
            verificationMethod = "EVENT_DISPATCHED"
        ),
        ToolDefinition(
            name = "android.open_recents",
            description = "Opens Android recent tasks overview",
            inputSchema = emptyMap(),
            outputSchema = mapOf("success" to "boolean"),
            permission = "ACCESSIBILITY",
            riskLevel = RiskLevel.LOW_RISK,
            verificationMethod = "EVENT_DISPATCHED"
        ),
        ToolDefinition(
            name = "android.open_settings",
            description = "Opens the Android system settings screen",
            inputSchema = emptyMap(),
            outputSchema = mapOf("success" to "boolean"),
            permission = "NONE",
            riskLevel = RiskLevel.LOW_RISK,
            verificationMethod = "CHECK_SETTINGS_APP"
        ),
        ToolDefinition(
            name = "android.open_notifications",
            description = "Expands the Android notification shade",
            inputSchema = emptyMap(),
            outputSchema = mapOf("success" to "boolean"),
            permission = "ACCESSIBILITY",
            riskLevel = RiskLevel.LOW_RISK,
            verificationMethod = "EVENT_DISPATCHED"
        ),
        ToolDefinition(
            name = "android.click_element",
            description = "Clicks a semantic UI node matching label, id, or text",
            inputSchema = mapOf("target" to "string"),
            outputSchema = mapOf("success" to "boolean"),
            permission = "ACCESSIBILITY",
            riskLevel = RiskLevel.LOW_RISK,
            verificationMethod = "UI_STATE_CHANGE"
        ),
        ToolDefinition(
            name = "android.type_text",
            description = "Enters text into an active editable field",
            inputSchema = mapOf("text" to "string", "field" to "string?"),
            outputSchema = mapOf("success" to "boolean"),
            permission = "ACCESSIBILITY",
            riskLevel = RiskLevel.LOW_RISK,
            verificationMethod = "FIELD_VALUE_MATCH"
        ),
        ToolDefinition(
            name = "android.scroll",
            description = "Scrolls active window content up or down",
            inputSchema = mapOf("direction" to "string?"),
            outputSchema = mapOf("success" to "boolean"),
            permission = "ACCESSIBILITY",
            riskLevel = RiskLevel.LOW_RISK,
            verificationMethod = "EVENT_DISPATCHED"
        ),
        ToolDefinition(
            name = "android.get_screen_context",
            description = "Extracts accessibility tree hierarchy of visible screen",
            inputSchema = emptyMap(),
            outputSchema = mapOf("elements" to "list<AloneUIElement>"),
            permission = "ACCESSIBILITY",
            riskLevel = RiskLevel.READ_ONLY,
            verificationMethod = "NON_EMPTY_ELEMENTS"
        )
    )

    fun findTool(name: String): ToolDefinition? = tools.find { it.name.equals(name, ignoreCase = true) }
}
