package com.alone.assistant

import android.os.Bundle
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.util.Log

class AloneVoiceInteractionSessionService : VoiceInteractionSessionService() {

    companion object {
        private const val TAG = "AloneVoiceSessionSvc"
    }

    override fun onNewSession(args: Bundle?): VoiceInteractionSession {
        Log.i(TAG, "Creating new VoiceInteractionSession for system assist gesture.")
        return AloneVoiceInteractionSession(this)
    }
}
