package com.alone.tools

import android.content.Context
import android.media.AudioManager
import android.view.KeyEvent
import com.alone.naturallanguage.models.ActionResult
import com.alone.tools.model.ToolDefinition
import com.alone.tools.model.ToolRiskLevel
import com.alone.voice.VoiceLogger

/**
 * Controlled media playback tools.
 */
class MediaTools(private val context: Context) {

    fun getTools(): List<ToolDefinition> = listOf(
        ToolDefinition(
            name = "media_play",
            description = "Resumes or starts media playback",
            riskLevel = ToolRiskLevel.LOW,
            execute = {
                VoiceLogger.tool("Executing media_play")
                sendMediaKeyEvent(KeyEvent.KEYCODE_MEDIA_PLAY)
                ActionResult.success("media_play", "Playback started.")
            }
        ),

        ToolDefinition(
            name = "media_pause",
            description = "Pauses active media playback",
            riskLevel = ToolRiskLevel.LOW,
            execute = {
                VoiceLogger.tool("Executing media_pause")
                sendMediaKeyEvent(KeyEvent.KEYCODE_MEDIA_PAUSE)
                ActionResult.success("media_pause", "Playback paused.")
            }
        ),

        ToolDefinition(
            name = "media_next",
            description = "Skips to the next track",
            riskLevel = ToolRiskLevel.LOW,
            execute = {
                VoiceLogger.tool("Executing media_next")
                sendMediaKeyEvent(KeyEvent.KEYCODE_MEDIA_NEXT)
                ActionResult.success("media_next", "Skipped to next track.")
            }
        ),

        ToolDefinition(
            name = "media_previous",
            description = "Skips to the previous track",
            riskLevel = ToolRiskLevel.LOW,
            execute = {
                VoiceLogger.tool("Executing media_previous")
                sendMediaKeyEvent(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
                ActionResult.success("media_previous", "Skipped to previous track.")
            }
        )
    )

    private fun sendMediaKeyEvent(keyCode: Int) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }
}
