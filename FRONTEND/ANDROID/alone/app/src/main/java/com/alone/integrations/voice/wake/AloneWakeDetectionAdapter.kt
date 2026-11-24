package com.alone.integrations.voice.wake

/**
 * Pluggable interface for keyword spotters and test adapters.
 * Phase 2 uses test/mock adapters; Phase 3 will plug in the trained ALONE keyword detector.
 */
interface AloneWakeDetectionAdapter {
    fun setListener(listener: (AloneWakeActivation) -> Unit)
    fun startMonitoring(): Boolean
    fun pauseMonitoring()
    fun resumeMonitoring()
    fun stopMonitoring()
    fun isMonitoring(): Boolean
    fun isHardwareSupported(): Boolean
}

/**
 * Standard test adapter for Phase 2 validation and automated regression testing.
 */
class TestWakeDetectionAdapter(
    var hardwareSupported: Boolean = false
) : AloneWakeDetectionAdapter {

    private var listener: ((AloneWakeActivation) -> Unit)? = null
    private var monitoring = false

    override fun setListener(listener: (AloneWakeActivation) -> Unit) {
        this.listener = listener
    }

    override fun startMonitoring(): Boolean {
        monitoring = true
        return true
    }

    override fun pauseMonitoring() {
        monitoring = false
    }

    override fun resumeMonitoring() {
        monitoring = true
    }

    override fun stopMonitoring() {
        monitoring = false
    }

    override fun isMonitoring(): Boolean = monitoring

    override fun isHardwareSupported(): Boolean = hardwareSupported

    fun emitTestActivation(
        keyword: String = "ALONE",
        source: WakeSource = WakeSource.TEST,
        confidence: Float? = 0.95f
    ) {
        val event = AloneWakeActivation(
            eventId = "test-" + System.currentTimeMillis(),
            detectedAtMillis = System.currentTimeMillis(),
            source = source,
            keyword = keyword,
            confidence = confidence
        )
        listener?.invoke(event)
    }
}
