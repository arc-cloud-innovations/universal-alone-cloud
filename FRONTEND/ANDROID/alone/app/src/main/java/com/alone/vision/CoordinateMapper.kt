package com.alone.vision

import android.graphics.Point
import android.graphics.Rect

/**
 * Handles device-level coordinate mapping and boundary clamping (Section 14).
 */
class CoordinateMapper(
    private val screenWidth: Int = 1080,
    private val screenHeight: Int = 2400
) {
    fun getElementCenter(element: UIElement): Point {
        val cx = element.centerX.coerceIn(0, screenWidth - 1)
        val cy = element.centerY.coerceIn(0, screenHeight - 1)
        return Point(cx, cy)
    }

    fun isPointWithinBounds(x: Int, y: Int, bounds: Rect): Boolean {
        return bounds.contains(x, y)
    }
}
