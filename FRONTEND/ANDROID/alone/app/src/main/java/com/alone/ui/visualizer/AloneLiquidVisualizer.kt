package com.alone.ui.visualizer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import com.alone.R
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * AloneLiquidVisualizer — "A Living Liquid Intelligence."
 *
 * Replaces traditional waveforms, dots, and equalizer bars with a physical
 * transparent liquid/glass orb representing the ALONE Brain.
 */
open class AloneLiquidVisualizer @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    // Tap callback (reveals ask bar)
    var onBallClickListener: (() -> Unit)? = null

    // State
    var currentState: LiquidState = LiquidState.ALONE_IDLE
        private set

    // Submodules
    private val audioEngine = AudioReactiveLiquidEngine()
    private val physics = LiquidPhysics()
    private val liquidRenderer = LiquidRenderer(context)
    private val rippleRenderer = RippleRenderer()
    private val reflectionRenderer = ReflectionRenderer()

    private val activationAnimator = ActivationAnimator(
        onUpdate = { postInvalidateOnAnimation() },
        onStateChanged = { newState ->
            currentState = newState
            postInvalidateOnAnimation()
        },
        onTriggerSplash = {
            val maxR = width * 0.52f
            rippleRenderer.triggerSplashBlast(ballX, bottomTouchY, baseRadius, maxR, resources.displayMetrics.density, isSlowMo = true)
        }
    )

    private val dismissAnimator = DismissAnimator(
        onUpdate = { postInvalidateOnAnimation() },
        onTriggerRipple = {
            val maxR = width * 0.40f
            rippleRenderer.triggerDismissRipple(ballX, bottomTouchY, baseRadius, maxR, resources.displayMetrics.density)
        },
        onComplete = {
            currentState = LiquidState.ALONE_IDLE
            dismissCallback?.invoke()
            dismissCallback = null
        }
    )

    private var dismissCallback: (() -> Unit)? = null

    // Geometry
    private var ballX = 0f
    private var middleY = 0f
    private var bottomTouchY = 0f
    private var baseRadius = 0f

    // Textures
    private val floorGlowBitmap: Bitmap? by lazy { loadBitmap(R.drawable.alone_water_floor_glow) }

    private fun loadBitmap(resId: Int): Bitmap? {
        return try {
            val d = ContextCompat.getDrawable(context, resId) ?: return null
            val w = d.intrinsicWidth.coerceAtLeast(100)
            val h = d.intrinsicHeight.coerceAtLeast(100)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            d.setBounds(0, 0, w, h)
            d.draw(canvas)
            bmp
        } catch (e: Exception) {
            null
        }
    }

    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    private var lastFrameTime = 0L
    private var lastVoiceRippleTime = 0L
    private var isTouchInsideBall = false

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        isClickable = true
        isFocusable = true
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            ballX = w / 2f
            // 58% of screen width (matching reference phone mockup)
            val ballDiameter = w * 0.58f
            baseRadius = ballDiameter / 2f

            middleY = h * 0.465f
            bottomTouchY = h - (65f * resources.displayMetrics.density)

            startEntranceSequence()
        }
    }

    /**
     * Starts the full physical activation sequence:
     * Center tiny point -> Droplet -> Fall -> Impact & Splash -> Rise -> Form Orb -> Listening.
     */
    fun startEntranceSequence() {
        if (height <= 0) return
        dismissAnimator.cancel()
        rippleRenderer.clear()
        audioEngine.reset()
        activationAnimator.start(middleY, bottomTouchY, baseRadius)
    }

    /**
     * Starts the signature dismissal sequence:
     * Compress -> stretch downward -> droplet -> fall -> ripple -> disappear.
     */
    fun startDismissSequence(onComplete: () -> Unit) {
        if (height <= 0) {
            onComplete()
            return
        }
        activationAnimator.cancel()
        currentState = LiquidState.DISMISSING
        dismissCallback = onComplete
        dismissAnimator.start(middleY, bottomTouchY, baseRadius)
    }

    /**
     * Updates the assistant / brain state.
     */
    fun setLiquidState(state: LiquidState) {
        if (activationAnimator.isRunning || dismissAnimator.isRunning) return
        currentState = state
        invalidate()
    }

    /**
     * Feeds speech audio RMS loudness.
     */
    fun onRmsChanged(rms: Float, isTts: Boolean = false) {
        audioEngine.onRmsReceived(rms, isTts)

        val now = SystemClock.uptimeMillis()
        if (rms > 7f && now - lastVoiceRippleTime > 380) {
            lastVoiceRippleTime = now
            val maxR = width * 0.48f
            rippleRenderer.triggerVoiceRipple(
                ballX, bottomTouchY, baseRadius, maxR,
                resources.displayMetrics.density,
                audioEngine.rippleStrength
            )
        }
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                val dx = event.x - ballX
                val dy = event.y - middleY
                val dist = sqrt(dx * dx + dy * dy)
                if (dist <= baseRadius * 1.25f) {
                    isTouchInsideBall = true
                    invalidate()
                    return true
                }
                isTouchInsideBall = false
            }
            MotionEvent.ACTION_UP -> {
                if (isTouchInsideBall) {
                    isTouchInsideBall = false
                    performClick()
                    onBallClickListener?.invoke()
                    val maxR = width * 0.35f
                    rippleRenderer.triggerVoiceRipple(
                        ballX, bottomTouchY, baseRadius, maxR,
                        resources.displayMetrics.density,
                        0.75f
                    )
                    invalidate()
                    return true
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                isTouchInsideBall = false
                invalidate()
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val now = SystemClock.uptimeMillis()
        val dt = if (lastFrameTime > 0) ((now - lastFrameTime) / 1000f).coerceIn(0.005f, 0.05f) else 0.016f
        lastFrameTime = now

        // 1. Update Submodule Physics
        audioEngine.update(dt)
        physics.update(
            dt,
            currentState,
            audioEngine.surfaceDisplacement,
            audioEngine.scale,
            audioEngine.horizontalStretch,
            audioEngine.verticalStretch
        )
        rippleRenderer.update()

        // 2. Draw Floor Reflection Pool (Water at the bottom)
        reflectionRenderer.draw(
            canvas,
            floorGlowBitmap,
            ballX,
            bottomTouchY,
            baseRadius,
            audioEngine.glowIntensity,
            resources.displayMetrics.density
        )

        // 3. Draw Perspective Surface Ripples
        rippleRenderer.draw(canvas, ballX, bottomTouchY, wavePaint)

        // 4. Render State Sequences
        when {
            activationAnimator.isRunning -> {
                // Liquid Point
                liquidRenderer.drawLiquidPoint(
                    canvas, ballX, middleY,
                    activationAnimator.pointRadius,
                    activationAnimator.pointAlpha
                )
                // Droplet
                liquidRenderer.drawDroplet(
                    canvas, ballX, activationAnimator.dropletY,
                    activationAnimator.dropletRadius,
                    activationAnimator.dropletStretch,
                    activationAnimator.dropletAlpha
                )
                // Column
                liquidRenderer.drawLiquidColumn(
                    canvas, ballX, bottomTouchY,
                    baseRadius * 2.0f,
                    activationAnimator.columnAlpha
                )
                // Splash
                liquidRenderer.drawCrownSplash(
                    canvas, ballX, bottomTouchY,
                    baseRadius * 2.1f,
                    activationAnimator.splashAlpha
                )
                // Orb Forming & Rising
                liquidRenderer.drawOrb(
                    canvas, ballX, activationAnimator.orbY,
                    baseRadius,
                    activationAnimator.orbBounceScaleX,
                    activationAnimator.orbBounceScaleY,
                    activationAnimator.orbAlpha,
                    physics.internalRotationAngle,
                    audioEngine.audioAmplitude,
                    currentState,
                    physics.fluidTime,
                    0f
                )
            }
            dismissAnimator.isRunning -> {
                // Compressing & Falling Orb
                liquidRenderer.drawOrb(
                    canvas, ballX, middleY,
                    baseRadius,
                    dismissAnimator.orbScaleX,
                    dismissAnimator.orbScaleY,
                    dismissAnimator.orbAlpha,
                    physics.internalRotationAngle,
                    0f,
                    currentState,
                    physics.fluidTime,
                    dismissAnimator.dismissT
                )
                // Falling Droplet
                liquidRenderer.drawDroplet(
                    canvas, ballX, dismissAnimator.dropletY,
                    dismissAnimator.dropletRadius,
                    dismissAnimator.dropletStretch,
                    dismissAnimator.dropletAlpha
                )
            }
            else -> {
                // Active Liquid Intelligence Orb at middle of screen
                liquidRenderer.drawOrb(
                    canvas, ballX, middleY,
                    baseRadius,
                    physics.fluidScaleX,
                    physics.fluidScaleY,
                    1.0f,
                    physics.internalRotationAngle,
                    audioEngine.audioAmplitude,
                    currentState,
                    physics.fluidTime,
                    0f
                )
            }
        }

        // 60 FPS smooth rendering loop
        postInvalidateOnAnimation()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        activationAnimator.cancel()
        dismissAnimator.cancel()
    }
}
