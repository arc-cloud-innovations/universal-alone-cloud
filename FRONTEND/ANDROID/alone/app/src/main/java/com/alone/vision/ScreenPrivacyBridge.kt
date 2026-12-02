package com.alone.vision

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.alone.security.DefaultSecureScreenPolicy
import com.alone.security.SecureScreenPolicy
import com.alone.security.SensitiveAppDetector

/**
 * Screen Privacy Bridge for Vision capabilities.
 * Guarantees that Vision / OCR models never ingest sensitive financial or credential screens.
 */
class ScreenPrivacyBridge(
    private val context: Context,
    private val sensitiveAppDetector: SensitiveAppDetector = SensitiveAppDetector.getInstance(context),
    private val secureScreenPolicy: SecureScreenPolicy = DefaultSecureScreenPolicy(context)
) {

    companion object {
        private const val TAG = "ScreenPrivacyBridge"
    }

    fun canProcessScreen(packageName: String): Boolean {
        val allowed = secureScreenPolicy.canUseVision(packageName)
        if (!allowed) {
            Log.w(TAG, "Screen privacy bridge blocked vision observation: $packageName is restricted.")
        }
        return allowed
    }

    fun filterBitmap(bitmap: Bitmap?, packageName: String): Bitmap? {
        if (!canProcessScreen(packageName)) {
            return null
        }
        return bitmap
    }
}
