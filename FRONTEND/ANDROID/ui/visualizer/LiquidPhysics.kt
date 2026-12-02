package com.alone.ui.visualizer

import kotlin.math.*

/**
 * LiquidPhysics — Simulates physical surface tension, liquid breathing, and harmonic wave propagation.
 */
class LiquidPhysics {

    var fluidTime: Float = 0f
        private set
    var internalRotationAngle: Float = 0f
        private set

    // Volume-conserving scales
    var fluidScaleX: Float = 1.0f
        private set
    var fluidScaleY: Float = 1.0f
        private set

    /**
     * Updates physics for the current frame.
     */
    fun update(
        dtSeconds: Float,
        state: LiquidState,
        audioDisplacement: Float,
        audioScale: Float,
        audioStretchX: Float,
        audioStretchY: Float
    ) {
        val dt = dtSeconds.coerceIn(0.005f, 0.05f)
        fluidTime += dt * 2.8f

        when (state) {
            LiquidState.ALONE_IDLE -> {
                // Gentle calm floating and breathing
                val breath = sin(fluidTime * 0.85f) * 0.022f
                fluidScaleX = 1.0f + breath
                fluidScaleY = 1.0f - breath
                internalRotationAngle += dt * 0.15f
            }
            LiquidState.THINKING -> {
                // Slower calm motion, gentle internal liquid rotation, controlled breathing
                val breath = sin(fluidTime * 1.1f) * 0.035f
                fluidScaleX = 1.0f + breath
                fluidScaleY = 1.0f - breath
                internalRotationAngle += dt * 0.65f // Visible rotation of light refractions
            }
            LiquidState.LISTENING, LiquidState.RESPONDING -> {
                // Audio-reactive fluid surface deformation
                val isSpeaking = state == LiquidState.RESPONDING
                val speedMult = if (isSpeaking) 2.2f else 1.8f
                val wobble = sin(fluidTime * speedMult) * (0.035f + audioDisplacement * 0.09f)

                val targetX = audioStretchX * (1.0f + wobble) * audioScale
                val targetY = audioStretchY * (1.0f - wobble * 0.88f) * audioScale

                fluidScaleX = targetX
                fluidScaleY = targetY
                internalRotationAngle += dt * (0.3f + audioDisplacement * 0.8f)
            }
            else -> {
                fluidScaleX = 1.0f
                fluidScaleY = 1.0f
            }
        }
    }

    /**
     * Computes localized surface displacement at a given perimeter angle theta (radians).
     */
    fun getSurfaceOffset(theta: Float, displacementMagnitude: Float): Float {
        val wave1 = sin(2f * theta + fluidTime * 1.4f) * 0.6f
        val wave2 = sin(3f * theta - fluidTime * 1.8f) * 0.4f
        return (wave1 + wave2) * displacementMagnitude
    }
}
