package com.alone.control.android

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log

class IntentController(private val context: Context) {

    fun launchApp(packageName: String): Boolean {
        return try {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                context.startActivity(launchIntent)
                Log.d("IntentController", "Launched application $packageName")
                true
            } else {
                Log.e("IntentController", "No launch intent found for $packageName")
                false
            }
        } catch (e: Exception) {
            Log.e("IntentController", "Failed to launch $packageName", e)
            false
        }
    }

    fun openDeepLink(uriString: String, packageName: String? = null): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uriString)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (!packageName.isNullOrBlank()) {
                    setPackage(packageName)
                }
            }
            context.startActivity(intent)
            Log.d("IntentController", "Opened deep link: $uriString")
            true
        } catch (e: Exception) {
            Log.e("IntentController", "Failed to open deep link $uriString", e)
            false
        }
    }
}
