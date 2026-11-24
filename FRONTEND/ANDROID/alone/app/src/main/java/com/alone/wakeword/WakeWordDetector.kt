package com.alone.wakeword

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioRecordingConfiguration
import android.media.MediaRecorder
import android.os.Build
import android.os.PowerManager
import android.util.Log
import com.alone.assistant.AloneSoundFeedback
import com.alone.speech.WhisperModelManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * Dedicated On-Device Local Wake-Word Detector for "ALONE" (and "Hey ALONE").
 *
 * Requirements fulfilled:
 * - 100% On-device, zero cloud, zero network usage.
 * - Free, fast, lightweight, battery-efficient.
 * - Google Assistant / Gemini style background listening:
 *   1. MediaRecorder.AudioSource.VOICE_RECOGNITION enables hardware AEC & noise suppression
 *      and does NOT interrupt or duck background media (music, podcasts, YouTube).
 *   2. Never requests audio focus during idle wake-word monitoring.
 *   3. Monitors telephony/audio manager mode (MODE_IN_CALL, MODE_IN_COMMUNICATION) and yields mic during calls.
 *   4. Registers AudioRecordingCallback on API 29+ to yield silently if another app requests exclusive recording.
 *   5. Low-power VAD and asynchronous Whisper verification (audio thread never blocks).
 * - Immediate microphone release upon detection so command SpeechToText can immediately record.
 */
class WakeWordDetector(
    private val context: Context,
    val phrase: String = "Hey ALONE",
    private val cooldownMs: Long = 2500L,
    private var onWakeWordDetected: ((keyword: String) -> Unit)? = null
) : WakeWordEngine {
    private var engineListener: WakeWordListener? = null

    override fun setListener(listener: WakeWordListener) {
        this.engineListener = listener
    }

    override fun pause() {
        isUserPaused = true
        pauseListening()
    }

    override fun resume() {
        isUserPaused = false
        resumeListening()
    }

    companion object {
        private const val TAG = "[ALONE-WAKE]"
        private const val SAMPLE_RATE = 16000
        private const val FRAME_SIZE = 320 // 20ms at 16kHz
        private const val NUM_BANDS = 8 // Frequency sub-bands
        private const val VAD_MIN_RMS = 65.0 // Speech energy threshold for natural voice
        private const val HISTORY_FRAMES = 90 // 90 frames * 20ms = 1.8 seconds of audio history (captures full "Hay Alone")

        // Goertzel coefficients for 8 center frequencies: 500, 1000, 1500, 2000, 2600, 3400, 4400, 5600 Hz
        private val GOERTZEL_COEFFS = floatArrayOf(
            1.9615705f,  // 500 Hz (F1 vowel fundamental / nasal murmur)
            1.847759f,   // 1000 Hz (F1 / vowel body)
            1.662939f,   // 1500 Hz (transition)
            1.4142135f,  // 2000 Hz (F2 diphthong [ey])
            1.044953f,   // 2600 Hz (F2/F3 lateral [l])
            0.4672686f,  // 3400 Hz (consonant attack)
            -0.3128689f, // 4400 Hz (aspirate [h] noise)
            -1.1755705f  // 5600 Hz (high frequency aspirate [h])
        )

        // "ALONE" acoustic template:
        // [AH] (onset) -> [L] (lateral) -> [OW] (resonant peak) -> [OW] (diphthong sustain) -> [N] (nasal closure) -> decay
        private val TEMPLATE_ALONE = arrayOf(
            floatArrayOf(0.3f, 0.6f, 0.5f, 0.3f, 0.2f, 0.1f, 0.0f, 0.0f), // [AH] initial open vowel
            floatArrayOf(0.4f, 0.7f, 0.6f, 0.4f, 0.2f, 0.1f, 0.0f, 0.0f), // [AH/L] lateral transition
            floatArrayOf(0.6f, 0.9f, 0.8f, 0.5f, 0.3f, 0.2f, 0.1f, 0.0f), // [OW] vowel onset peak
            floatArrayOf(0.7f, 0.9f, 0.7f, 0.4f, 0.2f, 0.1f, 0.0f, 0.0f), // [OW] sustained diphthong
            floatArrayOf(0.8f, 0.8f, 0.6f, 0.3f, 0.2f, 0.1f, 0.0f, 0.0f), // [OW/N] vowel offset
            floatArrayOf(0.8f, 0.5f, 0.3f, 0.1f, 0.1f, 0.0f, 0.0f, 0.0f), // [N] nasal murmur
            floatArrayOf(0.5f, 0.3f, 0.1f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f)  // decay / release
        )

        // "Hey ALONE" acoustic template:
        // [H] -> [EY] -> [AH] -> [L] -> [OW] -> [N]
        private val TEMPLATE_HEY_ALONE = arrayOf(
            floatArrayOf(0.1f, 0.1f, 0.2f, 0.3f, 0.4f, 0.7f, 0.8f, 0.7f), // [H] aspirate noise
            floatArrayOf(0.3f, 0.6f, 0.9f, 0.8f, 0.6f, 0.4f, 0.2f, 0.1f), // [EY] front diphthong
            floatArrayOf(0.4f, 0.7f, 0.9f, 0.8f, 0.5f, 0.3f, 0.2f, 0.1f), // [EY] sustained
            floatArrayOf(0.3f, 0.4f, 0.3f, 0.2f, 0.1f, 0.1f, 0.1f, 0.1f), // transition dip
            floatArrayOf(0.4f, 0.6f, 0.5f, 0.4f, 0.3f, 0.2f, 0.1f, 0.1f), // [AH/L] onset
            floatArrayOf(0.7f, 0.9f, 0.7f, 0.5f, 0.3f, 0.2f, 0.1f, 0.1f), // [OW] stressed vowel peak
            floatArrayOf(0.8f, 0.9f, 0.8f, 0.4f, 0.2f, 0.1f, 0.1f, 0.1f), // [OW] resonant
            floatArrayOf(0.7f, 0.4f, 0.2f, 0.1f, 0.1f, 0.1f, 0.0f, 0.0f)  // [N] nasal murmur closure
        )

        // "listen to me" acoustic template
        private val TEMPLATE_LISTEN_TO_ME = arrayOf(
            floatArrayOf(0.3f, 0.5f, 0.4f, 0.2f, 0.1f, 0.1f, 0.1f, 0.0f),
            floatArrayOf(0.4f, 0.7f, 0.8f, 0.5f, 0.3f, 0.2f, 0.1f, 0.0f),
            floatArrayOf(0.1f, 0.1f, 0.2f, 0.4f, 0.7f, 0.9f, 0.9f, 0.8f),
            floatArrayOf(0.4f, 0.3f, 0.2f, 0.1f, 0.1f, 0.1f, 0.1f, 0.0f),
            floatArrayOf(0.6f, 0.7f, 0.5f, 0.3f, 0.2f, 0.1f, 0.1f, 0.0f),
            floatArrayOf(0.7f, 0.5f, 0.2f, 0.1f, 0.1f, 0.0f, 0.0f, 0.0f),
            floatArrayOf(0.4f, 0.8f, 0.9f, 0.7f, 0.4f, 0.2f, 0.1f, 0.0f),
            floatArrayOf(0.3f, 0.5f, 0.3f, 0.2f, 0.1f, 0.0f, 0.0f, 0.0f)
        )

        /**
         * Validates whether transcribed text contains the intended "Hey ALONE" wake phrase
         * and strictly ignores similar but non-target phrases:
         * - "hello", "hey", "alone", "hello alone", "hey alexa", "hey google", etc.
         */
        fun isHeyAloneWakePhrase(text: String, allowAloneOnly: Boolean = false): Boolean {
            val normalized = text.lowercase().replace(Regex("[^a-z0-9 ]"), " ").trim()
            if (normalized.isBlank()) return false

            val rejectedPhrases = setOf(
                "hello",
                "hey",
                "alone",
                "hello alone",
                "hey alexa",
                "hey google",
                "ok google",
                "alexa",
                "google",
                "siri",
                "hey siri"
            )

            // Direct check for exact rejected words or phrases
            if (normalized in rejectedPhrases) {
                if (normalized == "alone" && allowAloneOnly) {
                    return true
                }
                return false
            }

            // Reject if utterance explicitly targets other voice assistants
            if (normalized.startsWith("hey google") || normalized.startsWith("ok google") ||
                normalized.startsWith("hey alexa") || normalized.startsWith("hello google") ||
                normalized.startsWith("hello alexa") || normalized.startsWith("hey siri")
            ) {
                return false
            }

            // Direct regex/phonetic check for "Hay Alone" / "Hey ALONE" combinations (including Whisper common ASR outputs)
            if (normalized.contains("hay alone") || normalized.contains("hey alone") ||
                normalized.contains("hay alon") || normalized.contains("hey alon") ||
                normalized.contains("hi alone") || normalized.contains("he alone") ||
                normalized.contains("hay a loan") || normalized.contains("hey a loan") ||
                normalized.contains("hay a lone") || normalized.contains("hey a lone") ||
                normalized.contains("and long") || normalized.contains("and lone") ||
                normalized.contains("hey elon") || normalized.contains("hay elon") ||
                normalized.contains("hey ellen") || normalized.contains("hay aloon")
            ) {
                return true
            }

            val words = normalized.split("\\s+".toRegex()).filter { it.isNotBlank() }
            val hasHey = words.any { it in listOf("hey", "hay", "hi", "he", "ay", "hai", "and") }
            val hasAlone = words.any { it in listOf("alone", "alon", "aloon", "aloan", "elone", "loan", "lone", "long") }

            if (hasHey && hasAlone) return true

            if (allowAloneOnly && (normalized == "alone" || normalized == "a loan" || normalized == "a lone" || normalized.startsWith("alone "))) {
                return true
            }

            if (words.size >= 2 && (words[0] in listOf("hey", "hay", "hi")) && (words[1] in listOf("alone", "alon", "elone", "loan", "lone"))) {
                return true
            }

            return false
        }
    }

    private var audioRecord: AudioRecord? = null
    private var workerThread: Thread? = null

    @Volatile
    private var isRunning = false
    @Volatile
    private var isEvaluating = false
    @Volatile
    private var isSilencedBySystem = false
    @Volatile
    private var isUserPaused = false
    @Volatile
    private var isScreenOff = false

    private var lastTriggerTimestamp = 0L
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager

    // Rolling ring buffer of acoustic feature vectors (~1.8 seconds = 90 frames of 20ms)
    private val featureHistory = Array(HISTORY_FRAMES) { FloatArray(NUM_BANDS) }
    private val rmsHistory = FloatArray(HISTORY_FRAMES)
    // Raw sample buffer for local Whisper verification
    private val rawPcmHistory = ShortArray(HISTORY_FRAMES * FRAME_SIZE)
    private var historyIndex = 0
    private var speechFramesCount = 0
    private var consecutiveSilenceFrames = 0
    private val coroutineScope = CoroutineScope(Dispatchers.IO)

    private val screenStateReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenOff = true
                    Log.d(TAG, "Screen turned OFF: Pausing microphone to clear green dot and save battery.")
                }
                Intent.ACTION_SCREEN_ON -> {
                    isScreenOff = false
                    Log.d(TAG, "Screen turned ON: Microphone monitoring ready.")
                }
            }
        }
    }

    private var isScreenReceiverRegistered = false

    fun applyCooldown(durationMs: Long = 2500L) {
        lastTriggerTimestamp = System.currentTimeMillis() + durationMs
        for (arr in featureHistory) {
            arr.fill(0f)
        }
        rmsHistory.fill(0f)
        rawPcmHistory.fill(0)
        historyIndex = 0
        speechFramesCount = 0
        consecutiveSilenceFrames = 0
    }

    @SuppressLint("MissingPermission")
    override fun start(): Boolean {
        if (isRunning) return true

        // Pre-warm Whisper model asynchronously for local on-device neural verification
        coroutineScope.launch {
            try {
                WhisperModelManager.getOrCreateContext(context)
            } catch (e: Exception) {
                Log.d(TAG, "Whisper pre-warm: ${e.message}")
            }
        }

        // Register screen state receiver to yield mic when screen is off (saves battery & clears green dot)
        if (!isScreenReceiverRegistered) {
            try {
                val filter = android.content.IntentFilter().apply {
                    addAction(Intent.ACTION_SCREEN_OFF)
                    addAction(Intent.ACTION_SCREEN_ON)
                }
                context.registerReceiver(screenStateReceiver, filter)
                isScreenReceiverRegistered = true
            } catch (e: Exception) {
                Log.w(TAG, "Error registering screen state receiver: ${e.message}")
            }
        }

        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val audioFormat = AudioFormat.ENCODING_PCM_16BIT
        val minBufferSize = AudioRecord.getMinBufferSize(SAMPLE_RATE, channelConfig, audioFormat)

        if (minBufferSize <= 0) {
            Log.e(TAG, "[ERROR] Microphone unavailable - invalid buffer size: $minBufferSize")
            return false
        }

        try {
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE,
                channelConfig,
                audioFormat,
                minBufferSize * 2
            )

            if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                Log.e(TAG, "[ERROR] Microphone unavailable - AudioRecord initialization failed")
                audioRecord?.release()
                audioRecord = null
                return false
            }

            // Register system recording callback on Android 29+ to avoid fighting other apps
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    audioRecord?.registerAudioRecordingCallback(
                        context.mainExecutor,
                        object : AudioManager.AudioRecordingCallback() {
                            override fun onRecordingConfigChanged(configs: List<AudioRecordingConfiguration>) {
                                val current = configs.firstOrNull { it.clientAudioSessionId == audioRecord?.audioSessionId }
                                isSilencedBySystem = current?.isClientSilenced == true
                                if (isSilencedBySystem) {
                                    Log.d(TAG, "Microphone temporarily silenced by system for another active audio app.")
                                }
                            }
                        }
                    )
                } catch (e: Exception) {
                    Log.d(TAG, "AudioRecordingCallback registration skipped: ${e.message}")
                }
            }

            applyCooldown(1500L) // 1.5s guard period on startup/restart

            audioRecord?.startRecording()
            isRunning = true

            workerThread = Thread({
                processMicrophoneAudio()
            }, "AloneWakeWordDetectorThread").apply {
                priority = Thread.NORM_PRIORITY + 1
                start()
            }

            Log.i(TAG, "[ALONE-PIPELINE] 3. Wake-word engine continuously receives audio (monitoring for \"$phrase\")")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "[ERROR] Wake-word engine failed to start: ${e.message}")
            stop()
            return false
        }
    }

    override fun stop() {
        isRunning = false
        if (isScreenReceiverRegistered) {
            try {
                context.unregisterReceiver(screenStateReceiver)
                isScreenReceiverRegistered = false
            } catch (ignored: Exception) {}
        }
        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing audioRecord: ${e.message}")
        } finally {
            audioRecord = null
            workerThread = null
            Log.i(TAG, "Wake-word detector stopped")
        }
    }

    fun pauseListening() {
        if (!isRunning) return
        isRunning = false
        applyCooldown(2000L)
        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (e: Exception) {
            Log.w(TAG, "Error pausing AudioRecord: ${e.message}")
        } finally {
            audioRecord = null
            workerThread = null
            Log.i(TAG, "Wake-word detector paused (mic released for other apps/commands)")
        }
    }

    fun resumeListening() {
        if (isRunning) return
        applyCooldown(1500L)
        start()
    }

    override fun isMonitoring(): Boolean = isRunning

    private fun isInPhoneCall(): Boolean {
        val mode = audioManager?.mode ?: return false
        return mode == AudioManager.MODE_IN_CALL ||
                mode == AudioManager.MODE_IN_COMMUNICATION ||
                mode == AudioManager.MODE_RINGTONE
    }

    private fun processMicrophoneAudio() {
        val buffer = ShortArray(FRAME_SIZE)
        val filterBandEnergies = FloatArray(NUM_BANDS)

        while (isRunning) {
            // Cooperative sharing like Google Gemini:
            // Immediately yield microphone if:
            // 1) User paused via notification
            // 2) Phone is in call, VoIP, or ringing
            // 3) Media or music (YouTube, Spotify, etc.) is active
            // 4) System silenced mic for another app (WhatsApp voice note, camera)
            // 5) Screen is turned off
            val isCall = isInPhoneCall()
            val isMusic = audioManager?.isMusicActive == true
            val isScreenInteractive = powerManager?.isInteractive ?: (!isScreenOff)
            val shouldYield = isUserPaused || isCall || isMusic || isSilencedBySystem || !isScreenInteractive

            if (shouldYield) {
                if (audioRecord?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    try {
                        audioRecord?.stop()
                        Log.i(TAG, "Microphone yielded (call=$isCall, music=$isMusic, silenced=$isSilencedBySystem, screenOff=${!isScreenInteractive}). Green indicator cleared.")
                    } catch (e: Exception) {
                        Log.w(TAG, "Error stopping audioRecord on yield: ${e.message}")
                    }
                }
                try {
                    Thread.sleep(350)
                } catch (ignored: InterruptedException) {
                    break
                }
                continue
            } else if (audioRecord?.recordingState == AudioRecord.RECORDSTATE_STOPPED && isRunning) {
                try {
                    audioRecord?.startRecording()
                    Log.i(TAG, "Microphone resumed after background app / media released it.")
                } catch (e: Exception) {
                    Log.w(TAG, "Error resuming audioRecord: ${e.message}")
                    try { Thread.sleep(500) } catch (ignored: InterruptedException) { break }
                    continue
                }
            }

            val readCount = audioRecord?.read(buffer, 0, FRAME_SIZE) ?: -1
            if (readCount < FRAME_SIZE) {
                if (readCount < 0) {
                    Log.w(TAG, "[ERROR] AudioRecord read error: $readCount")
                    try {
                        Thread.sleep(20)
                    } catch (ignored: InterruptedException) {
                        break
                    }
                }
                continue
            }

            // 2. Voice Activity Energy Check (RMS)
            var sumSquare = 0.0
            for (i in 0 until FRAME_SIZE) {
                val s = buffer[i].toDouble()
                sumSquare += s * s
            }
            val rms = sqrt(sumSquare / FRAME_SIZE)

            // Low-power silence handling (RMS < VAD_MIN_RMS)
            if (rms < VAD_MIN_RMS) {
                consecutiveSilenceFrames++

                // If user spoke (~400ms - 1500ms) and has just paused (100ms - 240ms of silence), evaluate!
                if (speechFramesCount in 20..80 && consecutiveSilenceFrames in 5..12) {
                    checkCandidateMatch(isSpeechEnding = true)
                    speechFramesCount = 0
                } else if (consecutiveSilenceFrames > 15) {
                    speechFramesCount = 0
                }

                // Clear history slot for ambient noise
                for (b in 0 until NUM_BANDS) {
                    featureHistory[historyIndex][b] = 0f
                }
                rmsHistory[historyIndex] = 0f
                val pcmOffset = historyIndex * FRAME_SIZE
                buffer.copyInto(rawPcmHistory, pcmOffset, 0, FRAME_SIZE)

                historyIndex = (historyIndex + 1) % HISTORY_FRAMES
                continue
            }

            // 3. Active Voice Frame
            consecutiveSilenceFrames = 0
            speechFramesCount++

            // Extract true spectral sub-band energies via Goertzel algorithm
            extractSubbandEnergies(buffer, filterBandEnergies, rms)

            // Store in rolling history buffer
            for (b in 0 until NUM_BANDS) {
                featureHistory[historyIndex][b] = filterBandEnergies[b]
            }
            rmsHistory[historyIndex] = rms.toFloat()
            val pcmOffset = historyIndex * FRAME_SIZE
            buffer.copyInto(rawPcmHistory, pcmOffset, 0, FRAME_SIZE)

            historyIndex = (historyIndex + 1) % HISTORY_FRAMES

            // Evaluate when utterance duration reaches typical "Hey ALONE" length (~500ms - 1400ms)
            if (speechFramesCount in 30..70) {
                checkCandidateMatch(isSpeechEnding = false)
            }
        }
    }

    /**
     * Decomposes a 20ms audio frame into 8 true spectral sub-bands using Goertzel DFT algorithms.
     */
    private fun extractSubbandEnergies(buffer: ShortArray, outBands: FloatArray, rms: Double) {
        val totalRMS = rms.coerceAtLeast(1.0).toFloat()
        val normFactor = (totalRMS * FRAME_SIZE / 2f).coerceAtLeast(1f)

        for (b in 0 until NUM_BANDS) {
            val coeff = GOERTZEL_COEFFS[b]
            var s0 = 0.0
            var s1 = 0.0
            var s2 = 0.0
            for (i in 0 until FRAME_SIZE) {
                s0 = buffer[i].toDouble() + coeff * s1 - s2
                s2 = s1
                s1 = s0
            }
            val power = s1 * s1 + s2 * s2 - coeff * s1 * s2
            val mag = sqrt(power.coerceAtLeast(0.0)).toFloat()
            outBands[b] = (mag / normFactor).coerceIn(0.0f, 1.0f)
        }
    }

    /**
     * Checks keyword match via fast acoustic template and asynchronous local Whisper verification.
     */
    private fun checkCandidateMatch(isSpeechEnding: Boolean) {
        val now = System.currentTimeMillis()
        if (now < lastTriggerTimestamp || now - lastTriggerTimestamp < cooldownMs) {
            return
        }

        val spanFrames = 75.coerceAtMost(HISTORY_FRAMES) // 1.5 seconds window for full "Hay Alone" / "Hey ALONE"

        // 1. Fast Acoustic Spectral Correlation
        val scoreHeyAlone = computeTemplateCorrelation(TEMPLATE_HEY_ALONE, spanFrames)
        val scoreAlone = computeTemplateCorrelation(TEMPLATE_ALONE, spanFrames)
        val scoreListen = computeTemplateCorrelation(TEMPLATE_LISTEN_TO_ME, spanFrames)

        var peakRms = 0f
        var sumRms = 0f
        for (i in 0 until spanFrames) {
            val offset = (historyIndex - spanFrames + i + HISTORY_FRAMES) % HISTORY_FRAMES
            val r = rmsHistory[offset]
            if (r > peakRms) peakRms = r
            sumRms += r
        }

        // Instant acoustic trigger if high confidence for "Hey ALONE", "Hay Alone", or "ALONE"
        if (scoreHeyAlone >= 0.58f || (isSpeechEnding && scoreHeyAlone >= 0.48f)) {
            triggerWakeWord("Hey ALONE", score = scoreHeyAlone, peakRms = peakRms)
            return
        }
        if (scoreAlone >= 0.58f || (isSpeechEnding && scoreAlone >= 0.48f)) {
            triggerWakeWord("ALONE", score = scoreAlone, peakRms = peakRms)
            return
        }
        if (scoreListen >= 0.65f) {
            triggerWakeWord("listen to me", score = scoreListen, peakRms = peakRms)
            return
        }

        // 2. High-precision asynchronous neural check with local on-device Whisper (if ready)
        val whisperCtx = WhisperModelManager.getContextIfReady()
        if (whisperCtx != null && !isEvaluating && (scoreHeyAlone >= 0.35f || isSpeechEnding)) {
            isEvaluating = true

            // Snapshot contiguous 1.5s audio window into float buffer
            val totalSamples = spanFrames * FRAME_SIZE
            val floatSamples = FloatArray(totalSamples)
            for (f in 0 until spanFrames) {
                val frameIdx = (historyIndex - spanFrames + f + HISTORY_FRAMES) % HISTORY_FRAMES
                val srcOffset = frameIdx * FRAME_SIZE
                val dstOffset = f * FRAME_SIZE
                for (s in 0 until FRAME_SIZE) {
                    floatSamples[dstOffset + s] = (rawPcmHistory[srcOffset + s] / 32768.0f).coerceIn(-1.0f, 1.0f)
                }
            }

            // Run Whisper asynchronously on background thread so AudioRecord thread never blocks!
            coroutineScope.launch(Dispatchers.Default) {
                try {
                    val raw = whisperCtx.transcribeData(floatSamples, printTimestamp = false)
                    Log.d(TAG, "Whisper background check: \"$raw\"")

                    val allowAlone = phrase.equals("ALONE", ignoreCase = true)
                    if (isHeyAloneWakePhrase(raw, allowAloneOnly = allowAlone)) {
                        triggerWakeWord("Hey ALONE", score = 0.99f, peakRms = peakRms)
                    } else if (raw.lowercase().contains("listen to me")) {
                        triggerWakeWord("listen to me", score = 0.95f, peakRms = peakRms)
                    }
                } catch (e: Exception) {
                    Log.d(TAG, "Whisper background verification error: ${e.message}")
                } finally {
                    isEvaluating = false
                }
            }
        }
    }

    private fun computeTemplateCorrelation(template: Array<FloatArray>, spanFrames: Int): Float {
        val templateLen = template.size
        val stepSize = (spanFrames / templateLen).coerceAtLeast(1)
        var totalCorrelation = 0.0f
        var validSlices = 0

        for (t in 0 until templateLen) {
            val frameOffset = (historyIndex - spanFrames + (t * stepSize) + HISTORY_FRAMES) % HISTORY_FRAMES
            val frame = featureHistory[frameOffset]
            val templateSlice = template[t]

            var dot = 0.0f
            var normA = 0.0f
            var normB = 0.0f
            for (b in 0 until NUM_BANDS) {
                dot += frame[b] * templateSlice[b]
                normA += frame[b] * frame[b]
                normB += templateSlice[b] * templateSlice[b]
            }

            if (normA < 0.02f) {
                continue
            }

            val sim = if (normA > 0f && normB > 0f) dot / (sqrt(normA) * sqrt(normB)) else 0f
            totalCorrelation += sim
            validSlices++
        }

        return if (validSlices > 0) totalCorrelation / validSlices else 0.0f
    }

    private fun triggerWakeWord(keyword: String, score: Float, peakRms: Float) {
        val now = System.currentTimeMillis()
        if (now < lastTriggerTimestamp || now - lastTriggerTimestamp < cooldownMs) {
            Log.d(TAG, "Debounce: wake word triggered within cooldown ($cooldownMs ms), ignoring duplicate.")
            return
        }
        lastTriggerTimestamp = now + cooldownMs
        speechFramesCount = 0
        consecutiveSilenceFrames = 0
        for (arr in featureHistory) {
            arr.fill(0f)
        }
        rmsHistory.fill(0f)
        rawPcmHistory.fill(0)

        Log.i(TAG, "[ALONE-PIPELINE] 4. Detect \"$keyword\" (score: $score, peakRms: $peakRms)")
        Log.i(TAG, "[ALONE-PIPELINE] 5. STOP/PAUSE wake listener (releasing AudioRecord)")

        // Instant audio feedback chime
        AloneSoundFeedback.playActivationChime()

        pauseListening()
        onWakeWordDetected?.invoke(keyword)
        engineListener?.onWakeWordDetected(keyword)
    }
}
