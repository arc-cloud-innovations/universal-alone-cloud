package com.alone.naturallanguage.models

/**
 * Lifecycle states of an active agent task.
 */
enum class TaskState {
    IDLE,
    UNDERSTANDING,
    PLANNING,
    WAITING_FOR_CLARIFICATION,
    EXECUTING,
    OBSERVING,
    VERIFYING,
    ADAPTING,
    COMPLETED,
    PARTIALLY_COMPLETED,
    FAILED,
    CANCELLED
}
