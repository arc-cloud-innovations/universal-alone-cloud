package com.alone.brain.response

/**
 * Functional response categories for the ALONE Natural Conversation & Response Engine.
 * Covers all 15 operational conversation modes required for JARVIS-style natural voice feedback.
 */
enum class ResponseCategory {
    COMMAND_STARTED,
    ACTION_COMPLETED,
    MULTI_STEP_PROGRESS,
    TASK_COMPLETED,
    TASK_FAILED,
    TASK_PARTIALLY_COMPLETED,
    NEED_CLARIFICATION,
    NEED_PERMISSION,
    TOOL_UNAVAILABLE,
    APP_UNAVAILABLE,
    SCREEN_CHANGED,
    WAITING,
    INFORMATION_RESPONSE,
    CASUAL_CONVERSATION,
    ERROR_RECOVERY
}
