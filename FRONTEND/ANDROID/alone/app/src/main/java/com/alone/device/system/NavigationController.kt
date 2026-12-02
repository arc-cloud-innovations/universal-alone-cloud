package com.alone.device.system

import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.alone.accessibility.AloneAccessibilityService

/**
 * Executes system-level navigation actions (Home, Back, Recents, Notifications, Settings) (Section 9, 19).
 */
class NavigationController(private val context: Context) {

    fun goHome(): Boolean {
        val a11y = AloneAccessibilityService.instance
        if (a11y != null) {
            return a11y.navigateHome()
        }
        return try {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }

    fun goBack(): Boolean {
        val a11y = AloneAccessibilityService.instance
        return a11y?.navigateBack() ?: false
    }

    fun openRecents(): Boolean {
        val a11y = AloneAccessibilityService.instance
        return a11y?.openRecents() ?: false
    }

    fun openNotifications(): Boolean {
        val a11y = AloneAccessibilityService.instance
        return a11y?.openNotifications() ?: false
    }

    fun openSettings(): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_SETTINGS).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }
}
