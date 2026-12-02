package com.alone.ui.visualizer

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF

/**
 * RippleRenderer — Renders 3D perspective water ripples on the floor plane.
 */
class RippleRenderer {

    class Ripple(
        var radius: Float,
        val maxRadius: Float,
        var alpha: Float,
        val color: Int,
        val strokeWidth: Float,
        val speed: Float,
        val fadeSpeed: Float = 0.94f
    )

    private val ripples = mutableListOf<Ripple>()
    private val tempOval = RectF()

    fun triggerSplashBlast(centerX: Float, centerY: Float, baseRadius: Float, maxR: Float, density: Float, isSlowMo: Boolean = true) {
        val speedFactor = if (isSlowMo) 0.6f else 1.0f
        ripples.add(
            Ripple(
                radius = baseRadius * 0.35f,
                maxRadius = maxR * 0.70f,
                alpha = 0.95f,
                color = Color.parseColor("#67E8F9"),
                strokeWidth = 3.8f * density,
                speed = 3.6f * speedFactor,
                fadeSpeed = if (isSlowMo) 0.96f else 0.92f
            )
        )
        ripples.add(
            Ripple(
                radius = baseRadius * 0.25f,
                maxRadius = maxR * 0.90f,
                alpha = 0.88f,
                color = Color.parseColor("#F59E0B"),
                strokeWidth = 2.8f * density,
                speed = 3.0f * speedFactor,
                fadeSpeed = if (isSlowMo) 0.96f else 0.92f
            )
        )
        ripples.add(
            Ripple(
                radius = baseRadius * 0.15f,
                maxRadius = maxR,
                alpha = 0.78f,
                color = Color.parseColor("#38BDF8"),
                strokeWidth = 2.0f * density,
                speed = 2.4f * speedFactor,
                fadeSpeed = if (isSlowMo) 0.96f else 0.92f
            )
        )
    }

    fun triggerVoiceRipple(centerX: Float, centerY: Float, baseRadius: Float, maxR: Float, density: Float, strength: Float) {
        val norm = strength.coerceIn(0.2f, 1f)
        ripples.add(
            Ripple(
                radius = baseRadius * 0.32f,
                maxRadius = maxR * (0.28f + norm * 0.25f),
                alpha = 0.65f * norm,
                color = Color.parseColor("#60A5FA"),
                strokeWidth = 2.2f * density,
                speed = 2.0f + norm * 1.8f,
                fadeSpeed = 0.93f
            )
        )
    }

    fun triggerDismissRipple(centerX: Float, centerY: Float, baseRadius: Float, maxR: Float, density: Float) {
        ripples.add(
            Ripple(
                radius = baseRadius * 0.2f,
                maxRadius = maxR * 0.45f,
                alpha = 0.75f,
                color = Color.parseColor("#38BDF8"),
                strokeWidth = 2.0f * density,
                speed = 1.8f,
                fadeSpeed = 0.94f
            )
        )
    }

    fun update() {
        if (ripples.isEmpty()) return
        val iterator = ripples.iterator()
        while (iterator.hasNext()) {
            val r = iterator.next()
            r.radius += (r.maxRadius - r.radius) * 0.08f + r.speed
            r.alpha *= r.fadeSpeed
            if (r.alpha <= 0.02f || r.radius >= r.maxRadius) {
                iterator.remove()
            }
        }
    }

    fun draw(canvas: Canvas, centerX: Float, centerY: Float, paint: Paint) {
        if (ripples.isEmpty()) return
        for (r in ripples) {
            paint.color = r.color
            paint.alpha = (r.alpha * 255).toInt().coerceIn(0, 255)
            paint.strokeWidth = r.strokeWidth * r.alpha
            tempOval.set(
                centerX - r.radius,
                centerY - (r.radius * 0.32f),
                centerX + r.radius,
                centerY + (r.radius * 0.32f)
            )
            canvas.drawOval(tempOval, paint)
        }
    }

    fun clear() {
        ripples.clear()
    }
}
