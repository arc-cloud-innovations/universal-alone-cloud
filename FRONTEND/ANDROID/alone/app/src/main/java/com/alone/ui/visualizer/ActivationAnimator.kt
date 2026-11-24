package com.alone.ui.visualizer

import android.animation.AnimatorSet
import android.animation.ValueAnimator
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import kotlin.math.sin

/**
 * ActivationAnimator — Coordinates the signature ALONE activation sequence:
 * WAKE_DETECTED -> EMERGING -> DROPLET -> FALLING -> IMPACT -> RISING -> FORMING -> LISTENING.
 */
class ActivationAnimator(
    private val onUpdate: () -> Unit,
    private val onStateChanged: (LiquidState) -> Unit,
    private val onTriggerSplash: () -> Unit
) {

    private var currentAnimatorSet: AnimatorSet? = null

    // Animated properties
    var pointRadius: Float = 0f
    var pointAlpha: Float = 0f
    var dropletY: Float = 0f
    var dropletRadius: Float = 0f
    var dropletStretch: Float = 1.0f
    var dropletAlpha: Float = 0f
    var columnAlpha: Float = 0f
    var splashAlpha: Float = 0f
    var orbY: Float = 0f
    var orbAlpha: Float = 0f
    var orbBounceScaleX: Float = 1.0f
    var orbBounceScaleY: Float = 1.0f

    var isRunning: Boolean = false

    fun start(middleY: Float, bottomY: Float, targetRadius: Float) {
        cancel()
        isRunning = true

        dropletY = middleY
        orbY = middleY
        pointAlpha = 0f
        dropletAlpha = 0f
        columnAlpha = 0f
        splashAlpha = 0f
        orbAlpha = 0f
        orbBounceScaleX = 1f
        orbBounceScaleY = 1f

        // 1. WAKE_DETECTED & EMERGING: Tiny point emerges (220ms)
        val pointAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 220
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                val f = it.animatedFraction
                pointAlpha = f
                pointRadius = 4f + (f * 6f)
                onUpdate()
            }
        }

        // 2. DROPLET: Point grows into small liquid droplet (280ms)
        val dropletFormAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 280
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                val f = it.animatedFraction
                pointAlpha = 1f - f
                dropletAlpha = f
                dropletRadius = 10f + (f * (targetRadius * 0.35f))
                dropletY = middleY
                dropletStretch = 1.0f + (f * 0.15f)
                onUpdate()
            }
        }

        // 3. FALLING: Droplet falls downward with realistic gravity acceleration (850ms)
        val fallAnim = ValueAnimator.ofFloat(middleY, bottomY).apply {
            duration = 850
            interpolator = AccelerateInterpolator(1.4f)
            addUpdateListener {
                val f = it.animatedFraction
                dropletY = it.animatedValue as Float
                dropletStretch = 1.0f + (f * 0.45f)
                if (f > 0.45f) {
                    val morph = (f - 0.45f) / 0.55f
                    columnAlpha = morph * 0.85f
                }
                onUpdate()
            }
        }

        // 4. IMPACT: Touches bottom, splashes and radiates ripples (450ms)
        val impactAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 450
            interpolator = DecelerateInterpolator(1.2f)
            addUpdateListener {
                val f = it.animatedFraction
                if (f == 0f) {
                    onTriggerSplash()
                }
                dropletAlpha = (1f - f * 2f).coerceAtLeast(0f)
                splashAlpha = (1f - f).coerceIn(0f, 1f)
                columnAlpha = 1f - (f * 0.4f)
                onUpdate()
            }
        }

        // 5. RISING & FORMING: Liquid column stretches up, contracts into orb (1100ms)
        val riseAnim = ValueAnimator.ofFloat(bottomY, middleY).apply {
            duration = 1100
            interpolator = OvershootInterpolator(1.25f)
            addUpdateListener {
                val f = it.animatedFraction
                orbY = it.animatedValue as Float
                orbAlpha = (f * 1.2f).coerceIn(0f, 1f)
                columnAlpha = (1f - f * 1.6f).coerceAtLeast(0f)
                splashAlpha = 0f

                val bounce = sin(f * Math.PI.toFloat() * 1.5f)
                orbBounceScaleX = 1.0f + (bounce * 0.09f)
                orbBounceScaleY = 1.0f - (bounce * 0.09f)
                onUpdate()
            }
        }

        // Coordinate state callbacks across phases
        pointAnim.doOnStart { onStateChanged(LiquidState.WAKE_DETECTED) }
        dropletFormAnim.doOnStart { onStateChanged(LiquidState.DROPLET) }
        fallAnim.doOnStart { onStateChanged(LiquidState.FALLING) }
        impactAnim.doOnStart { onStateChanged(LiquidState.IMPACT) }
        riseAnim.doOnStart { onStateChanged(LiquidState.RISING) }

        currentAnimatorSet = AnimatorSet().apply {
            playSequentially(pointAnim, dropletFormAnim, fallAnim, impactAnim, riseAnim)
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    this@ActivationAnimator.isRunning = false
                    orbAlpha = 1f
                    columnAlpha = 0f
                    splashAlpha = 0f
                    dropletAlpha = 0f
                    pointAlpha = 0f
                    orbBounceScaleX = 1f
                    orbBounceScaleY = 1f
                    onStateChanged(LiquidState.LISTENING)
                }
            })
            start()
        }
    }

    private inline fun ValueAnimator.doOnStart(crossinline action: () -> Unit) {
        addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationStart(animation: android.animation.Animator) {
                action()
            }
        })
    }

    fun cancel() {
        currentAnimatorSet?.cancel()
        currentAnimatorSet = null
        isRunning = false
    }
}
