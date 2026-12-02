package com.alone.calling

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.VolumeProvider
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.alone.R

/**
 * Foreground Service (microphone) that keeps ALONE active in the background during an
 * incoming call so ringtone silencing, TTS announcement, voice listening, and Volume Up
 * automation work reliably even when ALONE is in the background or screen is locked.
 */
class AloneCallAssistantService : Service() {

    companion object {
        private const val TAG = "AloneCallAssistSvc"
        private const val CHANNEL_ID = "alone_call_assistant_fg"
        private const val FG_NOTIF_ID = 7402
        const val EXTRA_CALLER = "extra_caller"
        const val EXTRA_ACTION = "extra_action"
        const val ACTION_START = "start"
        const val ACTION_STOP = "stop"

        fun startForIncomingCall(context: Context, caller: String) {
            val intent = Intent(context, AloneCallAssistantService::class.java).apply {
                putExtra(EXTRA_ACTION, ACTION_START)
                putExtra(EXTRA_CALLER, caller)
            }
            try {
                ContextCompat.startForegroundService(context.applicationContext, intent)
            } catch (e: Exception) {
                Log.w(TAG, "Could not start foreground service, falling back: ${e.message}")
                CallNotificationManager.beginInteractivePrompt(context.applicationContext, caller)
            }
        }

        fun stop(context: Context) {
            try {
                context.applicationContext.stopService(Intent(context, AloneCallAssistantService::class.java))
            } catch (_: Exception) {
            }
        }
    }

    private var volumeReceiver: BroadcastReceiver? = null
    private var mediaSession: MediaSession? = null
    private var silentAudioTrack: AudioTrack? = null

    override fun onCreate() {
        super.onCreate()

        // 1. Silent looping AudioTrack so MediaSessionService routes hardware Volume Up here
        try {
            val buf = ByteArray(1600) // 100ms silence at 8kHz 16-bit mono
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(8000)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(buf.size)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(buf, 0, buf.size)
            track.setLoopPoints(0, buf.size / 2, -1)
            track.play()
            silentAudioTrack = track
        } catch (e: Exception) {
            Log.w(TAG, "Silent AudioTrack setup failed: ${e.message}")
        }

        // 2. MediaSession + VolumeProvider intercepts hardware Volume Up reliably in background
        try {
            val session = MediaSession(this, "AloneCallVolumeSession")
            val state = PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE)
                .setState(PlaybackState.STATE_PLAYING, 0L, 1.0f)
                .build()
            session.setPlaybackState(state)
            session.setPlaybackToRemote(object : VolumeProvider(VOLUME_CONTROL_RELATIVE, 100, 50) {
                override fun onAdjustVolume(direction: Int) {
                    Log.i(TAG, "MediaSession VolumeProvider direction=$direction, isCallRinging=${CallNotificationManager.isCallRinging}")
                    if (direction > 0 && CallNotificationManager.isCallRinging) {
                        CallNotificationManager.onVolumeUpPressed(applicationContext)
                    }
                }
            })
            session.isActive = true
            mediaSession = session
        } catch (e: Exception) {
            Log.w(TAG, "MediaSession VolumeProvider setup failed: ${e.message}")
        }

        // 3. Broadcast fallback for Volume Up
        volumeReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action == "android.media.VOLUME_CHANGED_ACTION" && CallNotificationManager.isCallRinging) {
                    val newVol = intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_VALUE", -1)
                    val prevVol = intent.getIntExtra("android.media.EXTRA_PREV_VOLUME_STREAM_VALUE", -1)
                    if (newVol > prevVol) {
                        Log.i(TAG, "Volume Up detected via broadcast ($prevVol -> $newVol) -> automating call")
                        CallNotificationManager.onVolumeUpPressed(applicationContext)
                    }
                }
            }
        }
        val filter = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(volumeReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(volumeReceiver, filter)
        }
    }

    override fun onDestroy() {
        try {
            silentAudioTrack?.stop()
            silentAudioTrack?.release()
        } catch (_: Exception) {
        }
        silentAudioTrack = null
        try {
            mediaSession?.isActive = false
            mediaSession?.release()
        } catch (_: Exception) {
        }
        mediaSession = null
        try {
            volumeReceiver?.let { unregisterReceiver(it) }
        } catch (_: Exception) {
        }
        volumeReceiver = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.getStringExtra(EXTRA_ACTION) == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val caller = intent?.getStringExtra(EXTRA_CALLER) ?: "Unknown Caller"
        val notification = buildForegroundNotification(caller)

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                startForeground(FG_NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(FG_NOTIF_ID, notification)
            }
        } catch (e: Exception) {
            Log.w(TAG, "startForeground microphone failed: ${e.message}")
            try {
                startForeground(FG_NOTIF_ID, notification)
            } catch (_: Exception) {
            }
        }

        CallNotificationManager.beginInteractivePrompt(applicationContext, caller)
        return START_NOT_STICKY
    }

    private fun buildForegroundNotification(caller: String): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "ALONE Background Call Assistant",
                NotificationManager.IMPORTANCE_HIGH
            )
            nm.createNotificationChannel(ch)
        }

        val answerIntent = Intent(this, CallActionReceiver::class.java).setAction(CallNotificationManager.ACTION_ANSWER_CALL)
        val endIntent = Intent(this, CallActionReceiver::class.java).setAction(CallNotificationManager.ACTION_END_CALL)
        val answerPi = PendingIntent.getBroadcast(
            this, 11, answerIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val endPi = PendingIntent.getBroadcast(
            this, 12, endIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Incoming Call: $caller")
            .setContentText("Say Answer / Cut, or press Volume Up to automate")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .addAction(0, "Answer", answerPi)
            .addAction(0, "Cut Call", endPi)
            .setOngoing(true)
            .build()
    }
}
