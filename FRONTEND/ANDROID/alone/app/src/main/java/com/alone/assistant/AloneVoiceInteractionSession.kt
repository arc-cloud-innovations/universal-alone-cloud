package com.alone.assistant

import android.app.assist.AssistContent
import android.app.assist.AssistStructure
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.voice.VoiceInteractionSession
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import com.alone.R
import com.alone.ui.WaterBallWaveView
import com.alone.ui.visualizer.LiquidState

/**
 * System-level Voice Interaction Session for ALONE.
 *
 * Responsibilities:
 * - Displays the ALONE Liquid Intelligence interface (glass water orb with refraction & physics).
 * - Coordinates state transitions (IDLE, ACTIVATING, LISTENING, THINKING, RESPONDING, DISMISSING).
 * - Receives assist data and screenshots via system onHandleAssist callbacks.
 * - Bridges user speech to the Mistral Brain and executes Android tools safely.
 */
class AloneVoiceInteractionSession(context: Context) : VoiceInteractionSession(context) {

    companion object {
        private const val TAG = "ALONE/VoiceSession"
    }

    private var assistantController: AloneAssistantController? = null
    private var assistantManager: AssistantManager? = null
    private var waterBallWaveView: WaterBallWaveView? = null
    private var liquidParticlesOverlayView: com.alone.ui.visualizer.LiquidFeatureParticlesOverlayView? = null
    private var liquidTouchSurfaceView: com.alone.ui.visualizer.AloneLiquidTouchSurfaceView? = null
    private var rootAssistantOverlay: View? = null
    private var viewDismissBackdrop: View? = null
    private var btnExitOverlay: View? = null
    private var liquidResultCardHelper: com.alone.ui.AloneLiquidResultCardHelper? = null

    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreateContentView(): View {
        assistantController = AloneAssistantController.getOrCreate(context)
        assistantManager = AssistantManager.getOrCreate(context)

        // Empty transparent View — completely remove all Glassmorphism, liquid wave, orb and assistant overlay UI
        val emptyView = View(context).apply {
            layoutParams = android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            isClickable = false
            isFocusable = false
        }
        return emptyView
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onHandleAssist(data: Bundle?, structure: AssistStructure?, content: AssistContent?) {
        super.onHandleAssist(data, structure, content)
        Log.i(TAG, "onHandleAssist invoked with AssistStructure: $structure")

        if (structure != null) {
            val parsedContext = assistantController?.screenContextManager?.parseAssistStructure(structure)
            val visible = parsedContext?.visibleText ?: ""
            assistantManager?.updateScreenContext(visible, null)
            com.alone.assistant.digital.AloneDigitalAssistantController.getInstance(context)
                .updateScreenContext(visible)
            Log.i(TAG, "Captured screen context: ${visible.length} chars (pkg: ${parsedContext?.packageName})")
        }
    }

    override fun onHandleScreenshot(screenshot: Bitmap?) {
        super.onHandleScreenshot(screenshot)
        Log.i(TAG, "onHandleScreenshot invoked: ${screenshot?.width}x${screenshot?.height}")
        assistantController?.screenContextManager?.updateScreenData("", screenshot)
        assistantManager?.updateScreenContext("", screenshot)
    }

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        try {
            setKeepAwake(true)
        } catch (e: Exception) {
            Log.w(TAG, "setKeepAwake failed: ${e.message}")
        }
        val announcement = args?.getString(AloneAssistantActivationManager.EXTRA_MESSAGE_ANNOUNCEMENT)
        val isNotificationAnnouncement = !announcement.isNullOrBlank()

        if (isNotificationAnnouncement) {
            Log.i(TAG, "Notification announcement received: Immediately hiding VoiceInteractionSession to prevent displaying liquid wave on screen.")
            try {
                hide()
            } catch (e: Exception) {
                Log.w(TAG, "Failed to hide VoiceInteractionSession: ${e.message}")
            }
            return
        }

        val win = window?.window
        if (win != null) {
            win.setBackgroundDrawableResource(android.R.color.transparent)
            win.setDimAmount(0.0f)
            win.addFlags(
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            )
            win.setLayout(0, 0)
        }

        try {
            val assistIntent = android.content.Intent(context, AloneAssistantActivity::class.java).apply {
                putExtra("AUTO_LISTEN", true)
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            context.startActivity(assistIntent)
            hide()
        } catch (e: Exception) {
            Log.w(TAG, "Error launching ALONE Neural Core Assistant: ${e.message}")
        }
    }

    override fun onCloseSystemDialogs() {
        super.onCloseSystemDialogs()
    }

    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_FRAME
    }

    override fun onBackPressed() {
        try {
            hide()
        } catch (e: Exception) {
            Log.w(TAG, "Error hiding session on back press: ${e.message}")
        }
        super.onBackPressed()
    }

    override fun onHide() {
        super.onHide()
        Log.i(TAG, "ALONE VoiceInteractionSession hidden.")
        try {
            setKeepAwake(false)
        } catch (e: Exception) {
            Log.w(TAG, "setKeepAwake false failed: ${e.message}")
        }
        assistantController?.finishInteractionCycle(autoDismissDelayMs = 0L)
        assistantManager?.exitActiveSession()
    }
}
