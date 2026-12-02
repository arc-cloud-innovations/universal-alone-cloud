package com.alone.speech

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream
import kotlin.math.sqrt

/**
 * High-performance on-device Speech-to-Text recognizer powered by Whisper.cpp.
 *
 * Records 16kHz 16-bit PCM audio directly from the microphone with voice-activity
 * silence detection, runs neural Whisper inference locally, and returns the transcribed command.
 */
class WhisperSpeechRecognizer(
    private val context: Context,
    private val onResult: (String) -> Unit,
    private val onPartialResult: ((String) -> Unit)? = null,
    private val onRmsChanged: ((Float) -> Unit)? = null,
    private val onError: (String) -> Unit
) {

    companion object {
        private const val TAG = "WhisperRecognizer"
        private const val SAMPLE_RATE = 16000
        private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        private const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT

        // Voice activity detection thresholds
        private const val SPEECH_RMS_THRESHOLD = 300f
        private const val SILENCE_DURATION_MS = 2500L
        private const val MAX_RECORDING_DURATION_MS = 20000L
        private const val MIN_SPEECH_SAMPLES = SAMPLE_RATE * 1 // At least 1 sec of audio
    }

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    var isListening = false
        private set

    private var audioRecord: AudioRecord? = null
    private var recordingJob: Job? = null

    @SuppressLint("MissingPermission")
    fun startListening() {
        if (isListening) {
            Log.d(TAG, "Already listening, ignoring redundant startListening.")
            return
        }

        val bufferSize = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
        if (bufferSize <= 0) {
            mainHandler.post { onError("Invalid audio buffer size") }
            return
        }

        try {
            val record = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                CHANNEL_CONFIG,
                AUDIO_FORMAT,
                bufferSize * 2
            )

            if (record.state != AudioRecord.STATE_INITIALIZED) {
                Log.e(TAG, "AudioRecord failed to initialize.")
                record.release()
                mainHandler.post { onError("AudioRecord initialization failed") }
                return
            }

            audioRecord = record
            record.startRecording()
            isListening = true
            Log.i(TAG, "Whisper recording started at $SAMPLE_RATE Hz.")

            recordingJob = scope.launch {
                captureAndTranscribe(record, bufferSize)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error starting Whisper recording: ${e.message}", e)
            isListening = false
            mainHandler.post { onError("Failed to start Whisper recording: ${e.message}") }
        }
    }

    private suspend fun captureAndTranscribe(record: AudioRecord, minBufferSize: Int) = withContext(Dispatchers.IO) {
        val audioData = ArrayList<Short>()
        val readBuffer = ShortArray(minBufferSize / 2)

        val startTime = System.currentTimeMillis()
        var speechDetected = false
        var lastSpeechTime = System.currentTimeMillis()

        try {
            while (isActive && isListening) {
                val readCount = record.read(readBuffer, 0, readBuffer.size)
                if (readCount > 0) {
                    var sum = 0.0
                    for (i in 0 until readCount) {
                        val sample = readBuffer[i]
                        audioData.add(sample)
                        sum += (sample * sample)
                    }

                    val rms = sqrt(sum / readCount).toFloat()
                    mainHandler.post { onRmsChanged?.invoke(rms) }

                    val now = System.currentTimeMillis()

                    if (rms > SPEECH_RMS_THRESHOLD) {
                        if (!speechDetected) {
                            Log.d(TAG, "Speech detected (RMS: $rms)")
                            speechDetected = true
                        }
                        lastSpeechTime = now
                    }

                    // Silence check after speech was detected
                    if (speechDetected && (now - lastSpeechTime > SILENCE_DURATION_MS)) {
                        Log.i(TAG, "End of speech detected (silence duration: ${now - lastSpeechTime}ms).")
                        break
                    }

                    // Max duration check
                    if (now - startTime > MAX_RECORDING_DURATION_MS) {
                        Log.i(TAG, "Max recording duration reached (${MAX_RECORDING_DURATION_MS}ms).")
                        break
                    }
                } else if (readCount < 0) {
                    Log.w(TAG, "AudioRecord read error: $readCount")
                    break
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error during audio capture: ${e.message}", e)
        } finally {
            stopAudioRecord()
        }

        if (audioData.size < MIN_SPEECH_SAMPLES) {
            Log.w(TAG, "Recorded audio too short (${audioData.size} samples).")
            mainHandler.post { onError("No speech recognized") }
            return@withContext
        }

        // Convert 16-bit PCM shorts to normalized 32-bit floats (-1.0f .. 1.0f)
        val floatSamples = FloatArray(audioData.size)
        for (i in audioData.indices) {
            floatSamples[i] = audioData[i] / 32768.0f
        }

        Log.i(TAG, "Transcribing ${floatSamples.size} audio samples (${floatSamples.size / SAMPLE_RATE}s) with Whisper.cpp...")
        mainHandler.post { onPartialResult?.invoke("Transcribing with Whisper...") }

        val whisperContext = WhisperModelManager.getOrCreateContext(context)
        if (whisperContext == null) {
            Log.e(TAG, "WhisperContext not available.")
            mainHandler.post { onError("Whisper AI model unavailable") }
            return@withContext
        }

        try {
            val rawTranscript = whisperContext.transcribeData(floatSamples, printTimestamp = false)
            val cleaned = cleanTranscript(rawTranscript)
            Log.i(TAG, "Whisper transcription result: \"$cleaned\" (raw: \"$rawTranscript\")")

            if (cleaned.isNotBlank()) {
                mainHandler.post { onResult(cleaned) }
            } else {
                mainHandler.post { onError("No speech recognized") }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Whisper transcription failed: ${e.message}", e)
            mainHandler.post { onError("Transcription error: ${e.message}") }
        }
    }

    private fun cleanTranscript(raw: String): String {
        return raw.lines()
            .joinToString(" ")
            .replace(Regex("\\[[^\\]]*\\]"), "") // Remove [00:00.000], [BLANK_AUDIO], etc.
            .replace(Regex("\\([^\\)]*\\)"), "") // Remove (music), etc.
            .trim()
            .trim('"', '\'')
            .replace(Regex("\\s+"), " ")
    }

    private fun stopAudioRecord() {
        isListening = false
        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping audioRecord: ${e.message}")
        }
        audioRecord = null
    }

    fun stopListening() {
        if (!isListening) return
        Log.i(TAG, "stopListening requested.")
        isListening = false
        recordingJob?.cancel()
        stopAudioRecord()
    }

    fun cancelListening() {
        Log.i(TAG, "cancelListening requested.")
        isListening = false
        recordingJob?.cancel()
        stopAudioRecord()
    }

    fun release() {
        cancelListening()
        scope.cancel()
    }
}
