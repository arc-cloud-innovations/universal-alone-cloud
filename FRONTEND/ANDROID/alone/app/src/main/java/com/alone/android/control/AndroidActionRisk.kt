package com.alone.android.control

/**
 * Risk classification for all device actions.
 * Centralized and policy-enforced to prevent dangerous or sensitive operations.
 */
enum class AndroidActionRisk {
    READ_ONLY,
    LOW_RISK,
    REVERSIBLE,
    SIDE_EFFECT,
    HIGH_IMPACT,
    SENSITIVE,
    BLOCKED
}
