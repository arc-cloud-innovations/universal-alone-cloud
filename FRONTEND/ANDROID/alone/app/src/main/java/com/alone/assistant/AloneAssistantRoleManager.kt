package com.alone.assistant

import android.app.Activity
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.util.Log

/**
 * Handles Android Assistant Role verification, requests, and settings navigation.
 * Uses Android RoleManager on Android Q+ (API 29+) with fallback to Settings.Secure.
 *
 * Guaranteed: Never falsely reports that ALONE is the default assistant.
 */
class AloneAssistantRoleManager(private val context: Context) {

    companion object {
        private const val TAG = "AloneAssistantRole"
        const val REQUEST_CODE_ROLE_ASSISTANT = 5001

        @Volatile
        private var cachedIsDefault: Boolean? = null
    }

    /**
     * Checks whether ALONE is currently verified by Android as the active default assistant.
     */
    fun isAloneDefaultAssistant(): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val roleManager = context.getSystemService(RoleManager::class.java)
                if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) {
                    val held = roleManager.isRoleHeld(RoleManager.ROLE_ASSISTANT)
                    cachedIsDefault = held
                    return held
                }
            }

            // Fallback for API < 29 or devices where RoleManager is null
            val currentAssistant = Settings.Secure.getString(
                context.contentResolver,
                "voice_interaction_service"
            ) ?: ""
            val isHeld = currentAssistant.contains(context.packageName)
            cachedIsDefault = isHeld
            isHeld
        } catch (e: Exception) {
            Log.w(TAG, "Error checking default assistant role: ${e.message}")
            false
        }
    }

    /**
     * Refreshes and returns the current assistant role status.
     */
    fun refreshAssistantRole(): Boolean {
        cachedIsDefault = null
        return isAloneDefaultAssistant()
    }

    /**
     * Requests the user to set ALONE as the default assistant using Android RoleManager.
     * Android will display the official system confirmation dialog.
     */
    fun requestAssistantRole(activity: Activity, requestCode: Int = REQUEST_CODE_ROLE_ASSISTANT) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val roleManager = activity.getSystemService(RoleManager::class.java)
                if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_ASSISTANT)) {
                    val intent = roleManager.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT)
                    activity.startActivityForResult(intent, requestCode)
                    return
                }
            }

            // Fallback: Open Voice Input & Assistant settings directly
            openAssistantSettings(activity)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch requestAssistantRole: ${e.message}", e)
            openAssistantSettings(activity)
        }
    }

    /**
     * Opens the official Android system default assistant settings screen.
     */
    fun openAssistantSettings(targetContext: Context = context) {
        try {
            // 1. Try ACTION_MANAGE_DEFAULT_APPS_SETTINGS on API 24+
            val defaultAppsIntent = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            targetContext.startActivity(defaultAppsIntent)
        } catch (e1: Exception) {
            try {
                // 2. Try ACTION_VOICE_INPUT_SETTINGS
                val voiceIntent = Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                targetContext.startActivity(voiceIntent)
            } catch (e2: Exception) {
                // 3. Last fallback: App Info screen
                try {
                    val appInfoIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = android.net.Uri.parse("package:${targetContext.packageName}")
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    targetContext.startActivity(appInfoIntent)
                } catch (e3: Exception) {
                    Log.e(TAG, "Cannot open assistant settings: ${e3.message}")
                }
            }
        }
    }
}
