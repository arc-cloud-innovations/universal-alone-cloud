package com.alone.calling

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.telecom.TelecomManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.alone.R
import com.alone.voice.SpeechPriority
import com.alone.voice.VoiceManager

/**
 * Coordinates background incoming Call Notifications:
 * 1. Silences/stops the incoming ringtone immediately.
 * 2. Resolves caller name from Contacts and informs user:
 *    "Sir, you are getting a call from <Name>. Can I answer the call or cut the call?"
 * 3. Listens for user's voice response ("answer" or "cut").
 * 4. If user presses Volume Up side button while ringing, automatically answers the call
 *    and speaks: "I am the Assistant of this Device. Can you please cut the call, make a call after 10 minutes."
 */
object CallNotificationManager {
    private const val TAG = "CallNotificationMgr"
    private const val CHANNEL_ID = "alone_call_notifications"
    private const val NOTIFICATION_ID = 7401
    private const val VOLUME_UP_AUTO_MESSAGE =
        "I am the Assistant of this Device. Can you please cut the call, make a call after 10 minutes."

    const val ACTION_ANSWER_CALL = "com.alone.calling.ACTION_ANSWER_CALL"
    const val ACTION_END_CALL = "com.alone.calling.ACTION_END_CALL"

    @Volatile
    var isCallRinging: Boolean = false
        private set

    @Volatile
    private var isListening: Boolean = false

    @Volatile
    private var userResponded: Boolean = false

    @Volatile
    private var volumeUpHandled: Boolean = false

    private var savedRingVolume: Int = -1
    private var activeSpeechRecognizer: SpeechRecognizer? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    fun resolveCallerName(context: Context, phoneNumber: String?): String {
        val raw = phoneNumber?.trim().orEmpty()
        if (raw.isEmpty()) return "Unknown Caller"

        val hasContacts = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasContacts) return raw

        return try {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(raw)
            )
            context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val name = cursor.getString(0)
                    if (!name.isNullOrBlank()) return name
                }
            }
            raw
        } catch (e: Exception) {
            Log.w(TAG, "Contact lookup failed: ${e.message}")
            raw
        }
    }

    @SuppressLint("MissingPermission")
    private fun silenceRingtone(context: Context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val tm = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                @Suppress("DEPRECATION")
                tm?.silenceRinger()
            }
        } catch (e: Exception) {
            Log.w(TAG, "TelecomManager.silenceRinger skipped: ${e.message}")
        }
        try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            if (savedRingVolume == -1) {
                savedRingVolume = am.getStreamVolume(AudioManager.STREAM_RING)
            }
            am.setStreamVolume(AudioManager.STREAM_RING, 0, 0)
        } catch (e: Exception) {
            Log.w(TAG, "AudioManager ring mute skipped: ${e.message}")
        }
    }

    private fun restoreRingtone(context: Context) {
        try {
            if (savedRingVolume >= 0) {
                val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                am?.setStreamVolume(AudioManager.STREAM_RING, savedRingVolume, 0)
                savedRingVolume = -1
            }
        } catch (_: Exception) {
        }
    }

    fun onIncomingCallRinging(context: Context, phoneNumber: String?) {
        if (!CallNotificationPrefs.isEnabled(context)) return
        if (isCallRinging) return
        isCallRinging = true
        userResponded = false
        volumeUpHandled = false
        isListening = false

        // 1. Stop/silence the ringtone before informing the user
        silenceRingtone(context)

        val caller = resolveCallerName(context, phoneNumber)
        Log.i(TAG, "Incoming call detected in background from: $caller (ringtone silenced)")
        postIncomingCallNotification(context, caller)
        AloneCallAssistantService.startForIncomingCall(context, caller)
    }

    fun onCallEndedOrIdle(context: Context) {
        isCallRinging = false
        userResponded = false
        volumeUpHandled = false
        stopListening()
        restoreRingtone(context)
        AloneCallAssistantService.stop(context)
        cancelNotification(context)
    }

    fun onVolumeUpPressed(context: Context) {
        if (!isCallRinging || volumeUpHandled) return
        volumeUpHandled = true
        userResponded = true
        stopListening()
        Log.i(TAG, "Volume Up pressed -> automating call with assistant reply")
        answerAndSpeakMessage(context, VOLUME_UP_AUTO_MESSAGE)
    }

    fun beginInteractivePrompt(context: Context, caller: String) {
        val appCtx = context.applicationContext
        val prompt = "Sir, you are getting a call from $caller. Can I answer the call or cut the call?"
        var listenStarted = false

        val startListening = {
            if (!listenStarted && isCallRinging && !userResponded) {
                listenStarted = true
                listenForUserCallDecision(appCtx)
            }
        }

        try {
            VoiceManager.getInstance(appCtx).speak(
                text = prompt,
                priority = SpeechPriority.NOTIFICATION,
                onComplete = {
                    mainHandler.postDelayed({ startListening() }, 250L)
                }
            )
        } catch (e: Exception) {
            Log.w(TAG, "Voice announcement failed: ${e.message}")
        }

        // Fallback if TTS onComplete doesn't fire once speech finishes
        fun checkTtsDone(attempt: Int) {
            if (listenStarted || !isCallRinging || userResponded || attempt > 10) return
            mainHandler.postDelayed({
                if (listenStarted || !isCallRinging || userResponded) return@postDelayed
                val speaking = try {
                    VoiceManager.getInstance(appCtx).isSpeaking()
                } catch (_: Exception) { false }
                if (!speaking) {
                    startListening()
                } else {
                    checkTtsDone(attempt + 1)
                }
            }, 1000L)
        }
        checkTtsDone(1)
    }

    fun listenForUserCallDecision(context: Context) {
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            Log.w(TAG, "RECORD_AUDIO not granted; cannot listen for call decision")
            return
        }

        mainHandler.post {
            try {
                if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                    Log.w(TAG, "SpeechRecognizer unavailable on device")
                    return@post
                }
                stopListening()
                isListening = true
                val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
                activeSpeechRecognizer = recognizer
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        Log.i(TAG, "Listening for Answer or Cut...")
                        try {
                            ToneGenerator(AudioManager.STREAM_NOTIFICATION, 85)
                                .startTone(ToneGenerator.TONE_PROP_BEEP, 150)
                        } catch (_: Exception) {
                        }
                    }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onError(error: Int) {
                        isListening = false
                        Log.w(TAG, "Call voice listener error: $error")
                        val retryable = error == SpeechRecognizer.ERROR_NO_MATCH ||
                            error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                            error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY
                        if (retryable && isCallRinging && !userResponded) {
                            mainHandler.postDelayed({
                                if (isCallRinging && !userResponded && !isListening) {
                                    listenForUserCallDecision(context)
                                }
                            }, 350L)
                        }
                    }
                    override fun onResults(results: Bundle?) {
                        isListening = false
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val spoken = matches?.firstOrNull()?.trim().orEmpty()
                        if (spoken.isNotEmpty() && isCallRinging && !userResponded) {
                            Log.i(TAG, "Heard user response: '$spoken'")
                            handleSpokenCallInstruction(context, spoken)
                        }
                    }
                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                }
                recognizer.startListening(intent)
            } catch (e: Exception) {
                isListening = false
                Log.e(TAG, "Failed to start call voice listener: ${e.message}", e)
            }
        }
    }

    private fun stopListening() {
        isListening = false
        mainHandler.post {
            try {
                activeSpeechRecognizer?.stopListening()
                activeSpeechRecognizer?.destroy()
                activeSpeechRecognizer = null
            } catch (_: Exception) {
            }
        }
    }

    fun handleSpokenCallInstruction(context: Context, spoken: String) {
        val lower = spoken.lowercase().trim()
        when {
            lower.contains("cut") || lower.contains("end") || lower.contains("reject") ||
                lower.contains("decline") || lower == "no" -> {
                userResponded = true
                endCall(context)
            }
            lower.contains("answer") || lower.contains("pick up") || lower.contains("accept") || lower == "yes" -> {
                userResponded = true
                answerCall(context)
            }
            lower.contains("tell") || lower.contains("inform") || lower.contains("say") ||
                lower.contains("busy") || lower.contains("meeting") || lower.contains("work") -> {
                userResponded = true
                val extracted = Regex(
                    "(?:like|saying|say|that|inform(?:e)?\\s+(?:about\\s+me\\s+)?(?:like|that)?|tell\\s+(?:them|him|her|callers?)\\s+(?:that)?)\\s+(.+)$",
                    RegexOption.IGNORE_CASE
                ).find(spoken)?.groupValues?.getOrNull(1)?.trim() ?: spoken
                val finalMsg = if (extracted.lowercase().startsWith("am ")) "I $extracted" else extracted
                answerAndSpeakMessage(context, finalMsg)
            }
        }
    }

    fun answerAndSpeakMessage(context: Context, message: String): Boolean {
        val answered = answerCall(context)
        mainHandler.postDelayed({
            try {
                val audio = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                audio?.mode = AudioManager.MODE_IN_COMMUNICATION
                @Suppress("DEPRECATION")
                audio?.isSpeakerphoneOn = true
                VoiceManager.getInstance(context).speak(
                    text = message,
                    priority = SpeechPriority.NOTIFICATION
                )
            } catch (e: Exception) {
                Log.w(TAG, "answerAndSpeakMessage TTS failed: ${e.message}")
            }
        }, 1600L)
        return answered
    }

    @SuppressLint("MissingPermission")
    fun answerCall(context: Context): Boolean {
        userResponded = true
        stopListening()
        restoreRingtone(context)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ANSWER_PHONE_CALLS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            Log.w(TAG, "ANSWER_PHONE_CALLS not granted")
            return false
        }
        return try {
            val tm = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            @Suppress("DEPRECATION")
            tm?.acceptRingingCall()
            isCallRinging = false
            AloneCallAssistantService.stop(context)
            cancelNotification(context)
            true
        } catch (e: Exception) {
            Log.e(TAG, "acceptRingingCall failed: ${e.message}", e)
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun endCall(context: Context): Boolean {
        userResponded = true
        stopListening()
        restoreRingtone(context)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ANSWER_PHONE_CALLS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            Log.w(TAG, "ANSWER_PHONE_CALLS not granted")
            return false
        }
        return try {
            val tm = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
            @Suppress("DEPRECATION")
            val ended = tm?.endCall() ?: false
            isCallRinging = false
            AloneCallAssistantService.stop(context)
            cancelNotification(context)
            ended
        } catch (e: Exception) {
            Log.e(TAG, "endCall failed: ${e.message}", e)
            false
        }
    }

    private fun cancelNotification(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.cancel(NOTIFICATION_ID)
    }

    private fun postIncomingCallNotification(context: Context, caller: String) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "ALONE Call Notifications",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Incoming caller announcements and Answer/Cut controls"
            }
            nm.createNotificationChannel(channel)
        }

        val answerIntent = Intent(context, CallActionReceiver::class.java).setAction(ACTION_ANSWER_CALL)
        val endIntent = Intent(context, CallActionReceiver::class.java).setAction(ACTION_END_CALL)
        val answerPi = PendingIntent.getBroadcast(
            context, 1, answerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val endPi = PendingIntent.getBroadcast(
            context, 2, endIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setContentTitle("Incoming Call: $caller")
            .setContentText("Say Answer / Cut, or press Volume Up to automate")
            .addAction(0, "Answer", answerPi)
            .addAction(0, "Cut Call", endPi)
            .setAutoCancel(true)
            .build()

        nm.notify(NOTIFICATION_ID, notif)
    }
}
