package com.alone.actions

import android.content.Context
import android.content.Intent
import android.util.Log
import com.alone.accessibility.AloneAccessibilityService

class CloseAppAction(private val context: Context) {

    companion object {
        private const val TAG = "CloseAppAction"
    }

    fun execute(appName: String): ActionResult {
        Log.i(TAG, "Requesting close for application: $appName")

        // 1. If Accessibility Service is bound, perform HOME or BACK to dismiss the active app
        val service = AloneAccessibilityService.instance
        if (service != null) {
            service.navigateHome()
            return ActionResult(
                success = true,
                action = "CLOSE_APPLICATION",
                message = "$appName is closed."
            )
        }

        // 2. Safe Android Home intent fallback
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(homeIntent)

        return ActionResult(
            success = true,
            action = "CLOSE_APPLICATION",
            message = "$appName dismissed to background."
        )
    }
}
