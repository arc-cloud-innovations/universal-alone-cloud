package com.alone.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import com.alone.assistant.AssistantState
import kotlin.math.*

/**
 * Full-Screen Interactive Dot Matrix Surface.
 * Fills the entire display with an animated, voice-reactive grid of stippled dots
 * (replaces isolated circles or border-only styles with a unified full-screen dot UI).
 */
class FullScreenDotMatrixView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    companion object {
        private const val DOT_SPACING_DP = 22f
        private const val BASE_DOT_RADIUS_DP = 1.4f
        private const val MAX_DOT_RADIUS_DP = 3.2f
    }

    private val density = resources.displayMetrics.density
    private val dotSpacing = DOT_SPACING_DP * density
    private val baseDotRadius = BASE_DOT_RADIUS_DP * density
    private val maxDotRadius = MAX_DOT_RADIUS_DP * density

    // Paints
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#38BDF8") // Subtle luminous electric cyan
    }

    // Grid dimensions & points
    private var numCols = 0
    private var numRows = 0
    private var totalPoints = 0
    private var pointX = FloatArray(0)
    private var pointY = FloatArray(0)
    private var pointPhase = FloatArray(0)

    // Animation & State
    private var lastFrameTime = SystemClock.uptimeMillis()
    private var isAnimating = false
    private var currentRms = 0f
    private var targetRms = 0f
    private var currentState: AssistantState = AssistantState.LISTENING

    init {
        isClickable = false
        isFocusable = false
        startAnimation()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return

        numCols = max(1, (w / dotSpacing).toInt() + 1)
        numRows = max(1, (h / dotSpacing).toInt() + 1)
        totalPoints = numCols * numRows

        pointX = FloatArray(totalPoints)
        pointY = FloatArray(totalPoints)
        pointPhase = FloatArray(totalPoints)

        val offsetX = (w - (numCols - 1) * dotSpacing) / 2f
        val offsetY = (h - (numRows - 1) * dotSpacing) / 2f

        var idx = 0
        for (r in 0 until numRows) {
            for (c in 0 until numCols) {
                val px = offsetX + c * dotSpacing
                val py = offsetY + r * dotSpacing
                pointX[idx] = px
                pointY[idx] = py

                // Unique spatial phase for organic wave movement
                val distFromCenter = sqrt((px - w / 2f).pow(2) + (py - h / 2f).pow(2))
                pointPhase[idx] = distFromCenter * 0.015f
                idx++
            }
        }
    }

    private fun startAnimation() {
        isAnimating = true
        lastFrameTime = SystemClock.uptimeMillis()
        postInvalidateOnAnimation()
    }

    fun onRmsChanged(rmsdB: Float) {
        val norm = (rmsdB.coerceIn(0f, 10f) / 10f)
        targetRms = norm
    }

    fun updateState(state: AssistantState) {
        currentState = state
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (totalPoints == 0 || width <= 0 || height <= 0) return

        val now = SystemClock.uptimeMillis()
        val dt = ((now - lastFrameTime).coerceIn(1L, 50L)) / 1000f
        lastFrameTime = now

        // Smooth RMS interpolation
        currentRms += (targetRms - currentRms) * (dt * 12f)
        targetRms *= 0.94f

        val timeSec = now / 1000f
        val cx = width / 2f
        val cy = height / 2f

        // Animation speed based on assistant state
        val speedMultiplier = when (currentState) {
            AssistantState.PROCESSING, AssistantState.EXECUTING -> 2.5f
            AssistantState.SPEAKING -> 2.0f
            AssistantState.LISTENING -> 1.5f
            else -> 0.8f
        }

        val animatedTime = timeSec * speedMultiplier

        for (i in 0 until totalPoints) {
            val px = pointX[i]
            val py = pointY[i]
            val phase = pointPhase[i]

            // Multi-harmonic wave propagation across the entire screen
            val wave1 = sin(phase - animatedTime * 2.2f)
            val wave2 = cos(px * 0.01f + animatedTime * 1.5f) * sin(py * 0.01f + animatedTime * 1.2f)
            val combinedWave = (wave1 * 0.65f + wave2 * 0.35f + 1f) * 0.5f // Range 0..1

            // Audio RMS ripple outwards across the full screen
            val distFromCenter = sqrt((px - cx).pow(2) + (py - cy).pow(2))
            val audioWave = sin(distFromCenter * 0.02f - animatedTime * 5f) * currentRms

            val energy = (combinedWave + (audioWave * 0.5f)).coerceIn(0f, 1.2f)

            // Dynamic radius & alpha for each dot
            val radius = (baseDotRadius + (energy * (maxDotRadius - baseDotRadius))).coerceIn(1.0f, maxDotRadius * 1.5f)
            val alphaNorm = (0.15f + (energy * 0.65f)).coerceIn(0.08f, 0.95f)
            val alpha = (alphaNorm * 255).toInt()

            // Glow aura on elevated energy dots
            if (energy > 0.85f && currentRms > 0.15f) {
                glowPaint.alpha = ((energy - 0.85f) * 220).toInt().coerceIn(0, 180)
                canvas.drawCircle(px, py, radius * 2.2f, glowPaint)
            }

            dotPaint.alpha = alpha
            canvas.drawCircle(px, py, radius, dotPaint)
        }

        if (isAnimating) {
            postInvalidateOnAnimation()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isAnimating = true
        lastFrameTime = SystemClock.uptimeMillis()
        postInvalidateOnAnimation()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        isAnimating = false
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        isAnimating = (visibility == VISIBLE)
        if (isAnimating) {
            lastFrameTime = SystemClock.uptimeMillis()
            postInvalidateOnAnimation()
        }
    }
}
