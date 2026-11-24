package com.alone.integrations.voice.wake

import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.ln
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Android local audio feature extractor.
 * Converts 16kHz mono audio into 40-band log-Mel spectrogram matching
 * the Python training pipeline:
 * - 16kHz sample rate
 * - 25ms window (400 samples)
 * - 10ms hop (160 samples)
 * - 512-point FFT
 * - 40 triangular Mel filterbanks (20Hz - 4000Hz)
 * - Natural log energy + per-sample standardization (mean=0, std=1)
 */
object AloneAudioFeatureExtractor {

    private const val SAMPLE_RATE = 16000
    private const val WINDOW_SIZE_MS = 25
    private const val HOP_SIZE_MS = 10
    private const val N_MELS = 40
    private const val N_FFT = 512
    private const val TARGET_FRAMES = 100

    private val FRAME_LEN = (SAMPLE_RATE * (WINDOW_SIZE_MS / 1000.0)).toInt() // 400
    private val HOP_LEN = (SAMPLE_RATE * (HOP_SIZE_MS / 1000.0)).toInt()       // 160
    private val TARGET_SAMPLES = SAMPLE_RATE                                  // 16000

    private val HANNING_WINDOW: FloatArray = FloatArray(FRAME_LEN) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (FRAME_LEN - 1)))).toFloat()
    }

    private val MEL_FILTERBANK: Array<FloatArray> = createMelFilterbank()

    private fun hzToMel(hz: Double): Double = 2595.0 * log10(1.0 + hz / 700.0)
    private fun melToHz(mel: Double): Double = 700.0 * (Math.pow(10.0, mel / 2595.0) - 1.0)

    private fun createMelFilterbank(fmin: Double = 20.0, fmax: Double = 4000.0): Array<FloatArray> {
        val melMin = hzToMel(fmin)
        val melMax = hzToMel(fmax)
        val melPoints = DoubleArray(N_MELS + 2) { i -> melMin + i * (melMax - melMin) / (N_MELS + 1) }
        val hzPoints = DoubleArray(melPoints.size) { melToHz(melPoints[it]) }
        val binPoints = IntArray(hzPoints.size) { floor((N_FFT + 1) * hzPoints[it] / SAMPLE_RATE).toInt() }

        val filterbank = Array(N_MELS) { FloatArray(N_FFT / 2 + 1) }
        for (m in 1..N_MELS) {
            val fMinus = binPoints[m - 1]
            val f = binPoints[m]
            val fPlus = binPoints[m + 1]

            for (k in fMinus until f) {
                if (f != fMinus) {
                    filterbank[m - 1][k] = ((k - fMinus).toFloat() / (f - fMinus))
                }
            }
            for (k in f until fPlus) {
                if (fPlus != f) {
                    filterbank[m - 1][k] = ((fPlus - k).toFloat() / (fPlus - f))
                }
            }
        }
        return filterbank
    }

    /**
     * Extracts a (100, 40) flattened FloatArray feature tensor from raw audio samples.
     */
    fun extractFeatures(rawSamples: FloatArray): FloatArray {
        // 1. Pad or crop to 16000 samples (1.0 second)
        val audio = FloatArray(TARGET_SAMPLES)
        if (rawSamples.size <= TARGET_SAMPLES) {
            System.arraycopy(rawSamples, 0, audio, 0, rawSamples.size)
        } else {
            val mid = rawSamples.size / 2
            val start = maxOf(0, mid - TARGET_SAMPLES / 2)
            System.arraycopy(rawSamples, start, audio, 0, minOf(TARGET_SAMPLES, rawSamples.size - start))
        }

        // 2. Framing and FFT
        val numFrames = 1 + (TARGET_SAMPLES - FRAME_LEN) / HOP_LEN // ~98 frames
        val melEnergyMatrix = Array(TARGET_FRAMES) { FloatArray(N_MELS) }

        for (i in 0 until minOf(numFrames, TARGET_FRAMES)) {
            val start = i * HOP_LEN
            val real = DoubleArray(N_FFT)
            val imag = DoubleArray(N_FFT)

            for (n in 0 until FRAME_LEN) {
                real[n] = (audio[start + n] * HANNING_WINDOW[n]).toDouble()
            }

            // Simple Cooley-Tukey Radix-2 FFT
            computeFFT(real, imag)

            // Power / Magnitude spectrum
            val mag = FloatArray(N_FFT / 2 + 1)
            for (k in 0..N_FFT / 2) {
                mag[k] = sqrt(real[k] * real[k] + imag[k] * imag[k]).toFloat()
            }

            // Apply triangular Mel filters
            for (m in 0 until N_MELS) {
                var sum = 0f
                val filter = MEL_FILTERBANK[m]
                for (k in 0..N_FFT / 2) {
                    sum += mag[k] * filter[k]
                }
                melEnergyMatrix[i][m] = ln(sum.toDouble() + 1e-6).toFloat()
            }
        }

        // Replicate / edge pad up to 100 frames if needed
        for (i in numFrames until TARGET_FRAMES) {
            System.arraycopy(melEnergyMatrix[maxOf(0, numFrames - 1)], 0, melEnergyMatrix[i], 0, N_MELS)
        }

        // 3. Compute mean and variance for per-sample standardization
        var sum = 0.0
        val totalElements = TARGET_FRAMES * N_MELS
        for (f in 0 until TARGET_FRAMES) {
            for (m in 0 until N_MELS) {
                sum += melEnergyMatrix[f][m]
            }
        }
        val mean = (sum / totalElements).toFloat()

        var varianceSum = 0.0
        for (f in 0 until TARGET_FRAMES) {
            for (m in 0 until N_MELS) {
                val diff = melEnergyMatrix[f][m] - mean
                varianceSum += diff * diff
            }
        }
        val std = (sqrt(varianceSum / totalElements) + 1e-6).toFloat()

        // 4. Flatten standardized features: (1, 1, 100, 40)
        val flatOutput = FloatArray(totalElements)
        var idx = 0
        for (f in 0 until TARGET_FRAMES) {
            for (m in 0 until N_MELS) {
                flatOutput[idx++] = (melEnergyMatrix[f][m] - mean) / std
            }
        }

        return flatOutput
    }

    private fun computeFFT(real: DoubleArray, imag: DoubleArray) {
        val n = real.size
        var j = 0
        for (i in 0 until n - 1) {
            if (i < j) {
                val tempR = real[i]; real[i] = real[j]; real[j] = tempR
                val tempI = imag[i]; imag[i] = imag[j]; imag[j] = tempI
            }
            var k = n / 2
            while (k <= j) {
                j -= k
                k /= 2
            }
            j += k
        }

        var l = 1
        while (l < n) {
            val step = l shl 1
            val angle = -PI / l
            val wStepR = cos(angle)
            val wStepI = sin(angle)
            var wR = 1.0
            var wI = 0.0

            for (m in 0 until l) {
                for (i in m until n step step) {
                    val pair = i + l
                    val tempR = wR * real[pair] - wI * imag[pair]
                    val tempI = wR * imag[pair] + wI * real[pair]
                    real[pair] = real[i] - tempR
                    imag[pair] = imag[i] - tempI
                    real[i] += tempR
                    imag[i] += tempI
                }
                val nextWR = wR * wStepR - wI * wStepI
                val nextWI = wR * wStepI + wI * wStepR
                wR = nextWR
                wI = nextWI
            }
            l = step
        }
    }
}
