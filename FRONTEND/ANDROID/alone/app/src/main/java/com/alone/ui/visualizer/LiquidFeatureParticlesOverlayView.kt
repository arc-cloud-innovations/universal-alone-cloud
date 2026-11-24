package com.alone.ui.visualizer

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import com.alone.control.features.ControlFeatureTarget
import kotlin.math.*

/**
 * LiquidFeatureParticlesOverlayView — Renders subtle, non-disturbing micro-droplet
 * markers anchored to detected controlling features on the screen.
 *
 * Designed to NEVER disturb the user's screen:
 * 1. No obstructive text badge pills over buttons or content.
 * 2. Tiny micro-accent particles (~3.5dp) with gentle soft luminescence.
 * 3. Auto-fades out completely to alpha = 0 after 1.2s so screen remains pristine.
 * 4. Completely transparent to touch events (passes all touches directly to active app).
 */
class LiquidFeatureParticlesOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    companion object {
        private const val TAG = "LiquidParticlesOverlay"
    }

    data class Particle(
        var id: String,
        var name: String,
        var targetX: Float,
        var targetY: Float,
        var currentX: Float,
        var currentY: Float,
        var startX: Float,
        var startY: Float,
        var radius: Float = 10f,
        var alpha: Float = 0f,
        var targetAlpha: Float = 0.45f,
        var pulsePhase: Float = 0f,
        var arrivalProgress: Float = 0f
    )

    data class SplashDebris(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var radius: Float,
        var alpha: Float = 0.6f
    )

    private val particles = mutableListOf<Particle>()
    private val splashDebrisList = mutableListOf<SplashDebris>()
    private var fadeAnimator: ValueAnimator? = null
    private var autoFadeRunnable: Runnable? = null

    // Paints
    private val dropletCorePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val dropletGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val debrisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private var isBlasted: Boolean = false
    private var lastFrameTime = 0L
    private val density = resources.displayMetrics.density

    init {
        // Overlay view does NOT block clicks or disturb screen touches
        isClickable = false
        isFocusable = false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        // Never consume touches so user can seamlessly interact with the underlying screen
        return false
    }

    /**
     * Blasts the central liquid wave into gentle micro-droplet particles that settle on control features.
     */
    fun blastFromOrigin(originX: Float, originY: Float, targets: List<ControlFeatureTarget>) {
        if (targets.isEmpty()) return

        cancelAutoFade()
        isBlasted = true
        particles.clear()
        splashDebrisList.clear()

        // 1. Subtle burst splash debris
        val debrisCount = 10
        for (i in 0 until debrisCount) {
            val angle = (2 * Math.PI * i / debrisCount).toFloat() + (Math.random().toFloat() * 0.4f)
            val speed = (6f + Math.random().toFloat() * 8f) * density
            splashDebrisList.add(
                SplashDebris(
                    x = originX,
                    y = originY,
                    vx = cos(angle) * speed,
                    vy = sin(angle) * speed,
                    radius = (1.5f + Math.random().toFloat() * 2f) * density,
                    alpha = 0.7f
                )
            )
        }

        // 2. Spawn subtle micro-accent feature particles
        val microRadius = 3.5f * density
        targets.forEachIndexed { index, target ->
            val p = Particle(
                id = target.id,
                name = target.name,
                targetX = target.centerX,
                targetY = target.centerY,
                currentX = originX,
                currentY = originY,
                startX = originX,
                startY = originY,
                radius = microRadius,
                alpha = 0f,
                targetAlpha = 0.5f,
                pulsePhase = index * 0.6f,
                arrivalProgress = 0f
            )
            particles.add(p)
        }

        // 3. Animate flight to targets
        val flightAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 550L
            interpolator = OvershootInterpolator(0.7f)
            addUpdateListener { anim ->
                val progress = anim.animatedValue as Float
                for (p in particles) {
                    p.arrivalProgress = progress
                    p.currentX = p.startX + (p.targetX - p.startX) * progress
                    p.currentY = p.startY + (p.targetY - p.startY) * progress
                    p.alpha = min(p.targetAlpha, progress * p.targetAlpha * 1.5f)
                }
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    scheduleAutoFade()
                }
            })
        }
        flightAnimator.start()
        invalidate()
    }

    /**
     * Updates target positions when the user moves to another page.
     * Glides micro-particles smoothly, then automatically fades out cleanly.
     */
    fun updateTargets(newTargets: List<ControlFeatureTarget>) {
        if (newTargets.isEmpty()) return
        if (!isBlasted) {
            val originX = width / 2f
            val originY = height - (100f * density)
            blastFromOrigin(originX, originY, newTargets)
            return
        }

        cancelAutoFade()
        val minCount = min(particles.size, newTargets.size)

        for (i in 0 until minCount) {
            val p = particles[i]
            val t = newTargets[i]
            p.startX = p.currentX
            p.startY = p.currentY
            p.targetX = t.centerX
            p.targetY = t.centerY
            p.id = t.id
            p.name = t.name
            p.targetAlpha = 0.5f
        }

        val microRadius = 3.5f * density
        if (newTargets.size > particles.size) {
            for (i in particles.size until newTargets.size) {
                val t = newTargets[i]
                val base = particles.firstOrNull()
                val p = Particle(
                    id = t.id,
                    name = t.name,
                    targetX = t.centerX,
                    targetY = t.centerY,
                    currentX = base?.currentX ?: t.centerX,
                    currentY = base?.currentY ?: t.centerY,
                    startX = base?.currentX ?: t.centerX,
                    startY = base?.currentY ?: t.centerY,
                    radius = microRadius,
                    alpha = 0f,
                    targetAlpha = 0.5f,
                    pulsePhase = i * 0.5f,
                    arrivalProgress = 0f
                )
                particles.add(p)
            }
        } else if (particles.size > newTargets.size) {
            for (i in newTargets.size until particles.size) {
                particles[i].targetAlpha = 0f
            }
        }

        val glideAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 420L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val progress = anim.animatedValue as Float
                for (p in particles) {
                    p.currentX = p.startX + (p.targetX - p.startX) * progress
                    p.currentY = p.startY + (p.targetY - p.startY) * progress
                    p.alpha = p.alpha + (p.targetAlpha - p.alpha) * 0.2f
                }
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    scheduleAutoFade()
                }
            })
        }
        glideAnimator.start()
    }

    private fun scheduleAutoFade() {
        cancelAutoFade()
        val r = Runnable { fadeOutParticles() }
        autoFadeRunnable = r
        postDelayed(r, 1200L)
    }

    private fun cancelAutoFade() {
        autoFadeRunnable?.let { removeCallbacks(it) }
        autoFadeRunnable = null
        fadeAnimator?.cancel()
    }

    /**
     * Smoothly fades out particles so they don't linger or disturb the user's screen.
     */
    fun fadeOutParticles() {
        if (particles.isEmpty() && splashDebrisList.isEmpty()) return
        fadeAnimator?.cancel()

        val startAlphas = particles.map { it.alpha }
        fadeAnimator = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = 400L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val factor = anim.animatedValue as Float
                particles.forEachIndexed { i, p ->
                    val initA = startAlphas.getOrNull(i) ?: 0.5f
                    p.alpha = initA * factor
                }
                for (d in splashDebrisList) {
                    d.alpha *= factor
                }
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    particles.clear()
                    splashDebrisList.clear()
                    isBlasted = false
                    invalidate()
                }
            })
            start()
        }
    }

    /**
     * Resets and clears the particles overlay immediately.
     */
    fun resetParticles() {
        cancelAutoFade()
        isBlasted = false
        particles.clear()
        splashDebrisList.clear()
        invalidate()
    }

    val isParticlesActive: Boolean get() = isBlasted && particles.isNotEmpty()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!isBlasted && particles.isEmpty() && splashDebrisList.isEmpty()) return

        val now = SystemClock.uptimeMillis()
        val dt = if (lastFrameTime == 0L) 0.016f else ((now - lastFrameTime) / 1000f).coerceAtMost(0.05f)
        lastFrameTime = now

        // 1. Draw subtle splash debris
        val debrisIterator = splashDebrisList.iterator()
        while (debrisIterator.hasNext()) {
            val d = debrisIterator.next()
            d.x += d.vx * dt * 60f
            d.y += d.vy * dt * 60f
            d.alpha -= dt * 3.2f
            d.radius = max(0.5f, d.radius - dt * 2.2f)

            if (d.alpha <= 0.02f) {
                debrisIterator.remove()
                continue
            }

            debrisPaint.shader = RadialGradient(
                d.x, d.y, max(1f, d.radius * 2f),
                Color.argb((d.alpha * 180).toInt(), 56, 189, 248),
                Color.argb(0, 2, 132, 199),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(d.x, d.y, d.radius, debrisPaint)
        }

        // 2. Draw subtle micro-accent dots (No text badges to prevent screen disturbance)
        for (p in particles) {
            if (p.alpha <= 0.01f) continue

            p.pulsePhase += dt * 3.0f
            val pulse = (sin(p.pulsePhase.toDouble()).toFloat() + 1f) * 0.5f // 0f to 1f

            val px = p.currentX
            val py = p.currentY
            val baseR = p.radius
            val haloR = baseR * (1.25f + pulse * 0.25f)

            // Very subtle outer glowing ring
            ringPaint.strokeWidth = 1f * density
            val ringAlpha = ((0.2f + pulse * 0.2f) * p.alpha * 255).toInt().coerceIn(0, 255)
            ringPaint.color = Color.argb(ringAlpha, 56, 189, 248)
            canvas.drawCircle(px, py, haloR, ringPaint)

            // Soft outer luminescence
            dropletGlowPaint.shader = RadialGradient(
                px, py, haloR * 1.3f,
                intArrayOf(
                    Color.argb((0.30f * p.alpha * 255).toInt(), 56, 189, 248),
                    Color.argb((0.10f * p.alpha * 255).toInt(), 2, 132, 199),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.6f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(px, py, haloR * 1.3f, dropletGlowPaint)

            // Inner pearl core micro-dot
            dropletCorePaint.shader = RadialGradient(
                px - baseR * 0.25f, py - baseR * 0.3f, baseR * 1.1f,
                intArrayOf(
                    Color.argb((p.alpha * 255).toInt(), 255, 255, 255), // Glint
                    Color.argb((p.alpha * 230).toInt(), 56, 189, 248),   // Cyan
                    Color.argb((p.alpha * 180).toInt(), 2, 132, 199)    // Sky Blue
                ),
                floatArrayOf(0f, 0.35f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(px, py, baseR, dropletCorePaint)
        }

        // Loop animation while active
        if (particles.isNotEmpty() || splashDebrisList.isNotEmpty()) {
            postInvalidateOnAnimation()
        }
    }
}
