package com.alone.ui.visualizer

import android.os.Handler
import android.os.Looper
import android.util.Log
import com.alone.assistant.AssistantState
import com.alone.ui.WaterBallWaveView

/**
 * Controller for ALONE's Liquid Intelligence Visualizer.
 * Coordinates smooth physics, audio smoothing, and visual state transitions
 * on the living glass water ball without jarring jumps or raw waveform bars.
 */
class AloneLiquidVisualizerController(
    private var visualizerView: WaterBallWaveView? = null
) {

    companion object {
        private const val TAG = "LiquidVisualizerCtrl"
        private const val ATTACK_FACTOR = 0.45f
        private const val RELEASE_FACTOR = 0.15f
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var smoothedRms = 0f

    fun attachView(view: WaterBallWaveView, currentState: AssistantState? = null) {
        this.visualizerView = view
        if (currentState != null) {
            transitionState(currentState)
        }
    }

    fun detachView() {
        this.visualizerView = null
    }

    var suppressCentralWave: Boolean = false

    fun hideCentralWave() {
        suppressCentralWave = true
        mainHandler.post {
            visualizerView?.animate()
                ?.alpha(0f)
                ?.scaleX(0.5f)
                ?.scaleY(0.5f)
                ?.setDuration(180L)
                ?.withEndAction {
                    visualizerView?.visibility = android.view.View.GONE
                }
                ?.start()
        }
    }

    /**
     * Updates visual state corresponding to assistant events.
     */
    fun transitionState(state: AssistantState) {
        mainHandler.post {
            when (state) {
                AssistantState.ACTIVATING, AssistantState.WAKE_DETECTED, AssistantState.ASSISTANT_ACTIVATED -> {
                    if (!suppressCentralWave) {
                        Log.i(TAG, "Triggering liquid droplet entrance animation.")
                        visualizerView?.let { waveView ->
                            waveView.visibility = android.view.View.VISIBLE
                            waveView.alpha = 1f
                            waveView.resetEntranceState()
                            waveView.startEntranceSequence()
                        }
                    }
                }
                AssistantState.LISTENING -> {
                    visualizerView?.let { waveView ->
                        if (!suppressCentralWave) {
                            waveView.setLiquidState(LiquidState.LISTENING)
                        } else {
                            waveView.visibility = android.view.View.GONE
                            waveView.alpha = 0f
                        }
                    }
                }
                AssistantState.PROCESSING, AssistantState.THINKING, AssistantState.PLANNING -> {
                    visualizerView?.let { waveView ->
                        if (!suppressCentralWave) {
                            waveView.setLiquidState(LiquidState.THINKING)
                        } else {
                            waveView.visibility = android.view.View.GONE
                            waveView.alpha = 0f
                        }
                    }
                }
                AssistantState.EXECUTING, AssistantState.OBSERVING, AssistantState.VERIFYING -> {
                    visualizerView?.let { waveView ->
                        if (!suppressCentralWave) {
                            waveView.setLiquidState(LiquidState.THINKING)
                        } else {
                            waveView.visibility = android.view.View.GONE
                            waveView.alpha = 0f
                        }
                    }
                }
                AssistantState.SPEAKING -> {
                    visualizerView?.let { waveView ->
                        if (!suppressCentralWave) {
                            waveView.setLiquidState(LiquidState.RESPONDING)
                        } else {
                            waveView.visibility = android.view.View.GONE
                            waveView.alpha = 0f
                        }
                    }
                }
                AssistantState.IDLE, AssistantState.COMPLETED -> {
                    visualizerView?.setLiquidState(LiquidState.ALONE_IDLE)
                }
                else -> {
                    visualizerView?.setLiquidState(LiquidState.ALONE_IDLE)
                }
            }
        }
    }

    /**
     * Feeds smoothed audio energy to the liquid visualizer.
     * Uses attack/release filter to keep the liquid physically smooth and organic.
     */
    fun onAudioEnergy(rawEnergy: Float, isTts: Boolean = false) {
        val target = rawEnergy.coerceIn(0f, 10f)
        val factor = if (target > smoothedRms) ATTACK_FACTOR else RELEASE_FACTOR
        smoothedRms += (target - smoothedRms) * factor

        mainHandler.post {
            visualizerView?.onRmsChanged(smoothedRms, isTts = isTts)
        }
    }

    /**
     * Starts smooth liquid compression and dismiss sequence.
     */
    fun dismiss(onDismissed: () -> Unit) {
        mainHandler.post {
            if (visualizerView != null) {
                visualizerView?.startDismissSequence {
                    onDismissed()
                }
            } else {
                onDismissed()
            }
        }
    }
}
