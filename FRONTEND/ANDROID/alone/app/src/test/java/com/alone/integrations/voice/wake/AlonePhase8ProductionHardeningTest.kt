package com.alone.integrations.voice.wake

import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.FileOutputStream

class AlonePhase8ProductionHardeningTest {

    private lateinit var controller: AloneWakeController
    private lateinit var privacyManager: AloneWakePrivacyManager
    private lateinit var recoveryManager: AloneWakeRecoveryManager
    private lateinit var modelUpdateManager: AloneModelUpdateManager

    private val tempDir = File(System.getProperty("java.io.tmpdir"), "alone_test_" + System.currentTimeMillis()).apply {
        mkdirs()
    }

    @Before
    fun setup() {
        controller = AloneWakeController(context = null)
        privacyManager = AloneWakePrivacyManager(null)
        recoveryManager = AloneWakeRecoveryManager(null, controller, maxRetryAttempts = 2)
        modelUpdateManager = object : AloneModelUpdateManager(null) {
            // Test override
        }
    }

    // 1. Privacy Controls: Default values and toggles
    @Test
    fun testPrivacyControlsAndDefaults() {
        val state = privacyManager.privacyState.value
        assertTrue(state.isWakeEnabled)
        assertTrue(state.isSoftwareDetectionEnabled)
        assertTrue(state.isHardwareDetectionEnabled)
        // Privacy mandate: raw audio recording must be FALSE by default
        assertFalse(state.isRawAudioRecordingAllowed)

        privacyManager.setWakeEnabled(false)
        assertFalse(privacyManager.privacyState.value.isWakeEnabled)
    }

    // 2. Diagnostics: State and Health updates
    @Test
    fun testDiagnosticsHealthUpdates() {
        AloneWakeDiagnosticsManager.updateState(
            state = AloneWakeState.SOFTWARE_STANDBY,
            activePath = "SOFTWARE_NEURAL",
            isModelReady = true,
            isDspAvailable = false,
            isPermGranted = true
        )

        val snap = AloneWakeDiagnosticsManager.snapshot.value
        assertEquals(AloneWakeState.SOFTWARE_STANDBY, snap.currentState)
        assertEquals(AloneWakeDiagnosticsManager.HealthStatus.SOFTWARE_ACTIVE, snap.healthStatus)
        assertEquals("SOFTWARE_NEURAL", snap.activeDetectionPath)
        assertTrue(snap.isModelReady)

        AloneWakeDiagnosticsManager.recordInferenceLatency(1.2)
        assertEquals(1.2, AloneWakeDiagnosticsManager.snapshot.value.lastInferenceLatencyMs, 0.01)
    }

    // 3. Model Update: SHA-256 verification and checksum integrity
    @Test
    fun testModelChecksumAndRollback() {
        val testFile = File(tempDir, "sample_model.bin")
        val content = "ALONE_KWS_MODEL_TEST_CONTENT".toByteArray()
        FileOutputStream(testFile).use { it.write(content) }

        val checksum = modelUpdateManager.computeSHA256(testFile)
        assertNotNull(checksum)
        assertEquals(64, checksum.length) // SHA-256 hex length

        // Tamper test
        val tamperedFile = File(tempDir, "tampered_model.bin")
        FileOutputStream(tamperedFile).use { it.write("TAMPERED_CONTENT".toByteArray()) }
        val tamperedChecksum = modelUpdateManager.computeSHA256(tamperedFile)
        assertNotEquals(checksum, tamperedChecksum)
    }

    // 4. Recovery: Unrecoverable errors disable controller safely
    @Test
    fun testRecoveryUnrecoverableErrors() {
        controller.enable()
        val permError = AloneWakeError.PermissionDenied()
        val recovered = recoveryManager.handleFailure(permError)
        assertFalse(recovered)
        assertEquals(AloneWakeState.DISABLED, controller.currentState)
    }

    // 5. Battery/Resource Monitor: Latency and duration tracking
    @Test
    fun testBatteryResourceMetrics() {
        AloneBatteryResourceMonitor.onMicrophoneCaptureStarted()
        Thread.sleep(50)
        AloneBatteryResourceMonitor.onMicrophoneCaptureStopped()
        AloneBatteryResourceMonitor.recordInferenceExecution(1.1)

        val metrics = AloneBatteryResourceMonitor.getMetrics()
        assertTrue(metrics.totalCaptureDurationMs >= 40)
        assertTrue(metrics.totalInferences >= 1)
    }
}
