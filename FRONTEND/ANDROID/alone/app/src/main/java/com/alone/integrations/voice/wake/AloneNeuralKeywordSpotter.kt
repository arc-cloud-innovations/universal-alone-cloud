package com.alone.integrations.voice.wake

import android.content.Context
import android.util.Log
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import java.io.FileOutputStream
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * On-device neural Keyword Spotter running the trained ALONE KWS ONNX model.
 * Performs local feature extraction, ONNX runtime inference, thresholding, and cooldown.
 */
class AloneNeuralKeywordSpotter(
    private val context: Context,
    private val modelAssetPath: String = "kws/alone_kws.onnx",
    private val confidenceThreshold: Float = 0.45f,
    private val cooldownMs: Long = 1000L
) {
    companion object {
        private const val TAG = "AloneNeuralKWS"
        const val MODEL_VERSION = "kws-smallcnn-v1.0"
    }

    private var ortEnv: OrtEnvironment? = null
    private var ortSession: OrtSession? = null
    private val isLoaded = AtomicBoolean(false)
    private var lastDetectionTime = 0L

    init {
        loadModel()
    }

    @Synchronized
    fun loadModel(): Boolean {
        if (isLoaded.get()) return true
        return try {
            ortEnv = OrtEnvironment.getEnvironment()
            
            // Copy model asset to internal cache if needed for ONNX session initialization
            val cachedModelFile = File(context.cacheDir, "alone_kws.onnx")
            context.assets.open(modelAssetPath).use { input ->
                FileOutputStream(cachedModelFile).use { output ->
                    input.copyTo(output)
                }
            }

            val sessionOptions = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(2)
            }
            ortSession = ortEnv?.createSession(cachedModelFile.absolutePath, sessionOptions)
            isLoaded.set(true)
            Log.i(TAG, "Successfully loaded neural keyword spotting model: $MODEL_VERSION")
            true
        } catch (e: Exception) {
            Log.w(TAG, "Local ONNX model loading deferred or failed: ${e.message}")
            isLoaded.set(false)
            false
        }
    }

    fun isModelReady(): Boolean = isLoaded.get()

    /**
     * Runs inference on raw audio samples (16kHz mono float array).
     * Returns detection result containing confidence score and match boolean.
     */
    @Synchronized
    fun processAudio(samples: FloatArray): KeywordSpottingResult {
        val now = System.currentTimeMillis()
        if (now - lastDetectionTime < cooldownMs) {
            return KeywordSpottingResult(isDetected = false, confidence = 0f, reason = "Cooldown active")
        }

        if (!isLoaded.get()) {
            return KeywordSpottingResult(isDetected = false, confidence = 0f, reason = "Model not loaded")
        }

        return try {
            val env = ortEnv ?: return KeywordSpottingResult(false, 0f, "Env null")
            val session = ortSession ?: return KeywordSpottingResult(false, 0f, "Session null")

            // 1. Extract (1, 1, 100, 40) log-mel features
            val features = AloneAudioFeatureExtractor.extractFeatures(samples)

            // 2. Prepare ONNX input tensor
            val shape = longArrayOf(1, 1, 100, 40)
            val buffer = FloatBuffer.wrap(features)
            val tensor = OnnxTensor.createTensor(env, buffer, shape)

            // 3. Execute model inference
            val inputName = session.inputNames.iterator().next()
            val results = session.run(mapOf(inputName to tensor))
            val rawOutput = (results[0].value as Array<FloatArray>)[0]

            // 4. Softmax activation across classes [0: ALONE, 1: UNKNOWN, 2: BACKGROUND]
            val probs = softmax(rawOutput)
            val aloneConfidence = probs[0]

            tensor.close()
            results.close()

            if (aloneConfidence > 0.15f) {
                Log.d(TAG, "Audio frame inference: ALONE prob=$aloneConfidence, UNKNOWN=${probs.getOrNull(1)}, BG=${probs.getOrNull(2)}")
            }

            val detected = aloneConfidence >= confidenceThreshold
            if (detected) {
                lastDetectionTime = now
                Log.i(TAG, "Neural wake word ALONE detected with confidence: $aloneConfidence (threshold=$confidenceThreshold)")
            }

            KeywordSpottingResult(
                isDetected = detected,
                confidence = aloneConfidence,
                targetKeyword = "ALONE",
                modelVersion = MODEL_VERSION
            )
        } catch (e: Exception) {
            Log.e(TAG, "Inference error during keyword spotting", e)
            KeywordSpottingResult(isDetected = false, confidence = 0f, reason = e.message)
        }
    }

    private fun softmax(logits: FloatArray): FloatArray {
        var max = Float.NEGATIVE_INFINITY
        for (v in logits) if (v > max) max = v
        var sum = 0f
        val exp = FloatArray(logits.size)
        for (i in logits.indices) {
            exp[i] = Math.exp((logits[i] - max).toDouble()).toFloat()
            sum += exp[i]
        }
        val probs = FloatArray(logits.size)
        for (i in logits.indices) {
            probs[i] = exp[i] / (sum + 1e-7f)
        }
        return probs
    }

    @Synchronized
    fun release() {
        try {
            ortSession?.close()
            ortEnv?.close()
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing ONNX resources: ${e.message}")
        } finally {
            ortSession = null
            ortEnv = null
            isLoaded.set(false)
        }
    }
}

data class KeywordSpottingResult(
    val isDetected: Boolean,
    val confidence: Float,
    val targetKeyword: String = "ALONE",
    val modelVersion: String? = null,
    val reason: String? = null
)
