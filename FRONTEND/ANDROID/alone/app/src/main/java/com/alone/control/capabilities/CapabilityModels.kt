package com.alone.control.capabilities

import android.content.Context
import android.os.Build
import com.alone.accessibility.AloneAccessibilityService

/**
 * Android system capability status.
 */
enum class CapabilityStatus {
    AVAILABLE,
    SUPPORTED,
    UNSUPPORTED,
    REQUIRES_PERMISSION,
    ACCESSIBILITY_REQUIRED,
    DEVICE_DEPENDENT
}

/**
 * Canonical capability abstraction for STONE execution planning.
 * Priority order: NATIVE_ANDROID_API (1) -> INTENT (2) -> SPECIALIZED_TOOL (3) -> ACCESSIBILITY (4)
 */
enum class CapabilityType(val priority: Int) {
    NATIVE_ANDROID_API(1),
    INTENT(2),
    SPECIALIZED_TOOL(3),
    MICROPHONE(4),
    NOTIFICATION_ACCESS(5),
    CONTACTS(6),
    PHONE(7),
    STORAGE(8),
    LOCATION(9),
    OTHER(10),
    ACCESSIBILITY(100) // Accessibility is strictly last-resort UI capability
}

/**
 * Capability descriptor.
 */
data class Capability(
    val name: String,
    val status: CapabilityStatus,
    val requiredPermission: String? = null,
    val description: String = "",
    val type: CapabilityType = CapabilityType.OTHER
)

/**
 * Detects current Android platform and service capabilities without making false assumptions.
 */
class CapabilityDetector(private val context: Context) {

    fun checkAppInstalled(packageName: String): Boolean {
        return try {
            context.packageManager.getPackageInfo(packageName, 0)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun isAccessibilityEnabled(): Boolean {
        return AloneAccessibilityService.isEnabled(context)
    }

    fun isAppFunctionsSupported(): Boolean {
        // Android 16 (API 36+) AppFunctions
        return Build.VERSION.SDK_INT >= 36
    }

    fun checkAccessibilityService(): CapabilityStatus {
        return if (isAccessibilityEnabled()) {
            CapabilityStatus.AVAILABLE
        } else {
            CapabilityStatus.ACCESSIBILITY_REQUIRED
        }
    }

    fun checkUIAutomationCapability(): CapabilityStatus = checkAccessibilityService()
}
