package com.alone.assistant

import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log

/**
 * Quick Settings Tile service allowing the user to summon ALONE Assistant
 * with a single tap from any app or screen via the notification shade.
 */
class AloneTileService : TileService() {

    companion object {
        private const val TAG = "AloneTileService"
    }

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = Tile.STATE_ACTIVE
            label = "ALONE"
            updateTile()
        }
    }

    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        super.onClick()
        Log.i(TAG, "Quick Settings Tile clicked. Launching Assist session over active app.")
        val assistIntent = Intent(Intent.ACTION_ASSIST).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pendingIntent = android.app.PendingIntent.getActivity(
                    this,
                    0,
                    assistIntent,
                    android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT
                )
                startActivityAndCollapse(pendingIntent)
            } else {
                @Suppress("DEPRECATION")
                startActivityAndCollapse(assistIntent)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to launch assist intent from tile: ${e.message}")
            try {
                val appIntent = Intent(this, com.alone.MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    putExtra(com.alone.MainActivity.EXTRA_TRIGGER_CAPTURE, true)
                }
                startActivity(appIntent)
            } catch (e2: Exception) {
                Log.e(TAG, "Fallback app launch also failed: ${e2.message}")
            }
        }
    }
}
