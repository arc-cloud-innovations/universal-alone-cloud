package com.alone.naturallanguage.models

/**
 * Top-level categorized user intent.
 */
enum class IntentCategory {
    CONVERSATION,
    QUESTION,
    OPEN_APP,
    CLOSE_APP,
    SEARCH,
    MEDIA_CONTROL,
    DEVICE_INFORMATION,
    DEVICE_ACTION,
    SCREEN_INTERACTION,
    COMMUNICATION,
    WEB_RESEARCH,
    MULTI_STEP_TASK,
    CLARIFICATION,
    UNKNOWN;

    val isAction: Boolean
        get() = this in listOf(
            OPEN_APP, CLOSE_APP, SEARCH, MEDIA_CONTROL,
            DEVICE_ACTION, SCREEN_INTERACTION, COMMUNICATION,
            WEB_RESEARCH, MULTI_STEP_TASK
        )

    val isLocalQuery: Boolean
        get() = this in listOf(DEVICE_INFORMATION, QUESTION)
}

/**
 * Structured User Intent produced by the Natural Language Engine.
 */
data class UserIntent(
    val category: IntentCategory,
    val confidence: Float = 1.0f,
    val entities: List<Entity> = emptyList(),
    val requiresAction: Boolean = category.isAction,
    val requiresClarification: Boolean = category == IntentCategory.CLARIFICATION,
    val originalText: String = "",
    val targetApp: String? = null,
    val targetQuery: String? = null,
    val directResponse: String? = null,
    val clarificationPrompt: String? = null
) {
    fun getEntity(type: EntityType): Entity? = entities.firstOrNull { it.type == type }
}
