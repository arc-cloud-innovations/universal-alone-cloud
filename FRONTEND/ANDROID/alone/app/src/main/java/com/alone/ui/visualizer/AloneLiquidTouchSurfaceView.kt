package com.alone.ui.visualizer

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.*
import kotlin.random.Random

/**
 * AloneLiquidTouchSurfaceView — Interactive Full-Screen Pure Glass Liquid Touch Surface.
 *
 * Provides a 100% transparent "empty screen" overlay where ANY tap or touch gesture
 * at any coordinate causes dynamic liquid ripples, water waves, fluid wakes, and
 * micro-droplet splashes to propagate across the display like physical water.
 */
class AloneLiquidTouchSurfaceView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    companion object {
        private const val TAG = "ALONE/LiquidTouch"
        private const val MAX_RIPPLES = 40
        private const val MAX_DROPLETS = 60
    }

    var onDoubleTapDismiss: (() -> Unit)? = null
    var onSingleTapListener: ((Float, Float) -> Unit)? = null

    // Liquid Ripple Entity
    data class LiquidWave(
        var centerX: Float,
        var centerY: Float,
        var radius: Float,
        val maxRadius: Float,
        var alpha: Float,
        val color: Int,
        var strokeWidth: Float,
        var speed: Float,
        val damping: Float = 0.965f,
        var wavePhase: Float = 0f,
        val isCaustic: Boolean = false
    )

    // Micro-droplet Particle Entity (Water Splash)
    data class SplashDroplet(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var radius: Float,
        var alpha: Float,
        val color: Int,
        val decay: Float = 0.94f
    )

    private val waves = mutableListOf<LiquidWave>()
    private val droplets = mutableListOf<SplashDroplet>()

    // Paints
    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val dropletPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val causticPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val density = resources.displayMetrics.density
    private var lastTapTime = 0L
    private var lastMoveX = -1f
    private var lastMoveY = -1f
    private var isAnimating = false

    init {
        // 100% transparent empty canvas by default
        setBackgroundColor(Color.TRANSPARENT)
        isClickable = true
        isFocusable = true
    }

    /**
     * Triggers dynamic liquid wave ripples and water splash at (x, y).
     */
    fun triggerLiquidTouch(x: Float, y: Float, intensity: Float = 1.0f) {
        val baseR = 12f * density
        val maxR = (width.coerceAtLeast(1080) * 0.65f).coerceIn(300f * density, 800f * density)

        // 1. Concentric Wave 1: Ultra-crisp primary shockwave (Liquid Cyan Glow)
        waves.add(
            LiquidWave(
                centerX = x,
                centerY = y,
                radius = baseR,
                maxRadius = maxR * intensity,
                alpha = 0.95f,
                color = Color.parseColor("#8067E8F9"),
                strokeWidth = 3.6f * density,
                speed = 7.5f * density,
                damping = 0.955f,
                isCaustic = true
            )
        )

        // 2. Concentric Wave 2: Pure White/Refraction Specular Rim
        waves.add(
            LiquidWave(
                centerX = x,
                centerY = y,
                radius = baseR * 0.5f,
                maxRadius = maxR * 0.82f * intensity,
                alpha = 0.85f,
                color = Color.parseColor("#CCFFFFFF"),
                strokeWidth = 2.0f * density,
                speed = 5.8f * density,
                damping = 0.962f,
                isCaustic = false
            )
        )

        // 3. Concentric Wave 3: Deep harmonic neon water wave
        waves.add(
            LiquidWave(
                centerX = x,
                centerY = y,
                radius = baseR * 0.2f,
                maxRadius = maxR * 1.1f * intensity,
                alpha = 0.70f,
                color = Color.parseColor("#4D00E5FF"),
                strokeWidth = 4.8f * density,
                speed = 4.5f * density,
                damping = 0.970f,
                isCaustic = false
            )
        )

        // 4. Concentric Wave 4: Soft outer refraction meniscus
        waves.add(
            LiquidWave(
                centerX = x,
                centerY = y,
                radius = baseR * 0.1f,
                maxRadius = maxR * 1.3f * intensity,
                alpha = 0.50f,
                color = Color.parseColor("#3338BDF8"),
                strokeWidth = 1.8f * density,
                speed = 3.2f * density,
                damping = 0.975f,
                isCaustic = false
            )
        )

        // 5. Radial micro-splash droplets
        val dropletCount = (8 * intensity).toInt().coerceIn(6, 16)
        for (i in 0 until dropletCount) {
            val angle = Random.nextFloat() * 2f * Math.PI.toFloat()
            val speed = (Random.nextFloat() * 4.5f + 2.5f) * density
            droplets.add(
                SplashDroplet(
                    x = x,
                    y = y,
                    vx = cos(angle) * speed,
                    vy = sin(angle) * speed,
                    radius = (Random.nextFloat() * 2.2f + 1.8f) * density,
                    alpha = 0.90f,
                    color = if (i % 2 == 0) Color.parseColor("#B367E8F9") else Color.parseColor("#E6FFFFFF"),
                    decay = Random.nextFloat() * 0.04f + 0.92f
                )
            )
        }

        pruneOldEntities()
        startAnimationLoop()
    }

    /**
     * Gentle fluid wake ripple for finger drag / motion trail.
     */
    private fun triggerFluidWake(x: Float, y: Float) {
        waves.add(
            LiquidWave(
                centerX = x,
                centerY = y,
                radius = 8f * density,
                maxRadius = 140f * density,
                alpha = 0.65f,
                color = Color.parseColor("#6638BDF8"),
                strokeWidth = 2.4f * density,
                speed = 4.2f * density,
                damping = 0.94f,
                isCaustic = true
            )
        )
        pruneOldEntities()
        startAnimationLoop()
    }

    private fun pruneOldEntities() {
        if (waves.size > MAX_RIPPLES) {
            waves.subList(0, waves.size - MAX_RIPPLES).clear()
        }
        if (droplets.size > MAX_DROPLETS) {
            droplets.subList(0, droplets.size - MAX_DROPLETS).clear()
        }
    }

    private fun startAnimationLoop() {
        if (!isAnimating) {
            isAnimating = true
            postInvalidateOnAnimation()
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val now = SystemClock.uptimeMillis()
                if (now - lastTapTime < 350L) {
                    // Double tap: expansive mega water burst & dismiss
                    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    triggerLiquidTouch(x, y, intensity = 1.6f)
                    onDoubleTapDismiss?.invoke()
                } else {
                    // Single tap: fluid liquid ripple
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    triggerLiquidTouch(x, y, intensity = 1.0f)
                    onSingleTapListener?.invoke(x, y)
                }
                lastTapTime = now
                lastMoveX = x
                lastMoveY = y
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                val index = event.actionIndex
                val px = event.getX(index)
                val py = event.getY(index)
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                triggerLiquidTouch(px, py, intensity = 0.9f)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = x - lastMoveX
                val dy = y - lastMoveY
                val dist = sqrt(dx * dx + dy * dy)
                if (dist > 18f * density) {
                    triggerFluidWake(x, y)
                    lastMoveX = x
                    lastMoveY = y
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                lastMoveX = -1f
                lastMoveY = -1f
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        if (waves.isEmpty() && droplets.isEmpty()) {
            isAnimating = false
            return
        }

        // 1. Draw Liquid Waves / Water Ripples
        val waveIterator = waves.iterator()
        while (waveIterator.hasNext()) {
            val wave = waveIterator.next()

            // Update physical expansion & damping
            wave.radius += wave.speed
            wave.speed *= 0.982f
            wave.alpha *= wave.damping
            wave.wavePhase += 0.08f

            if (wave.alpha <= 0.02f || wave.radius >= wave.maxRadius) {
                waveIterator.remove()
                continue
            }

            val currentAlpha = (wave.alpha * 255).toInt().coerceIn(0, 255)
            wavePaint.color = wave.color
            wavePaint.alpha = currentAlpha
            wavePaint.strokeWidth = wave.strokeWidth * (wave.alpha.coerceIn(0.2f, 1.0f))

            // Draw primary water wave ring
            canvas.drawCircle(wave.centerX, wave.centerY, wave.radius, wavePaint)

            // Optional caustic refraction arc for realistic liquid light optics
            if (wave.isCaustic && wave.alpha > 0.35f) {
                val causticAlpha = ((wave.alpha * 0.7f) * 255).toInt().coerceIn(0, 255)
                causticPaint.color = Color.parseColor("#E0F7FA")
                causticPaint.alpha = causticAlpha
                causticPaint.strokeWidth = (wave.strokeWidth * 0.6f).coerceAtLeast(1.2f)

                // Arc highlight along top-left quadrant (simulating ambient light refraction)
                val arcRect = RectF(
                    wave.centerX - wave.radius,
                    wave.centerY - wave.radius,
                    wave.centerX + wave.radius,
                    wave.centerY + wave.radius
                )
                canvas.drawArc(arcRect, 200f, 85f, false, causticPaint)
            }
        }

        // 2. Draw Micro-Droplets (Water Splash)
        val dropletIterator = droplets.iterator()
        while (dropletIterator.hasNext()) {
            val d = dropletIterator.next()

            d.x += d.vx
            d.y += d.vy
            d.vx *= 0.94f
            d.vy *= 0.94f
            d.alpha *= d.decay

            if (d.alpha <= 0.03f) {
                dropletIterator.remove()
                continue
            }

            val dAlpha = (d.alpha * 255).toInt().coerceIn(0, 255)
            dropletPaint.color = d.color
            dropletPaint.alpha = dAlpha
            canvas.drawCircle(d.x, d.y, d.radius, dropletPaint)

            // Micro specular highlight on droplet
            if (d.radius > 2.0f * density) {
                dropletPaint.color = Color.WHITE
                dropletPaint.alpha = (dAlpha * 0.8f).toInt().coerceIn(0, 255)
                canvas.drawCircle(d.x - d.radius * 0.25f, d.y - d.radius * 0.25f, d.radius * 0.4f, dropletPaint)
            }
        }

        // Continue rendering while any wave or droplet is alive
        if (waves.isNotEmpty() || droplets.isNotEmpty()) {
            postInvalidateOnAnimation()
        } else {
            isAnimating = false
        }
    }
}

