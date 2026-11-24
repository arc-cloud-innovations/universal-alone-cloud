package com.alone.ui.visualizer

import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import kotlin.math.min

/**
 * AloneGlassmorphismDrawable — Photorealistic Glowing Frosted Liquid Glass Drawable.
 *
 * Implements the exact aesthetic from the Glassmorphism reference:
 * 1. Double-rim beveled specular glass contour with bright white top rim reflection.
 * 2. Warm radiant amber-gold liquid caustic glow illuminating the lower curvature.
 * 3. Translucent frosted obsidian glass body permitting underlying wallpaper/app visibility.
 * 4. High-precision hardware anti-aliasing with dynamic resolution scaling.
 */
class AloneGlassmorphismDrawable(
    private val density: Float,
    var cornerRadiusDp: Float = 28f,
    var strokeWidthDp: Float = 2.0f,
    var isPill: Boolean = false
) : Drawable() {

    constructor(context: Context, cornerRadiusDp: Float = 28f, strokeWidthDp: Float = 2.0f, isPill: Boolean = false) :
            this(context.resources.displayMetrics.density, cornerRadiusDp, strokeWidthDp, isPill)

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val outerRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val innerBevelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    private val bottomCausticGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val topPrismaticSheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val clipPath = Path()
    private val tempRectF = RectF()
    private val innerRectF = RectF()

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        if (bounds.width() <= 0 || bounds.height() <= 0) return

        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        val r = cornerRadiusDp * density
        val stroke = strokeWidthDp * density

        // 1. Frosted Translucent Glass Body Fill
        fillPaint.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(
                Color.argb(70, 30, 41, 59),   // Translucent obsidian glass
                Color.argb(85, 15, 23, 42),
                Color.argb(95, 10, 15, 28)
            ),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )

        // 2. Outer Specular Glass Rim (Bright white reflection at top, warm amber at bottom)
        outerRimPaint.strokeWidth = stroke
        outerRimPaint.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(
                Color.argb(250, 255, 255, 255), // Crisp top specular highlight
                Color.argb(140, 255, 255, 255), // Translucent side reflection
                Color.argb(80, 240, 245, 255),
                Color.argb(220, 251, 191, 36)   // Warm amber caustic bottom rim
            ),
            floatArrayOf(0f, 0.28f, 0.72f, 1.0f),
            Shader.TileMode.CLAMP
        )

        // 3. Inner Bevel Highlight Rim
        val bevelOffset = stroke * 1.25f
        innerBevelPaint.strokeWidth = stroke * 0.65f
        innerBevelPaint.shader = LinearGradient(
            0f, bevelOffset, 0f, h - bevelOffset,
            intArrayOf(
                Color.argb(110, 255, 255, 255),
                Color.argb(25, 255, 255, 255),
                Color.argb(140, 245, 158, 11)   // Amber reflection
            ),
            floatArrayOf(0f, 0.60f, 1.0f),
            Shader.TileMode.CLAMP
        )

        // 4. Lower Radiant Amber-Gold Caustic Glow
        val glowHeight = h * (if (isPill) 0.65f else 0.42f)
        bottomCausticGlowPaint.shader = LinearGradient(
            0f, h - glowHeight, 0f, h,
            intArrayOf(
                Color.TRANSPARENT,
                Color.argb(35, 245, 158, 11),  // Soft golden flare
                Color.argb(95, 217, 119, 6),   // Radiant amber
                Color.argb(165, 180, 83, 9)    // Rich liquid warm caustic
            ),
            floatArrayOf(0f, 0.35f, 0.75f, 1.0f),
            Shader.TileMode.CLAMP
        )

        // 5. Top Prismatic Sheen (Subtle light dispersion across top edge)
        topPrismaticSheenPaint.shader = LinearGradient(
            0f, 0f, w * 0.6f, h * 0.3f,
            intArrayOf(
                Color.argb(45, 165, 180, 252), // Soft indigo/cyan refraction
                Color.argb(20, 56, 189, 248),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.4f, 1.0f),
            Shader.TileMode.CLAMP
        )
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return

        val r = (cornerRadiusDp * density).coerceAtMost(min(b.width(), b.height()) / 2f)
        val stroke = strokeWidthDp * density
        val halfStroke = stroke / 2f

        tempRectF.set(
            b.left + halfStroke,
            b.top + halfStroke,
            b.right - halfStroke,
            b.bottom - halfStroke
        )

        // Clip container path to prevent glow bleeding outside glass boundary
        clipPath.reset()
        clipPath.addRoundRect(tempRectF, r, r, Path.Direction.CW)

        canvas.save()
        canvas.clipPath(clipPath)

        // 1. Draw Frosted Glass Fill
        canvas.drawRoundRect(tempRectF, r, r, fillPaint)

        // 2. Draw Bottom Radiant Amber-Gold Caustic Glow
        canvas.drawRect(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat(), bottomCausticGlowPaint)

        // 3. Draw Top Prismatic Light Sheen
        canvas.drawRect(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat(), topPrismaticSheenPaint)

        // 4. Draw Inner Bevel Rim
        val bevelOffset = stroke * 1.25f
        val innerR = (r - bevelOffset).coerceAtLeast(4f)
        innerRectF.set(
            tempRectF.left + bevelOffset,
            tempRectF.top + bevelOffset,
            tempRectF.right - bevelOffset,
            tempRectF.bottom - bevelOffset
        )
        canvas.drawRoundRect(innerRectF, innerR, innerR, innerBevelPaint)

        canvas.restore()

        // 5. Draw Outer Specular Beveled Glass Contour Rim
        canvas.drawRoundRect(tempRectF, r, r, outerRimPaint)
    }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = (alpha * 0.35f).toInt()
        outerRimPaint.alpha = alpha
        innerBevelPaint.alpha = (alpha * 0.7f).toInt()
        bottomCausticGlowPaint.alpha = alpha
        topPrismaticSheenPaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        outerRimPaint.colorFilter = colorFilter
        bottomCausticGlowPaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

