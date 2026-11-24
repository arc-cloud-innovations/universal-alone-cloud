package com.alone.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.content.ContextCompat
import com.alone.R
import kotlin.math.sin

/**
 * Custom Gemini-style sound wave equalizer view.
 *
 * Renders vertical rounded bars that dynamically oscillate and expand in response
 * to real-time audio RMS voice energy, mimicking Google Gemini's live audio waveform.
 */
class GeminiWaveformView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val barCount = 13
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.gemini_wave_bar)
        style = Paint.Style.FILL
    }

    private val barRect = RectF()
    private val barHeights = FloatArray(barCount)
    private val targetHeights = FloatArray(barCount)

    // Base resting heights for the Gemini equalizer aesthetic
    private val baseFractions = floatArrayOf(
        0.18f, 0.28f, 0.42f, 0.65f, 0.85f, 1.0f, 0.85f, 0.65f, 0.50f, 0.38f, 0.28f, 0.20f, 0.15f
    )

    private var currentRms: Float = 0f
    private var isListening: Boolean = false
    private var phase: Float = 0f

    private val idleAnimator = ValueAnimator.ofFloat(0f, (2 * Math.PI).toFloat()).apply {
        duration = 1400L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { animator ->
            phase = animator.animatedValue as Float
            updateHeights()
            invalidate()
        }
    }

    init {
        idleAnimator.start()
    }

    fun setListening(listening: Boolean) {
        isListening = listening
        barPaint.color = ContextCompat.getColor(
            context,
            if (listening) R.color.gemini_wave_bar_active else R.color.gemini_wave_bar
        )
        invalidate()
    }

    fun setRms(rms: Float) {
        currentRms = rms.coerceIn(0f, 100f)
        updateHeights()
        invalidate()
    }

    private fun updateHeights() {
        val viewHeight = height.toFloat().coerceAtLeast(60f)
        val maxAmplitude = viewHeight * 0.75f
        val minHeight = 6f

        val intensity = if (isListening) {
            (currentRms / 35f).coerceIn(0.15f, 1.0f)
        } else {
            0.15f
        }

        for (i in 0 until barCount) {
            val wave = (sin(phase + (i * 0.45f)) * 0.3f).toFloat()
            val fraction = (baseFractions[i] * intensity + wave * intensity).coerceIn(0.1f, 1.0f)
            targetHeights[i] = (maxAmplitude * fraction).coerceAtLeast(minHeight)

            // Smooth interpolation
            barHeights[i] += (targetHeights[i] - barHeights[i]) * 0.35f
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return

        val totalBarWidth = 4f * resources.displayMetrics.density
        val spacing = (width - (totalBarWidth * barCount)) / (barCount + 1)
        val centerY = height / 2f
        val cornerRadius = totalBarWidth / 2f

        for (i in 0 until barCount) {
            val left = spacing + i * (totalBarWidth + spacing)
            val right = left + totalBarWidth
            val h = barHeights[i]
            val top = centerY - (h / 2f)
            val bottom = centerY + (h / 2f)

            barRect.set(left, top, right, bottom)
            canvas.drawRoundRect(barRect, cornerRadius, cornerRadius, barPaint)
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        idleAnimator.cancel()
    }
}
