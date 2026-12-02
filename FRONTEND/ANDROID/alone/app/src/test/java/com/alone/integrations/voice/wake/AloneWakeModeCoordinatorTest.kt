package com.alone.integrations.voice.wake

import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class AloneWakeModeCoordinatorTest {

    private lateinit var softwareAdapter: TestWakeDetectionAdapter
    private lateinit var hardwareAdapter: TestWakeDetectionAdapter
    private lateinit var coordinator: AloneWakeModeCoordinator
    private var activatedEvent: AloneWakeActivation? = null

    @Before
    fun setup() {
        activatedEvent = null
        softwareAdapter = TestWakeDetectionAdapter(hardwareSupported = false)
        hardwareAdapter = TestWakeDetectionAdapter(hardwareSupported = false)
        coordinator = AloneWakeModeCoordinator(
            context = null,
            softwareAdapter = softwareAdapter,
            hardwareAdapter = hardwareAdapter
        )
        coordinator.setListener { activation ->
            activatedEvent = activation
        }
    }

    @Test
    fun testFallbackToSoftwareWhenHardwareUnavailable() {
        hardwareAdapter.hardwareSupported = false
        val started = coordinator.startMonitoring()
        assertTrue(started)
        assertEquals(AloneWakeModeCoordinator.DetectionPath.SOFTWARE_NEURAL, coordinator.activePath)
        assertTrue(softwareAdapter.isMonitoring())
        assertFalse(hardwareAdapter.isMonitoring())
    }

    @Test
    fun testPrioritizesHardwareWhenHardwareAvailable() {
        hardwareAdapter.hardwareSupported = true
        val started = coordinator.startMonitoring()
        assertTrue(started)
        assertEquals(AloneWakeModeCoordinator.DetectionPath.HARDWARE_DSP, coordinator.activePath)
        assertTrue(hardwareAdapter.isMonitoring())
        assertFalse(softwareAdapter.isMonitoring())
    }

    @Test
    fun testUnifiedActivationFromHardwarePausesMonitoring() {
        hardwareAdapter.hardwareSupported = true
        coordinator.startMonitoring()
        assertEquals(AloneWakeModeCoordinator.DetectionPath.HARDWARE_DSP, coordinator.activePath)

        hardwareAdapter.emitTestActivation(keyword = "ALONE", source = WakeSource.HARDWARE_HOTWORD)
        assertNotNull(activatedEvent)
        assertEquals("ALONE", activatedEvent?.keyword)
        assertEquals(WakeSource.HARDWARE_HOTWORD, activatedEvent?.source)

        // Must pause monitoring on activation to yield microphone
        assertFalse(coordinator.isMonitoring())
        assertFalse(hardwareAdapter.isMonitoring())
        assertFalse(softwareAdapter.isMonitoring())
    }

    @Test
    fun testUnifiedActivationFromSoftwarePausesMonitoring() {
        hardwareAdapter.hardwareSupported = false
        coordinator.startMonitoring()
        assertEquals(AloneWakeModeCoordinator.DetectionPath.SOFTWARE_NEURAL, coordinator.activePath)

        softwareAdapter.emitTestActivation(keyword = "ALONE", source = WakeSource.LOCAL_KEYWORD_SPOTTER)
        assertNotNull(activatedEvent)
        assertEquals("ALONE", activatedEvent?.keyword)
        assertEquals(WakeSource.LOCAL_KEYWORD_SPOTTER, activatedEvent?.source)

        assertFalse(coordinator.isMonitoring())
        assertFalse(softwareAdapter.isMonitoring())
    }
}
