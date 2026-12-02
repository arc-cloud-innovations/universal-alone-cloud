package com.alone.wakeword

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Log

/**
 * Local audio capture from microphone.
 * Never transmits raw microphone audio to remote servers.
 */
class AudioListener(
    private val sampleRate: Int = 16000,
    private val onBufferRead: (ShortArray, Int) -> Unit
) {
    companion object {
        private const val TAG = "AudioListener"
    }

    private var audioRecord: AudioRecord? = null
    @Volatile
    private var isRecording = false
    private var recordingThread: Thread? = null

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (isRecording) return true

        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val audioFormat = AudioFormat.ENCODING_PCM_16BIT
        val bufferSize = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)

        if (bufferSize <= 0) {
            Log.e(TAG, "Invalid audio buffer size calculated: $bufferSize")
            return false
        }

        try {
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                channelConfig,
                audioFormat,
                bufferSize * 2
            )

            if (audioRecord?.state != AudioRecord.STATE_INITIALIZED) {
                Log.e(TAG, "AudioRecord failed to initialize.")
                return false
            }

            audioRecord?.startRecording()
            isRecording = true

            recordingThread = Thread({
                val buffer = ShortArray(bufferSize / 2)
                while (isRecording) {
                    val read = audioRecord?.read(buffer, 0, buffer.size) ?: -1
                    if (read > 0) {
                        onBufferRead(buffer, read)
                    }
                }
            }, "AloneAudioListenerThread")
            recordingThread?.start()

            Log.i(TAG, "AudioListener started locally at $sampleRate Hz.")
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start AudioListener: ${e.message}")
            stop()
            return false
        }
    }

    fun stop() {
        isRecording = false
        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping audioRecord: ${e.message}")
        } finally {
            audioRecord = null
            recordingThread = null
            Log.i(TAG, "AudioListener stopped.")
        }
    }

    fun isListening(): Boolean = isRecording
}
