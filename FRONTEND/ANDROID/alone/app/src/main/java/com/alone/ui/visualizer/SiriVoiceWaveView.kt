package com.alone.ui.visualizer

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.OvershootInterpolator
import kotlin.math.*

/**
 * SiriVoiceWaveView — ALONE Liquid Intelligence Voice Visualizer.
 *
 * Implements the physical water/glass liquid visualizer matching stage1_raw.png:
 * - Transparent crystal water sphere with physical ray-tracing optics
 * - Dual chromatic caustics: Electric Sky Cyan (left) & Warm Golden Amber (lower-right)
 * - Upper internal curved liquid meniscus / bubble lens
 * - Real-time audio-reactive fluid surface deformation driven by speech RMS
 * - Ambient warm floor reflection pool below the floating orb
 */
open class SiriVoiceWaveView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var onBallClickListener: (() -> Unit)? = null
    var compactMode: Boolean = false

    var currentState: LiquidState = LiquidState.ALONE_IDLE
        private set

    // Audio reactivity
    private var targetRms = 0f
    private var smoothedRms = 0f
    private var isTtsActive = false

    // Time & Animation
    private var lastFrameTime = 0L
    private var elapsedSeconds = 0f

    // Dismissal
    private var dismissAlpha = 1.0f
    private var dismissScale = 1.0f
    private var isDismissing = false

    // Paints
    private val floorPoolPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val innerVoidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val cyanCausticPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val amberCausticPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val lensPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val lensTroughPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val spec1Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val spec2Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    // Paths
    private val circleClipPath = Path()
    private val lensPath = Path()
    private val tempRect = RectF()

    // Bitmaps matching stage1_raw.png
    private var orbBitmap: Bitmap? = null
    private var floorBitmap: Bitmap? = null
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val floorDstRect = RectF()
    private val orbDstRect = RectF()
    private var rotationAngle = 0f

    init {
        isClickable = true
        isFocusable = true
        loadStage1Assets()
    }

    override fun performClick(): Boolean {
        super.performClick()
        onBallClickListener?.invoke()
        return true
    }

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        if (!isClickable) return super.onTouchEvent(event)
        when (event.action) {
            android.view.MotionEvent.ACTION_DOWN -> {
                animate().scaleX(0.92f).scaleY(0.92f).setDuration(80).start()
                return true
            }
            android.view.MotionEvent.ACTION_UP -> {
                animate().scaleX(1.0f).scaleY(1.0f).setDuration(120).start()
                performClick()
                return true
            }
            android.view.MotionEvent.ACTION_CANCEL -> {
                animate().scaleX(1.0f).scaleY(1.0f).setDuration(120).start()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (orbBitmap == null || floorBitmap == null) {
            loadStage1Assets()
        }
        isDismissing = false
        if (dismissAlpha < 0.1f) dismissAlpha = 1.0f
        if (dismissScale < 0.1f) dismissScale = 1.0f
        alpha = 1.0f
        scaleX = 1.0f
        scaleY = 1.0f
        postInvalidateOnAnimation()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        if (visibility == View.VISIBLE) {
            isDismissing = false
            if (dismissAlpha < 0.1f) dismissAlpha = 1.0f
            if (dismissScale < 0.1f) dismissScale = 1.0f
            alpha = 1.0f
            scaleX = 1.0f
            scaleY = 1.0f
            postInvalidateOnAnimation()
        }
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == View.VISIBLE) {
            isDismissing = false
            if (dismissAlpha < 0.1f) dismissAlpha = 1.0f
            if (dismissScale < 0.1f) dismissScale = 1.0f
            alpha = 1.0f
            scaleX = 1.0f
            scaleY = 1.0f
            postInvalidateOnAnimation()
        }
    }

    private fun loadStage1Assets() {
        try {
            if (orbBitmap == null) {
                orbBitmap = BitmapFactory.decodeResource(resources, com.alone.R.drawable.alone_stage1_orb)
            }
            if (floorBitmap == null) {
                floorBitmap = BitmapFactory.decodeResource(resources, com.alone.R.drawable.alone_stage1_floor)
            }
        } catch (e: Throwable) {
            android.util.Log.w("SiriVoiceWaveView", "Stage1 assets load fallback: ${e.message}")
        }
    }

    /**
     * Updates speech audio RMS loudness in real time.
     */
    fun onRmsChanged(rms: Float, isTts: Boolean = false) {
        this.isTtsActive = isTts
        val normalized = (rms / 28f).coerceIn(0f, 1.2f)
        targetRms = normalized
        postInvalidateOnAnimation()
    }

    fun setLiquidState(state: LiquidState) {
        this.currentState = state
        isDismissing = false
        if (dismissAlpha < 0.1f) dismissAlpha = 1.0f
        if (dismissScale < 0.1f) dismissScale = 1.0f
        postInvalidateOnAnimation()
    }

    fun resetEntranceState() {
        isDismissing = false
        dismissAlpha = 1.0f
        dismissScale = 1.0f
        visibility = View.VISIBLE
        alpha = 1.0f
        scaleX = 1.0f
        scaleY = 1.0f
        translationY = 0f
        postInvalidateOnAnimation()
    }

    fun startEntranceSequence() {
        isDismissing = false
        visibility = View.VISIBLE
        alpha = 1.0f
        scaleX = 1.0f
        scaleY = 1.0f
        translationY = 0f
        dismissAlpha = 1.0f
        dismissScale = 1.0f
        postInvalidateOnAnimation()

        ValueAnimator.ofFloat(0.35f, 1.0f).apply {
            duration = 240
            interpolator = OvershootInterpolator(1.2f)
            addUpdateListener { animator ->
                val f = animator.animatedValue as Float
                dismissScale = f
                dismissAlpha = (f * 1.4f).coerceIn(0f, 1f)
                postInvalidateOnAnimation()
            }
            start()
        }
    }

    fun startDismissSequence(onComplete: () -> Unit) {
        if (isDismissing) {
            onComplete()
            return
        }
        isDismissing = true
        ValueAnimator.ofFloat(1f, 0f).apply {
            duration = 240
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener { animator ->
                val f = animator.animatedValue as Float
                dismissAlpha = f
                dismissScale = f
                postInvalidateOnAnimation()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    onComplete()
                }
                override fun onAnimationCancel(animation: android.animation.Animator) {
                    onComplete()
                }
            })
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        if (!isDismissing && dismissAlpha < 0.15f) {
            dismissAlpha = 1.0f
            dismissScale = 1.0f
        }
        if (isDismissing && dismissAlpha <= 0.01f) return

        val density = resources.displayMetrics.density

        val now = SystemClock.uptimeMillis()
        val dt = if (lastFrameTime > 0) ((now - lastFrameTime) / 1000f).coerceIn(0.005f, 0.05f) else 0.016f
        lastFrameTime = now
        elapsedSeconds += dt

        // 1. Smooth Audio RMS (fast attack, gentle release)
        val attackSpeed = if (targetRms > smoothedRms) 16f else 7f
        smoothedRms += (targetRms - smoothedRms) * (attackSpeed * dt).coerceAtMost(1f)
        targetRms = (targetRms - dt * 1.5f).coerceAtLeast(0f)

        val t = elapsedSeconds

        // 2. Geometry Center & Radius (Average balanced assistant size, or compact island size)
        val centerX = w / 2f
        val centerY = h / 2f
        val baseRadius = min((min(w, h) / 2f) * (if (compactMode) 0.86f else 0.52f), if (compactMode) 28f * density else 62f * density)
        val safeScale = max(0.08f, dismissScale)
        val radius = max(12f * density, baseRadius * safeScale)

        // Fluid Wave dynamics: 360° rotation + buoyant vertical float + fluid sway + volume-conserving liquid squash/stretch
        val rotationSpeed = 28f + smoothedRms * 85f // deg/sec
        rotationAngle = (rotationAngle + rotationSpeed * dt) % 360f

        // Multi-frequency buoyant floating wave motion
        val waveFloatY = (sin(t * 2.0f) * (if (compactMode) 1.2f * density else 7f * density) + cos(t * 3.4f) * (if (compactMode) 0.6f * density else 3f * density)) * (1f + smoothedRms * 0.40f)
        val waveSwayX = (sin(t * 1.35f) * (if (compactMode) 0.8f * density else 4.5f * density) + cos(t * 2.6f) * (if (compactMode) 0.4f * density else 1.5f * density)) * (1f + smoothedRms * 0.30f)

        // Volume-conserving liquid squash & stretch (incompressible fluid physics)
        val fluidDeform = sin(t * 2.8f) * 0.035f + smoothedRms * 0.055f
        val stretchX = 1f + fluidDeform
        val stretchY = 1f / (1f + (fluidDeform * 0.9f))

        val orbCenterX = centerX + waveSwayX
        val orbCenterY = centerY + waveFloatY

        val orbBmp = orbBitmap

        // 4. Real Liquid Water Sphere Geometry & Optics
        val waveDeform = sin(t * 1.8f) * (radius * 0.022f) + (smoothedRms * radius * 0.055f)
        val orbR = max(12f * density, radius + waveDeform)

        // Construct realistic organic fluid capillary surface wave contour
        circleClipPath.rewind()
        val segments = 40
        for (i in 0..segments) {
            val theta = (i.toFloat() / segments) * (2f * Math.PI.toFloat())
            val capillary1 = sin(theta * 3f - t * 3.2f) * (radius * 0.015f)
            val capillary2 = cos(theta * 5f + t * 4.4f) * (radius * 0.008f)
            val audioWave = sin(theta * 2f + t * 1.8f) * (smoothedRms * radius * 0.038f)
            val r = orbR + capillary1 + capillary2 + audioWave
            val px = r * cos(theta)
            val py = r * sin(theta)
            if (i == 0) circleClipPath.moveTo(px, py) else circleClipPath.lineTo(px, py)
        }
        circleClipPath.close()

        // Translate to animated wave center and apply squash & stretch
        canvas.save()
        canvas.translate(orbCenterX, orbCenterY)
        canvas.scale(stretchX, stretchY)

        // Clip to realistic fluid surface contour
        canvas.save()
        canvas.clipPath(circleClipPath)

        // Layer A: Deep Crystal Water Obsidian Core
        innerVoidPaint.shader = RadialGradient(
            0f, -orbR * 0.16f, orbR * 1.02f,
            intArrayOf(
                Color.argb((115 * dismissAlpha).toInt(), 3, 6, 12),
                Color.argb((175 * dismissAlpha).toInt(), 7, 17, 30),
                Color.argb((225 * dismissAlpha).toInt(), 13, 29, 50)
            ),
            floatArrayOf(0f, 0.58f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(0f, 0f, orbR * 1.05f, innerVoidPaint)

        // Layer B: Swirling Liquid Body & Photorealistic Internal Caustics (Rotates with fluid inertia)
        canvas.save()
        canvas.rotate(rotationAngle)

        if (orbBmp != null) {
            orbDstRect.set(-orbR, -orbR, orbR, orbR)
            bitmapPaint.alpha = (dismissAlpha * 255).toInt()
            canvas.drawBitmap(orbBmp, null, orbDstRect, bitmapPaint)
        }

        // Real Chromatic Caustic Fringes (Swirling within the liquid)
        // Left Caustic: Electric Sky Cyan Refraction
        cyanCausticPaint.shader = RadialGradient(
            -orbR * 0.68f, -orbR * 0.15f, orbR * 0.78f,
            intArrayOf(
                Color.argb(((220 + smoothedRms * 35) * dismissAlpha).toInt().coerceIn(0, 255), 103, 232, 249),
                Color.argb(((145 + smoothedRms * 30) * dismissAlpha).toInt().coerceIn(0, 255), 2, 132, 199),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.46f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(0f, 0f, orbR, cyanCausticPaint)

        // Right / Lower-Right Caustic: Warm Golden Amber Sunlight
        amberCausticPaint.shader = RadialGradient(
            orbR * 0.62f, orbR * 0.35f, orbR * 0.80f,
            intArrayOf(
                Color.argb(((235 + smoothedRms * 20) * dismissAlpha).toInt().coerceIn(0, 255), 251, 191, 36),
                Color.argb(((155 + smoothedRms * 25) * dismissAlpha).toInt().coerceIn(0, 255), 217, 119, 6),
                Color.argb((55 * dismissAlpha).toInt(), 146, 64, 14),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.38f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(0f, 0f, orbR, amberCausticPaint)

        // Upper Internal Meniscus / Bubble Lens
        val lensCenterX = 0f
        val lensCenterY = -orbR * 0.44f
        val lensWidth = orbR * 0.95f
        val lensHeight = orbR * 0.38f

        tempRect.set(lensCenterX - lensWidth / 2f, lensCenterY - lensHeight / 2f, lensCenterX + lensWidth / 2f, lensCenterY + lensHeight / 2f)
        lensPaint.shader = LinearGradient(
            lensCenterX, lensCenterY - lensHeight / 2f, lensCenterX, lensCenterY + lensHeight / 2f,
            intArrayOf(
                Color.argb((185 * dismissAlpha).toInt(), 255, 255, 255),
                Color.argb((95 * dismissAlpha).toInt(), 125, 211, 252),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.50f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawOval(tempRect, lensPaint)

        // Inner Dark Core Lens Trough
        tempRect.set(lensCenterX - (lensWidth * 0.78f) / 2f, lensCenterY - (lensHeight * 0.65f) / 2f + (3f * density), lensCenterX + (lensWidth * 0.78f) / 2f, lensCenterY + (lensHeight * 0.65f) / 2f + (3f * density))
        lensTroughPaint.color = Color.argb((195 * dismissAlpha).toInt(), 4, 7, 15)
        canvas.drawOval(tempRect, lensTroughPaint)

        canvas.restore() // Restore liquid rotation matrix (returns to world-oriented orb coordinate space)

        // Layer C: Physical Stationary Key Specular Glints (Anchored to external room lighting for true 3D realism)
        // Primary Top-Left Key Light Glint
        val glint1X = -orbR * 0.60f
        val glint1Y = -orbR * 0.28f
        val glint1R = orbR * 0.30f
        spec1Paint.shader = RadialGradient(
            glint1X, glint1Y, glint1R,
            intArrayOf(
                Color.argb((250 * dismissAlpha).toInt(), 255, 255, 255),
                Color.argb((145 * dismissAlpha).toInt(), 186, 230, 253),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.40f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(glint1X, glint1Y, glint1R, spec1Paint)

        // Secondary Lower-Right Warm Floor Bounce Glint
        val glint2X = orbR * 0.54f
        val glint2Y = orbR * 0.38f
        val glint2R = orbR * 0.26f
        spec2Paint.shader = RadialGradient(
            glint2X, glint2Y, glint2R,
            intArrayOf(
                Color.argb((235 * dismissAlpha).toInt(), 255, 255, 255),
                Color.argb((155 * dismissAlpha).toInt(), 253, 230, 138),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.42f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(glint2X, glint2Y, glint2R, spec2Paint)

        // Subtle Top Curvature Highlight
        val microGlintX = -orbR * 0.12f
        val microGlintY = -orbR * 0.72f
        val microGlintR = orbR * 0.16f
        spec1Paint.shader = RadialGradient(
            microGlintX, microGlintY, microGlintR,
            intArrayOf(
                Color.argb((180 * dismissAlpha).toInt(), 255, 255, 255),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(microGlintX, microGlintY, microGlintR, spec1Paint)

        canvas.restore() // Restore liquid surface clip

        // Layer D: Physical Glass Fresnel Rim with Iridescent Chromatic Dispersion
        rimPaint.strokeWidth = 2.0f * density
        rimPaint.shader = SweepGradient(
            0f, 0f,
            intArrayOf(
                Color.parseColor("#38BDF8"), // Cyan left
                Color.parseColor("#FFFFFF"), // Top specular glint
                Color.parseColor("#F59E0B"), // Amber right
                Color.parseColor("#E0F2FE"), // Bottom refraction
                Color.parseColor("#38BDF8")
            ),
            floatArrayOf(0f, 0.25f, 0.55f, 0.85f, 1f)
        )
        canvas.drawPath(circleClipPath, rimPaint)

        canvas.restore() // Restore wave position and squash/stretch matrix

        // 60 FPS smooth rendering loop
        postInvalidateOnAnimation()
    }
}
