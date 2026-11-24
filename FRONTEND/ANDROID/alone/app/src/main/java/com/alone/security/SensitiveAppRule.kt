package com.alone.security

/**
 * Concrete rule defining restrictions for a sensitive package or package category.
 */
data class SensitiveAppRule(
    val packageName: String,
    val category: SensitiveAppCategory,
    val restrictScreenReading: Boolean = true,
    val restrictAccessibilityActions: Boolean = true,
    val restrictVision: Boolean = true,
    val restrictTextExtraction: Boolean = true
)
