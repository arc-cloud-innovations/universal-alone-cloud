package com.alone.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.sin

/**
 * Renders the glowing colorful border aura around the edges of the screen.
 * Displays vibrant Gemini / Google Assistant gradient colors directly on the screen borders
 * without any frames, boxes, or buttons.
 */
class GeminiBorderGlowView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 24f // Border thickness in pixels (~8dp)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val blurPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 48f // Soft ambient outer glow spread
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val cornerRadius = 90f // Smooth device corner rounding (~32dp)
    private val roundRect = RectF()

    private var sweepAngleOffset = 0f
    private var pulseAlpha = 1.0f
    private var rotationAnimator: ValueAnimator? = null
    private var pulseAnimator: ValueAnimator? = null

    // Gemini colors: Cyan, Blue, Violet, Magenta, Pink, Yellow, Green
    private val geminiColors = intArrayOf(
        Color.parseColor("#00E5FF"), // Cyan
        Color.parseColor("#4285F4"), // Google Blue
        Color.parseColor("#9C27B0"), // Purple
        Color.parseColor("#E91E63"), // Magenta/Pink
        Color.parseColor("#FBBC05"), // Yellow
        Color.parseColor("#34A853"), // Green
        Color.parseColor("#00E5FF")  // Loop to Cyan
    )

    private val colorPositions = floatArrayOf(
        0.0f, 0.16f, 0.33f, 0.50f, 0.68f, 0.84f, 1.0f
    )

    init {
        startAnimation()
    }

    private fun startAnimation() {
        // Continuous smooth rotation around the border
        rotationAnimator = ValueAnimator.ofFloat(0f, 360f).apply {
            duration = 3500L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { animator ->
                sweepAngleOffset = animator.animatedValue as Float
                updateShader()
                invalidate()
            }
            start()
        }

        // Gentle breathing pulse
        pulseAnimator = ValueAnimator.ofFloat(0.75f, 1.0f).apply {
            duration = 1200L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            addUpdateListener { animator ->
                pulseAlpha = animator.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private val borderPath = Path()
    private val pathMeasure = PathMeasure()
    private val posArray = FloatArray(2)
    private val tanArray = FloatArray(2)

    private val dotBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }

    private val dotGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#38BDF8") // Luminous cyan glow
    }

    private var dotPhaseOffset = 0f

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val inset = borderPaint.strokeWidth / 2f + 2f
        roundRect.set(inset, inset, w.toFloat() - inset, h.toFloat() - inset)

        borderPath.reset()
        borderPath.addRoundRect(roundRect, cornerRadius, cornerRadius, Path.Direction.CW)
        pathMeasure.setPath(borderPath, true)

        updateShader()
    }

    private fun updateShader() {
        if (width <= 0 || height <= 0) return

        val cx = width / 2f
        val cy = height / 2f

        val sweepGradient = SweepGradient(cx, cy, geminiColors, colorPositions)
        val matrix = Matrix().apply {
            setRotate(sweepAngleOffset, cx, cy)
        }
        sweepGradient.setLocalMatrix(matrix)

        borderPaint.shader = sweepGradient
        blurPaint.shader = sweepGradient
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return

        // 1. Draw soft diffuse inner glow
        blurPaint.alpha = (pulseAlpha * 70).toInt()
        canvas.drawRoundRect(roundRect, cornerRadius, cornerRadius, blurPaint)

        // 2. Draw continuous luminous border stroke
        borderPaint.alpha = (pulseAlpha * 180).toInt()
        canvas.drawRoundRect(roundRect, cornerRadius, cornerRadius, borderPaint)

        // 3. Draw Dot UI Style along the borders ("at boards")
        drawBorderDots(canvas)
    }

    private fun drawBorderDots(canvas: Canvas) {
        val totalLength = pathMeasure.length
        if (totalLength <= 0) return

        val dotSpacing = 32f // Pixels between dots (~10-12dp)
        val dotCount = (totalLength / dotSpacing).toInt()
        dotPhaseOffset = (sweepAngleOffset / 360f) * totalLength // Glides synchronously with gradient

        for (i in 0 until dotCount) {
            val distance = (i * dotSpacing + dotPhaseOffset) % totalLength
            if (distance < 0) continue

            pathMeasure.getPosTan(distance, posArray, tanArray)
            val px = posArray[0]
            val py = posArray[1]

            // Dynamic pulse wave for each dot along perimeter
            val wave = ((sin((distance / totalLength) * 12.56f - sweepAngleOffset * 0.05f) + 1f) * 0.5f)
            val radius = 2.0f + (wave * 1.8f) // Dots expand from 2.0px to 3.8px
            val alpha = (pulseAlpha * (140 + (wave * 115))).toInt().coerceIn(60, 255)

            // Outer soft glow for luminous dots
            if (wave > 0.6f) {
                dotGlowPaint.alpha = ((wave - 0.6f) * 200).toInt()
                canvas.drawCircle(px, py, radius * 2.2f, dotGlowPaint)
            }

            dotBorderPaint.alpha = alpha
            canvas.drawCircle(px, py, radius, dotBorderPaint)
        }
    }

    fun setGlowing(active: Boolean) {
        if (active) {
            pulseAnimator?.duration = 700L
        } else {
            pulseAnimator?.duration = 1800L
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        rotationAnimator?.cancel()
        pulseAnimator?.cancel()
    }
}
