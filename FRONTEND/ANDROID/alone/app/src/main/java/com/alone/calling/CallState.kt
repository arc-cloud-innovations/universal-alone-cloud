package com.alone.calling

/**
 * Android call lifecycle state machine for ALONE.
 * Strictly separates DIALING, RINGING, CONNECTING, ACTIVE, and DISCONNECTED.
 */
enum class CallState {
    IDLE,
    RESOLVING_CONTACT,
    PREPARING_CALL,
    DIALING,
    RINGING,
    CONNECTING,
    ACTIVE,
    HOLDING,
    DISCONNECTING,
    DISCONNECTED,
    FAILED,
    UNKNOWN
}
