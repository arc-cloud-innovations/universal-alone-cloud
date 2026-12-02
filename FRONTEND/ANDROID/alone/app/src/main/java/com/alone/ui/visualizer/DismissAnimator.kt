package com.alone.ui.visualizer

import android.animation.AnimatorSet
import android.animation.ValueAnimator
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator

/**
 * DismissAnimator — Coordinates the dismissal sequence:
 * Orb gently compresses -> stretches downward -> transforms into droplet -> falls to bottom -> ripples -> disappears.
 */
class DismissAnimator(
    private val onUpdate: () -> Unit,
    private val onTriggerRipple: () -> Unit,
    private val onComplete: () -> Unit
) {

    private var currentAnimatorSet: AnimatorSet? = null

    var orbScaleX: Float = 1f
    var orbScaleY: Float = 1f
    var orbAlpha: Float = 1f
    var dropletY: Float = 0f
    var dropletAlpha: Float = 0f
    var dropletRadius: Float = 0f
    var dropletStretch: Float = 1f
    var dismissT: Float = 0f

    var isRunning: Boolean = false

    fun start(middleY: Float, bottomY: Float, baseRadius: Float) {
        cancel()
        isRunning = true
        dismissT = 0f

        dropletY = middleY
        orbScaleX = 1f
        orbScaleY = 1f
        orbAlpha = 1f
        dropletAlpha = 0f
        dropletRadius = baseRadius * 0.35f

        // 1. Gently compress orb and stretch downward into droplet (280ms)
        val compressAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 280
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                val f = it.animatedFraction
                dismissT = f * 0.35f
                orbScaleX = 1.0f + (f * 0.16f)
                orbScaleY = 1.0f - (f * 0.22f)
                if (f > 0.5f) {
                    val morph = (f - 0.5f) / 0.5f
                    orbAlpha = 1f - morph
                    dropletAlpha = morph
                }
                onUpdate()
            }
        }

        // 2. Fall toward bottom with gravity acceleration (620ms)
        val fallAnim = ValueAnimator.ofFloat(middleY, bottomY).apply {
            duration = 620
            interpolator = AccelerateInterpolator(1.5f)
            addUpdateListener {
                val f = it.animatedFraction
                dismissT = 0.35f + f * 0.45f
                dropletY = it.animatedValue as Float
                dropletStretch = 1.0f + (f * 0.5f)
                orbAlpha = 0f
                dropletAlpha = (1f - (f * 0.2f)).coerceIn(0f, 1f)
                onUpdate()
            }
        }

        // 3. Touch bottom, create small ripple and disappear (220ms)
        val rippleAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 220
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                val f = it.animatedFraction
                dismissT = (0.80f + f * 0.20f).coerceAtMost(1.0f)
                if (f == 0f) {
                    onTriggerRipple()
                }
                dropletAlpha = 1f - f
                onUpdate()
            }
        }

        currentAnimatorSet = AnimatorSet().apply {
            playSequentially(compressAnim, fallAnim, rippleAnim)
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    this@DismissAnimator.isRunning = false
                    onComplete()
                }
            })
            start()
        }
    }

    fun cancel() {
        currentAnimatorSet?.cancel()
        currentAnimatorSet = null
        isRunning = false
    }
}
