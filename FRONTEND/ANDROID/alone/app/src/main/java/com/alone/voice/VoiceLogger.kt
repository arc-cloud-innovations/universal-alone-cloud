package com.alone.voice

import android.util.Log

/**
 * Structured debug logger for the ALONE Natural Language Voice Assistant.
 * Provides consistent tags for tracing audio, transcription, NLP, agent planning,
 * tools, observation, verification, and speech synthesis.
 */
object VoiceLogger {

    private const val TAG_PREFIX = "ALONE_"

    var isDebugEnabled: Boolean = true

    fun voice(message: String) = log("VOICE", message)
    fun whisper(message: String) = log("WHISPER", message)
    fun nlp(message: String) = log("NLP", message)
    fun context(message: String) = log("CONTEXT", message)
    fun agent(message: String) = log("AGENT", message)
    fun tool(message: String) = log("TOOL", message)
    fun observe(message: String) = log("OBSERVE", message)
    fun verify(message: String) = log("VERIFY", message)
    fun response(message: String) = log("RESPONSE", message)
    fun tts(message: String) = log("TTS", message)
    fun error(tag: String, message: String, throwable: Throwable? = null) {
        val fullTag = "$TAG_PREFIX$tag"
        if (throwable != null) {
            Log.e(fullTag, message, throwable)
        } else {
            Log.e(fullTag, message)
        }
    }

    private fun log(category: String, message: String) {
        if (!isDebugEnabled) return
        Log.i("$TAG_PREFIX$category", "[$category] $message")
    }
}
