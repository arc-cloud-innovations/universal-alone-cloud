package com.alone.ui.visualizer

import android.graphics.*

/**
 * ReflectionRenderer — Renders the ambient luminous floor reflection pool beneath the orb.
 */
class ReflectionRenderer {

    private val floorPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val proceduralGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tempRect = RectF()

    fun draw(
        canvas: Canvas,
        floorBmp: Bitmap?,
        centerX: Float,
        floorY: Float,
        baseRadius: Float,
        glowIntensity: Float,
        density: Float
    ) {
        val glowW = baseRadius * 2.2f
        val glowH = if (floorBmp != null) {
            glowW * (floorBmp.height.toFloat() / floorBmp.width.toFloat())
        } else {
            glowW * 0.45f
        }

        tempRect.set(
            centerX - (glowW / 2f),
            floorY - (glowH * 0.60f),
            centerX + (glowW / 2f),
            floorY + (glowH * 0.40f)
        )

        val alphaVal = (170 + glowIntensity * 85).toInt().coerceIn(0, 255)

        if (floorBmp != null) {
            floorPaint.alpha = alphaVal
            canvas.drawBitmap(floorBmp, null, tempRect, floorPaint)
        } else {
            // High-fidelity procedural fallback
            val shader = RadialGradient(
                centerX, floorY, glowW / 2f,
                intArrayOf(
                    Color.argb((70 + glowIntensity * 90).toInt().coerceAtMost(180), 245, 158, 11),
                    Color.argb((45 + glowIntensity * 70).toInt().coerceAtMost(140), 56, 189, 248),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.55f, 1.0f),
                Shader.TileMode.CLAMP
            )
            proceduralGlowPaint.shader = shader
            canvas.save()
            canvas.translate(centerX, floorY)
            canvas.scale(1.0f, 0.32f)
            canvas.drawCircle(0f, 0f, glowW / 2f, proceduralGlowPaint)
            canvas.restore()
        }
    }
}
