package com.alone.speech

import android.content.Context
import android.util.Log
import com.whispercpp.whisper.WhisperContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Manages the open-source Whisper.cpp model on device.
 * Unpacks the model from assets to internal storage and creates the WhisperContext.
 */
object WhisperModelManager {

    private const val TAG = "WhisperModelManager"
    const val MODEL_NAME = "ggml-tiny.en-q5_1.bin"

    @Volatile
    private var whisperContext: WhisperContext? = null

    @Volatile
    private var isInitializing = false

    val isReady: Boolean
        get() = whisperContext != null

    fun getContextIfReady(): WhisperContext? = whisperContext

    suspend fun getOrCreateContext(context: Context): WhisperContext? = withContext(Dispatchers.IO) {
        if (whisperContext != null) {
            return@withContext whisperContext
        }

        if (isInitializing) {
            Log.d(TAG, "WhisperContext is currently initializing, waiting...")
            var attempts = 0
            while (isInitializing && attempts < 20) {
                kotlinx.coroutines.delay(200)
                attempts++
            }
            return@withContext whisperContext
        }

        isInitializing = true
        try {
            val modelDir = File(context.filesDir, "models")
            if (!modelDir.exists()) {
                modelDir.mkdirs()
            }
            val modelFile = File(modelDir, MODEL_NAME)

            if (!modelFile.exists() || modelFile.length() < 1024 * 1024) {
                Log.i(TAG, "Copying Whisper model from assets to ${modelFile.absolutePath}...")
                context.assets.open("models/$MODEL_NAME").use { input ->
                    FileOutputStream(modelFile).use { output ->
                        input.copyTo(output)
                    }
                }
                Log.i(TAG, "Whisper model copied successfully. Size: ${modelFile.length()} bytes")
            } else {
                Log.i(TAG, "Using existing Whisper model at ${modelFile.absolutePath} (${modelFile.length()} bytes)")
            }

            Log.i(TAG, "Initializing Whisper.cpp context...")
            val ctx = WhisperContext.createContextFromFile(modelFile.absolutePath)
            whisperContext = ctx
            Log.i(TAG, "Whisper.cpp context initialized successfully!")
            ctx
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize WhisperContext: ${e.message}", e)
            null
        } finally {
            isInitializing = false
        }
    }

    fun release() {
        try {
            // WhisperContext finalize handles release
            whisperContext = null
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing WhisperContext: ${e.message}")
        }
    }
}
