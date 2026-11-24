package com.alone.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import com.alone.assistant.AssistantState
import kotlin.math.*
import kotlin.random.Random

/**
 * High-performance 3D Dotted Particle Sphere & Ambient Stippled Field.
 * Implements the minimalist dot UI style:
 * 1. Central 3D Fibonacci Particle Sphere (revolving, voice-reactive, depth-shaded).
 * 2. Lightly scattered ambient floating dots across the screen ("litly" on the screen).
 */
class DotParticleSphereView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    companion object {
        private const val SPHERE_DOT_COUNT = 380
        private const val AMBIENT_DOT_COUNT = 36
        private const val GOLDEN_RATIO = 2.399963229728653f // pi * (3 - sqrt(5))
    }

    // Paint objects (pre-allocated, zero allocations in onDraw)
    private val dotFrontPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }

    private val dotBackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#94A3B8") // Cool slate/silver for depth
    }

    private val dotGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#38BDF8") // Subtle cyan/electric blue glow
    }

    private val ambientDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }

    // 3D Model Coordinates (Fibonacci sphere unit points)
    private val sphereX = FloatArray(SPHERE_DOT_COUNT)
    private val sphereY = FloatArray(SPHERE_DOT_COUNT)
    private val sphereZ = FloatArray(SPHERE_DOT_COUNT)
    private val dotSizes = FloatArray(SPHERE_DOT_COUNT)

    // Ambient floating dots
    private class AmbientDot(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var radius: Float,
        var baseAlpha: Float,
        var pulseSpeed: Float,
        var phase: Float
    )

    private val ambientDots = ArrayList<AmbientDot>(AMBIENT_DOT_COUNT)

    // Animation & Physics State
    private var rotationAngleY = 0f
    private var rotationAngleX = 0.25f // Slight tilt for 3D perspective
    private var lastFrameTime = SystemClock.uptimeMillis()
    private var isAnimating = false

    // Voice & State Dynamics
    private var currentRms = 0f
    private var targetRms = 0f
    private var dynamicRadius = 110f // dp to px in onSizeChanged
    private var baseSphereRadius = 110f
    private var sphereCenterYRatio = 0.42f // Centered nicely above the bottom card
    private var currentState: AssistantState = AssistantState.IDLE

    init {
        // Generate uniform Fibonacci sphere distribution
        for (i in 0 until SPHERE_DOT_COUNT) {
            val y = 1f - (i / (SPHERE_DOT_COUNT - 1f)) * 2f // From 1 to -1
            val radiusAtY = sqrt(max(0f, 1f - y * y))
            val theta = GOLDEN_RATIO * i

            sphereX[i] = cos(theta) * radiusAtY
            sphereY[i] = y
            sphereZ[i] = sin(theta) * radiusAtY

            // Subtle natural dot size variation
            dotSizes[i] = 1.8f + (Random.nextFloat() * 1.4f)
        }

        startAnimationLoop()
    }

    private fun initAmbientDots(w: Float, h: Float) {
        ambientDots.clear()
        val rng = Random(42)
        for (i in 0 until AMBIENT_DOT_COUNT) {
            ambientDots.add(
                AmbientDot(
                    x = rng.nextFloat() * w,
                    y = rng.nextFloat() * h,
                    vx = (rng.nextFloat() - 0.5f) * 18f, // Pixels per second
                    vy = (rng.nextFloat() - 0.5f) * 18f,
                    radius = 1.2f + rng.nextFloat() * 2.2f,
                    baseAlpha = 0.12f + rng.nextFloat() * 0.28f, // Light and subtle ("litly")
                    pulseSpeed = 1.0f + rng.nextFloat() * 2.0f,
                    phase = rng.nextFloat() * (PI.toFloat() * 2f)
                )
            )
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val density = resources.displayMetrics.density
        baseSphereRadius = min(w, h) * 0.28f
        dynamicRadius = baseSphereRadius
        initAmbientDots(w.toFloat(), h.toFloat())
    }

    private fun startAnimationLoop() {
        isAnimating = true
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
        if (width <= 0 || height <= 0) return

        val now = SystemClock.uptimeMillis()
        val dt = ((now - lastFrameTime).coerceIn(1L, 50L)) / 1000f
        lastFrameTime = now

        // Smooth RMS interpolation
        currentRms += (targetRms - currentRms) * (dt * 12f)
        targetRms *= 0.95f // Decay

        // Dynamic sphere expansion based on speech/audio RMS
        val expansionFactor = 1.0f + (currentRms * 0.35f)
        val activeRadius = baseSphereRadius * expansionFactor

        // 1. Draw Light Ambient Floating Dots Across Screen ("litly" on the screen)
        drawAmbientDots(canvas, dt, now)

        // 2. Draw 3D Fibonacci Dot Sphere in Center
        drawDotSphere(canvas, activeRadius, dt, now)

        if (isAnimating) {
            postInvalidateOnAnimation()
        }
    }

    private fun drawAmbientDots(canvas: Canvas, dt: Float, now: Long) {
        val w = width.toFloat()
        val h = height.toFloat()
        val timeSec = now / 1000f

        for (dot in ambientDots) {
            // Update floating position
            dot.x += dot.vx * dt
            dot.y += dot.vy * dt

            // Wrap around edges gently
            if (dot.x < 0f) dot.x += w
            if (dot.x > w) dot.x -= w
            if (dot.y < 0f) dot.y += h
            if (dot.y > h) dot.y -= h

            // Subtle twinkling brightness
            val twinkle = (sin(timeSec * dot.pulseSpeed + dot.phase) + 1f) * 0.5f
            val alphaFloat = (dot.baseAlpha + twinkle * 0.2f).coerceIn(0.05f, 0.55f)
            ambientDotPaint.alpha = (alphaFloat * 255).toInt()

            canvas.drawCircle(dot.x, dot.y, dot.radius, ambientDotPaint)
        }
    }

    private fun drawDotSphere(canvas: Canvas, radius: Float, dt: Float, now: Long) {
        val cx = width / 2f
        val cy = height * sphereCenterYRatio

        // Continuous smooth rotation in 3D
        val speedMultiplier = when (currentState) {
            AssistantState.PROCESSING, AssistantState.EXECUTING -> 2.2f
            AssistantState.LISTENING -> 1.4f
            AssistantState.SPEAKING -> 1.6f
            else -> 0.8f
        }

        rotationAngleY += dt * 0.85f * speedMultiplier
        rotationAngleX = 0.28f + sin(now / 3000f) * 0.12f

        val cosY = cos(rotationAngleY)
        val sinY = sin(rotationAngleY)
        val cosX = cos(rotationAngleX)
        val sinX = sin(rotationAngleX)

        val cameraDistance = 3.2f // Camera distance for depth perspective
        val timeSec = now / 1000f

        for (i in 0 until SPHERE_DOT_COUNT) {
            val ox = sphereX[i]
            val oy = sphereY[i]
            val oz = sphereZ[i]

            // 1. Rotate around Y axis
            val x1 = ox * cosY + oz * sinY
            val z1 = -ox * sinY + oz * cosY

            // 2. Rotate around X axis
            val y2 = oy * cosX - z1 * sinX
            val z2 = oy * sinX + z1 * cosX

            // Subtle harmonic breathing wave on the sphere surface
            val wave = sin(3f * ox + 2f * oy + timeSec * 3f) * 0.035f
            val dotR = radius * (1f + wave)

            // Perspective scale
            val depthScale = cameraDistance / (cameraDistance + z2)
            val screenX = cx + x1 * dotR * depthScale
            val screenY = cy + y2 * dotR * depthScale
            val dotRadius = dotSizes[i] * depthScale

            // Depth shading: dots in front are bright & glowing; dots in back are dimmer
            val depthNorm = ((z2 + 1f) * 0.5f).coerceIn(0f, 1f) // 0 = back, 1 = front

            if (depthNorm > 0.45f) {
                // Front hemisphere: Crisp white with subtle halo
                val alpha = (depthNorm * 255).toInt().coerceIn(120, 255)
                dotFrontPaint.alpha = alpha

                // Extra subtle cyan glow for outermost front dots
                if (depthNorm > 0.75f && currentRms > 0.1f) {
                    dotGlowPaint.alpha = ((currentRms * 140) * depthNorm).toInt().coerceIn(0, 180)
                    canvas.drawCircle(screenX, screenY, dotRadius * 2.2f, dotGlowPaint)
                }

                canvas.drawCircle(screenX, screenY, dotRadius, dotFrontPaint)
            } else {
                // Back hemisphere: Subdued slate dots creating 3D translucency
                val alpha = ((depthNorm / 0.45f) * 90).toInt().coerceIn(25, 90)
                dotBackPaint.alpha = alpha
                canvas.drawCircle(screenX, screenY, dotRadius * 0.85f, dotBackPaint)
            }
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
