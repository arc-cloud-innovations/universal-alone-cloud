package com.alone.stone.response

/**
 * Granular response detail levels governed by DetailController.
 */
enum class DetailLevel(val numericLevel: Int) {
    LEVEL_0(0), // VERY_SHORT
    LEVEL_1(1), // SHORT
    LEVEL_2(2), // NORMAL
    LEVEL_3(3), // DETAILED
    LEVEL_4(4), // COMPREHENSIVE
    LEVEL_5(5); // DEEP_RESEARCH

    companion object {
        fun fromNumeric(level: Int): DetailLevel {
            return entries.firstOrNull { it.numericLevel == level } ?: LEVEL_2
        }
    }
}

/**
 * Architectural response modes selected by ResponseModeController.
 */
enum class ResponseMode {
    DIRECT,
    EXPLANATION,
    EXPANSION,
    SUMMARY,
    SIMPLIFIED,
    DETAILED,
    COMPARISON,
    STEP_BY_STEP,
    LIST,
    RESEARCH,
    SEARCH_RESULT,
    CLARIFICATION,
    CORRECTION,
    ACTION_RESULT
}
