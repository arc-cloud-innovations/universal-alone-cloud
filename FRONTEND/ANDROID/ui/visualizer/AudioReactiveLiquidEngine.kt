package com.alone.ui.visualizer

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * AudioReactiveLiquidEngine — Dedicated audio processing and spring physics engine.
 *
 * Never maps raw microphone values directly to visual movement.
 * Applies low-pass filtering, amplitude normalization, spring physics, and organic smoothing.
 */
class AudioReactiveLiquidEngine {

    // Inputs
    var audioAmplitude: Float = 0f
    var frequencyData: FloatArray? = null
    var voiceState: String = "USER"
    var assistantState: String = "LISTENING"
    var audioPlaying: Boolean = false
    var audioEnergy: Float = 0f

    // Smoothed Internal Signals
    private var smoothedEnergy: Float = 0f
    private var targetDisplacement: Float = 0f
    private var currentDisplacement: Float = 0f
    private var displacementVelocity: Float = 0f

    // Spring Constants
    private val springStiffness = 180f
    private val springDamping = 16f

    // Outputs
    var orbDeformation: Float = 0f
        private set
    var surfaceDisplacement: Float = 0f
        private set
    var fluidVelocity: Float = 0f
        private set
    var turbulence: Float = 0f
        private set
    var scale: Float = 1.0f
        private set
    var verticalStretch: Float = 1.0f
        private set
    var horizontalStretch: Float = 1.0f
        private set
    var glowIntensity: Float = 0f
        private set
    var rippleStrength: Float = 0f
        private set

    /**
     * Feeds raw RMS audio decibel levels (typically 0..40).
     */
    fun onRmsReceived(rms: Float, isTts: Boolean = false) {
        val clampedRms = rms.coerceIn(0f, 40f)
        val normalized = (clampedRms / 32f).coerceIn(0f, 1.2f)
        audioAmplitude = normalized
        audioEnergy = normalized * normalized
        audioPlaying = isTts
        if (isTts) {
            voiceState = "ALONE"
        }
    }

    /**
     * Advances engine simulation by deltaTime seconds (e.g., 0.016s for 60fps).
     */
    fun update(dtSeconds: Float) {
        val dt = dtSeconds.coerceIn(0.005f, 0.05f)

        // 1. Low-pass filter raw energy (smoothing factor)
        val alpha = if (audioEnergy > smoothedEnergy) 0.28f else 0.12f
        smoothedEnergy += (audioEnergy - smoothedEnergy) * alpha

        // 2. Target physical displacement
        targetDisplacement = smoothedEnergy

        // 3. Spring physics simulation: acceleration = -k * x - d * v
        val displacementDelta = currentDisplacement - targetDisplacement
        val springForce = -springStiffness * displacementDelta
        val dampingForce = -springDamping * displacementVelocity
        val acceleration = springForce + dampingForce

        displacementVelocity += acceleration * dt
        currentDisplacement += displacementVelocity * dt
        currentDisplacement = max(0f, currentDisplacement)

        // 4. Calculate final physical outputs
        fluidVelocity = displacementVelocity
        surfaceDisplacement = currentDisplacement.coerceIn(0f, 1.5f)
        orbDeformation = (surfaceDisplacement * 0.12f).coerceIn(0f, 0.25f)
        turbulence = (abs(fluidVelocity) * 0.05f + smoothedEnergy * 0.15f).coerceIn(0f, 1.0f)

        // 5. Volume-conserving squash and stretch: (scaleX * scaleY ~= 1.0)
        val stretchFactor = orbDeformation * 0.85f
        verticalStretch = 1.0f - (stretchFactor * 0.85f)
        horizontalStretch = 1.0f + stretchFactor
        scale = 1.0f + (surfaceDisplacement * 0.06f)

        // 6. Glow and Ripple emission triggers
        glowIntensity = (smoothedEnergy * 1.2f).coerceIn(0f, 1f)
        rippleStrength = (surfaceDisplacement * 1.1f).coerceIn(0f, 1f)
    }

    fun reset() {
        audioAmplitude = 0f
        audioEnergy = 0f
        smoothedEnergy = 0f
        targetDisplacement = 0f
        currentDisplacement = 0f
        displacementVelocity = 0f
        orbDeformation = 0f
        surfaceDisplacement = 0f
        fluidVelocity = 0f
        turbulence = 0f
        scale = 1.0f
        verticalStretch = 1.0f
        horizontalStretch = 1.0f
        glowIntensity = 0f
        rippleStrength = 0f
    }
}
