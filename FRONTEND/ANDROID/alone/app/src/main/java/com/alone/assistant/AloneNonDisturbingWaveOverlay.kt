package com.alone.assistant

import android.content.Context
import android.view.View
import com.alone.notifications.model.AloneMessageEvent

// TODO: Fresh UI rebuild for ALONE Non-Disturbing Wave Overlay
object AloneNonDisturbingWaveOverlay {

    fun canDraw(context: Context): Boolean = false

    fun show(
        context: Context,
        event: AloneMessageEvent? = null,
        announcement: String? = null,
        onReady: (() -> Unit)? = null
    ) {
        onReady?.invoke()
    }

    fun dismiss(onComplete: (() -> Unit)? = null) {
        onComplete?.invoke()
    }

    fun updateSubtitle(text: String) {}

    fun updateTitle(text: String) {}

    fun isShowing(): Boolean = false

    class MiniEqualizerView(context: Context) : View(context) {
        fun updateEnergy(value: Float) {}
    }
}
