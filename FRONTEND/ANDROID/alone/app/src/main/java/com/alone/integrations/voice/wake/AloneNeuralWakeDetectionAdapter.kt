package com.alone.integrations.voice.wake

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Production implementation of AloneWakeDetectionAdapter powered by AloneNeuralKeywordSpotter.
 * Runs audio monitoring continuously on a low-priority background thread, processes 1-second rolling audio
 * buffers locally using ONNX, and emits standardized AloneWakeActivation events without leaking audio.
 */
class AloneNeuralWakeDetectionAdapter(
    private val context: Context,
    private val spotter: AloneNeuralKeywordSpotter = AloneNeuralKeywordSpotter(context)
) : AloneWakeDetectionAdapter {

    companion object {
        private const val TAG = "AloneNeuralWakeAdapter"
        private const val SAMPLE_RATE = 16000
        private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        private const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
        private const val BUFFER_SIZE_SAMPLES = 16000 // 1.0 second rolling window
        private const val VAD_MIN_ENERGY_RMS = 45.0 // Energy threshold to gate inference (drops idle CPU to ~0%)
    }

    private var listener: ((AloneWakeActivation) -> Unit)? = null
    private val isMonitoringActive = AtomicBoolean(false)
    private var recordingThread: Thread? = null
    private var audioRecord: AudioRecord? = null

    override fun setListener(listener: (AloneWakeActivation) -> Unit) {
        this.listener = listener
    }

    @SuppressLint("MissingPermission")
    @Synchronized
    override fun startMonitoring(): Boolean {
        if (isMonitoringActive.get()) return true

        val minBufSize = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
        if (minBufSize <= 0) {
            Log.w(TAG, "AudioRecord minBufferSize invalid: $minBufSize")
            return false
        }

        try {
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                CHANNEL_CONFIG,
                AUDIO_FORMAT,
                maxOf(minBufSize, BUFFER_SIZE_SAMPLES * 2)
            )

            if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                Log.w(TAG, "AudioRecord initialization failed")
                audioRecord?.release()
                audioRecord = null
                return false
            }

            audioRecord?.startRecording()
            isMonitoringActive.set(true)

            recordingThread = Thread({
                runAudioInferenceLoop()
            }, "AloneWake-InferenceThread").apply {
                priority = Thread.MIN_PRIORITY
                start()
            }

            Log.i(TAG, "Neural wake detection monitoring started.")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start wake audio monitoring", e)
            audioRecord?.release()
            audioRecord = null
            isMonitoringActive.set(false)
            return false
        }
    }

    private fun runAudioInferenceLoop() {
        val readBuffer = ShortArray(1600) // 100ms chunk
        val rollingBuffer = FloatArray(BUFFER_SIZE_SAMPLES)
        var writeIndex = 0

        while (isMonitoringActive.get()) {
            val record = audioRecord ?: break
            val readCount = record.read(readBuffer, 0, readBuffer.size)
            if (readCount > 0) {
                // Calculate RMS energy of current chunk to gate neural processing
                var sumSquares = 0.0
                for (i in 0 until readCount) {
                    val s = readBuffer[i].toDouble()
                    sumSquares += s * s
                }
                val rms = Math.sqrt(sumSquares / readCount)

                // Append normalized float samples to rolling 1-second circular buffer
                for (i in 0 until readCount) {
                    rollingBuffer[writeIndex] = readBuffer[i] / 32768.0f
                    writeIndex = (writeIndex + 1) % BUFFER_SIZE_SAMPLES
                }

                // Check inference cadence every ~200ms
                if (writeIndex % 3200 == 0) {
                    // Stage 1: Ultra-lightweight Energy VAD Gate
                    // If audio is below ambient speech threshold, completely skip mel-feature extraction & ONNX inference
                    if (rms < VAD_MIN_ENERGY_RMS) {
                        continue
                    }

                    // Stage 2: Execute quantized local Neural Keyword Spotter
                    val linearAudio = FloatArray(BUFFER_SIZE_SAMPLES)
                    for (i in 0 until BUFFER_SIZE_SAMPLES) {
                        linearAudio[i] = rollingBuffer[(writeIndex + i) % BUFFER_SIZE_SAMPLES]
                    }

                    val result = spotter.processAudio(linearAudio)
                    if (result.isDetected) {
                        Log.i(TAG, "Wake keyword confirmed: ${result.targetKeyword} (confidence=${result.confidence})")
                        val activation = AloneWakeActivation(
                            eventId = "wake-neural-" + SystemClock.elapsedRealtime(),
                            detectedAtMillis = System.currentTimeMillis(),
                            source = WakeSource.LOCAL_KEYWORD_SPOTTER,
                            keyword = result.targetKeyword,
                            confidence = result.confidence,
                            modelVersion = result.modelVersion
                        )
                        listener?.invoke(activation)
                    }
                }
            }
        }
    }

    @Synchronized
    override fun pauseMonitoring() {
        if (!isMonitoringActive.get()) return
        isMonitoringActive.set(false)
        try {
            audioRecord?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping audioRecord: ${e.message}")
        }
    }

    @Synchronized
    override fun resumeMonitoring() {
        if (isMonitoringActive.get()) return
        startMonitoring()
    }

    @Synchronized
    override fun stopMonitoring() {
        isMonitoringActive.set(false)
        try {
            recordingThread?.interrupt()
            recordingThread = null
            audioRecord?.stop()
            audioRecord?.release()
            audioRecord = null
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping audio monitoring: ${e.message}")
        }
    }

    override fun isMonitoring(): Boolean = isMonitoringActive.get()

    override fun isHardwareSupported(): Boolean = false // Software screen-on / foreground neural inference
}
