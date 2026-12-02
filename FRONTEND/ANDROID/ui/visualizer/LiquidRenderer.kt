package com.alone.ui.visualizer

import android.content.Context
import android.graphics.*
import androidx.core.content.ContextCompat
import com.alone.R
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * LiquidRenderer — High-performance Canvas renderer for transparent liquid glass and fluid physics.
 * Supports GPU AGSL ray-marching via LiquidOrbShader on Android 13+ with high-fidelity procedural fallback.
 */
class LiquidRenderer(private val context: Context) {

    val shaderRuntime = LiquidOrbShader()

    // Bitmaps extracted from reference direction
    private val ballBitmap: Bitmap? by lazy { loadBitmap(R.drawable.alone_water_orb_exact) }
    private val stretchBitmap: Bitmap? by lazy { loadBitmap(R.drawable.alone_water_stretch_exact) }
    private val splashBitmap: Bitmap? by lazy { loadBitmap(R.drawable.alone_water_splash_exact) }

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

    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val tempRect = RectF()

    /**
     * Draws tiny liquid point at screen center (WAKE_DETECTED).
     */
    fun drawLiquidPoint(canvas: Canvas, x: Float, y: Float, radius: Float, alpha: Float) {
        if (alpha <= 0.01f) return
        val a = (alpha * 255).toInt().coerceIn(0, 255)
        glowPaint.shader = RadialGradient(
            x, y, radius * 2.2f,
            intArrayOf(Color.argb(a, 255, 255, 255), Color.argb((a * 0.7f).toInt(), 103, 232, 249), Color.TRANSPARENT),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(x, y, radius * 2.2f, glowPaint)

        highlightPaint.color = Color.WHITE
        highlightPaint.alpha = a
        canvas.drawCircle(x, y, radius, highlightPaint)
    }

    /**
     * Draws small transparent liquid droplet during DROPLET or FALLING.
     */
    fun drawDroplet(canvas: Canvas, x: Float, y: Float, radius: Float, stretchY: Float, alpha: Float) {
        if (alpha <= 0.01f) return
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(1.0f / sqrt(stretchY.coerceAtLeast(0.5f)), stretchY)

        val bmp = ballBitmap
        if (bmp != null) {
            tempRect.set(-radius, -radius, radius, radius)
            bitmapPaint.alpha = (alpha * 255).toInt().coerceIn(0, 255)
            canvas.drawBitmap(bmp, null, tempRect, bitmapPaint)
        } else {
            glassPaint.shader = RadialGradient(
                -radius * 0.3f, -radius * 0.3f, radius * 1.1f,
                intArrayOf(Color.WHITE, Color.parseColor("#38BDF8"), Color.parseColor("#0F172A")),
                floatArrayOf(0f, 0.65f, 1.0f),
                Shader.TileMode.CLAMP
            )
            glassPaint.alpha = (alpha * 255).toInt().coerceIn(0, 255)
            canvas.drawCircle(0f, 0f, radius, glassPaint)
        }

        canvas.restore()
    }

    /**
     * Draws vertical liquid column stretching upward from bottom pool (RISING).
     */
    fun drawLiquidColumn(canvas: Canvas, centerX: Float, floorY: Float, width: Float, alpha: Float) {
        if (alpha <= 0.01f) return
        val bmp = stretchBitmap ?: return
        val height = width * (bmp.height.toFloat() / bmp.width.toFloat())
        tempRect.set(
            centerX - (width / 2f),
            floorY - height + (18f * context.resources.displayMetrics.density),
            centerX + (width / 2f),
            floorY + (18f * context.resources.displayMetrics.density)
        )
        bitmapPaint.alpha = (alpha * 255).toInt().coerceIn(0, 255)
        canvas.drawBitmap(bmp, null, tempRect, bitmapPaint)
    }

    /**
     * Draws crown splash blast at bottom water pool (IMPACT).
     */
    fun drawCrownSplash(canvas: Canvas, centerX: Float, floorY: Float, width: Float, alpha: Float) {
        if (alpha <= 0.01f) return
        val bmp = splashBitmap ?: return
        val height = width * (bmp.height.toFloat() / bmp.width.toFloat())
        tempRect.set(
            centerX - (width / 2f),
            floorY - height + (20f * context.resources.displayMetrics.density),
            centerX + (width / 2f),
            floorY + (20f * context.resources.displayMetrics.density)
        )
        bitmapPaint.alpha = (alpha * 255).toInt().coerceIn(0, 255)
        canvas.drawBitmap(bmp, null, tempRect, bitmapPaint)
    }

    /**
     * Draws the main ALONE Liquid Intelligence Orb.
     * Uses GPU ray-marched shader when available, or procedural Fresnel glass fallback.
     */
    fun drawOrb(
        canvas: Canvas,
        x: Float,
        y: Float,
        baseRadius: Float,
        scaleX: Float,
        scaleY: Float,
        alpha: Float,
        internalRotation: Float,
        audioAmp: Float,
        state: LiquidState,
        timeSeconds: Float,
        dismissT: Float = 0f
    ) {
        if (alpha <= 0.01f) return

        // 1. GPU Ray-marched SDF Shader on supported devices (Android 13+)
        if (shaderRuntime.isGpuShaderActive()) {
            val size = baseRadius * 2.5f
            tempRect.set(x - size / 2f, y - size / 2f, x + size / 2f, y + size / 2f)
            shaderRuntime.drawGpuOrb(canvas, tempRect, timeSeconds, audioAmp, state.shaderIndex, dismissT)
            return
        }

        // 2. High-Fidelity Physics & Fresnel Fallback (matches shader palette & lighting)
        val glowIntensity = (audioAmp * 1.2f).coerceIn(0f, 1f)
        val auraRadius = baseRadius * (1.25f + glowIntensity * 0.35f)
        val cyanGlow = Color.argb(((55 + glowIntensity * 110) * alpha).toInt().coerceAtMost(210), 64, 140, 242)
        val amberGlow = Color.argb(((30 + glowIntensity * 65) * alpha).toInt().coerceAtMost(140), 191, 235, 255)
        glowPaint.shader = RadialGradient(
            x, y, auraRadius,
            intArrayOf(cyanGlow, amberGlow, Color.TRANSPARENT),
            floatArrayOf(0.40f, 0.78f, 1.0f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(x, y, auraRadius, glowPaint)

        // Fluid scale transformation
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(scaleX, scaleY)

        val bmp = ballBitmap
        if (bmp != null) {
            tempRect.set(-baseRadius, -baseRadius, baseRadius, baseRadius)
            bitmapPaint.alpha = (alpha * 255).toInt().coerceIn(0, 255)
            canvas.drawBitmap(bmp, null, tempRect, bitmapPaint)
        } else {
            // Procedural transparent glass liquid fallback matching shader palette
            val glassShader = RadialGradient(
                -baseRadius * 0.28f, -baseRadius * 0.32f, baseRadius * 1.15f,
                intArrayOf(Color.WHITE, Color.parseColor("#408CF2"), Color.parseColor("#0D3373")),
                floatArrayOf(0f, 0.65f, 1.0f),
                Shader.TileMode.CLAMP
            )
            glassPaint.shader = glassShader
            glassPaint.alpha = (alpha * 255).toInt().coerceIn(0, 255)
            canvas.drawCircle(0f, 0f, baseRadius, glassPaint)
        }

        // Thinking State: Subtle internal liquid rotation
        if (state == LiquidState.THINKING) {
            val rotRadius = baseRadius * 0.75f
            val lightX = cos(internalRotation) * (baseRadius * 0.22f)
            val lightY = sin(internalRotation) * (baseRadius * 0.22f)
            val thinkShader = RadialGradient(
                lightX, lightY, rotRadius,
                intArrayOf(Color.argb(80, 103, 232, 249), Color.argb(30, 64, 140, 242), Color.TRANSPARENT),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
            highlightPaint.shader = thinkShader
            canvas.drawCircle(0f, 0f, baseRadius * 0.90f, highlightPaint)
        }

        canvas.restore()
    }
}
