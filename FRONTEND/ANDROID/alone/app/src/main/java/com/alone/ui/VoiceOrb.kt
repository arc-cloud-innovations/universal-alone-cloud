package com.alone.ui

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.core.content.ContextCompat
import com.alone.R
import com.alone.assistant.AssistantState

class VoiceOrb(
    private val context: Context,
    private val coreView: View,
    private val pulseView: View
) {
    private var pulseAnimator: ObjectAnimator? = null

    init {
        setupOrbShape()
        updateState(AssistantState.IDLE)
    }

    private fun setupOrbShape() {
        val coreDrawable = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(ContextCompat.getColor(context, R.color.orb_idle))
        }
        coreView.background = coreDrawable

        val pulseDrawable = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(ContextCompat.getColor(context, R.color.orb_idle))
        }
        pulseView.background = pulseDrawable
    }

    fun updateState(state: AssistantState) {
        val colorRes = when (state) {
            AssistantState.IDLE, AssistantState.LISTENING_FOR_WAKE_WORD, AssistantState.COMPLETED -> R.color.orb_idle
            AssistantState.WAKE_DETECTED, AssistantState.ACTIVATING -> R.color.gemini_glow_blue
            AssistantState.LISTENING -> R.color.orb_listening
            AssistantState.PROCESSING, AssistantState.THINKING, AssistantState.PLANNING -> R.color.orb_thinking
            AssistantState.EXECUTING -> R.color.accent_magenta
            AssistantState.VERIFYING, AssistantState.OBSERVING -> R.color.accent_cyan
            AssistantState.SPEAKING -> R.color.orb_speaking
            AssistantState.ERROR -> R.color.orb_error
            AssistantState.COOLDOWN -> R.color.orb_idle
            else -> R.color.orb_idle
        }
        val color = ContextCompat.getColor(context, colorRes)

        (coreView.background as? GradientDrawable)?.setColor(color)
        (pulseView.background as? GradientDrawable)?.setColor(color)

        startAnimationForState(state)
    }

    private fun startAnimationForState(state: AssistantState) {
        pulseAnimator?.cancel()

        val scale = when (state) {
            AssistantState.IDLE -> 1.15f
            AssistantState.LISTENING -> 1.45f
            AssistantState.PROCESSING -> 1.25f
            AssistantState.SPEAKING -> 1.35f
            else -> 1.1f
        }

        val duration = when (state) {
            AssistantState.LISTENING -> 800L
            AssistantState.PROCESSING -> 600L
            AssistantState.SPEAKING -> 700L
            else -> 1800L
        }

        val scaleX = PropertyValuesHolder.ofFloat(View.SCALE_X, 1.0f, scale)
        val scaleY = PropertyValuesHolder.ofFloat(View.SCALE_Y, 1.0f, scale)
        val alpha = PropertyValuesHolder.ofFloat(View.ALPHA, 0.4f, 0.05f)

        pulseAnimator = ObjectAnimator.ofPropertyValuesHolder(pulseView, scaleX, scaleY, alpha).apply {
            this.duration = duration
            repeatCount = ObjectAnimator.INFINITE
            repeatMode = ObjectAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
    }

    fun onRmsChanged(rmsdB: Float) {
        val normalized = (rmsdB.coerceIn(0f, 10f) / 10f)
        val dynamicScale = 1.0f + (normalized * 0.45f)
        coreView.animate()
            .scaleX(dynamicScale)
            .scaleY(dynamicScale)
            .setDuration(80)
            .start()
    }
}
