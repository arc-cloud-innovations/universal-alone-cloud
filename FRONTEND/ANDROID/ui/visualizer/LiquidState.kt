package com.alone.ui.visualizer

/**
 * ALONE Liquid Intelligence visualizer state machine states.
 */
enum class LiquidState {
    ALONE_IDLE,
    WAKE_DETECTED,
    EMERGING,
    DROPLET,
    FALLING,
    IMPACT,
    RISING,
    FORMING,
    LISTENING,
    THINKING,
    RESPONDING,
    DISMISSING;

    val shaderIndex: Float
        get() = when (this) {
            ALONE_IDLE -> 0.0f
            WAKE_DETECTED -> 1.0f
            EMERGING, DROPLET, FALLING -> 2.0f
            IMPACT -> 3.0f
            RISING, FORMING -> 4.0f
            LISTENING -> 5.0f
            THINKING -> 6.0f
            RESPONDING -> 7.0f
            DISMISSING -> 8.0f
        }
}
