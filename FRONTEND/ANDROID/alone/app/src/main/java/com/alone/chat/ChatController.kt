package com.alone.chat

import android.content.Context
import com.alone.brain.StoneClient
import com.alone.voice.VoiceManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID

class ChatController(
    context: Context,
    val conversationManager: ConversationManager = ConversationManager.getInstance(context.applicationContext),
    val stoneClient: StoneClient = StoneClient(context = context.applicationContext),
    val brain: AloneBrain = AloneBrain(context.applicationContext, stoneClient = stoneClient),
    val voiceManager: VoiceManager = VoiceManager.getInstance(context.applicationContext)
) {

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _thinkingStatus = MutableStateFlow<String?>(null)
    val thinkingStatus: StateFlow<String?> = _thinkingStatus.asStateFlow()

    private var activeJob: Job? = null
    private var streamingMessageId: String? = null

    init {
        scope.launch {
            conversationManager.initialize()
        }
    }

    /**
     * Sends a new message from the user, records it in conversation history,
     * and streams the progressive assistant response.
     */
    fun sendMessage(text: String, attachments: List<ChatAttachment> = emptyList()) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() && attachments.isEmpty()) return
        if (_isGenerating.value) return

        val convo = conversationManager.activeConversation.value

        // 1. Add User Message
        val userMsg = ChatMessage(
            id = UUID.randomUUID().toString(),
            conversationId = convo.id,
            role = MessageRole.USER,
            content = trimmed,
            attachments = attachments,
            timestamp = System.currentTimeMillis()
        )
        conversationManager.addMessageToActive(userMsg)

        // 2. Prepare Assistant Streaming Message
        val assistantMsgId = UUID.randomUUID().toString()
        streamingMessageId = assistantMsgId

        val assistantMsg = ChatMessage(
            id = assistantMsgId,
            conversationId = convo.id,
            role = MessageRole.ASSISTANT,
            content = "",
            status = MessageStatus.STREAMING,
            timestamp = System.currentTimeMillis()
        )
        conversationManager.addMessageToActive(assistantMsg)

        _isGenerating.value = true
        _thinkingStatus.value = "ALONE is thinking..."
        val thinkingList = mutableListOf<String>()
        val startTime = System.currentTimeMillis()

        activeJob?.cancel()
        activeJob = scope.launch {
            try {
                val activeConvo = conversationManager.activeConversation.value
                brain.processChat(trimmed, activeConvo, attachments).collect { event ->
                    when (event) {
                        is StreamEvent.Thinking -> {
                            _thinkingStatus.value = event.message
                            if (event.message.isNotBlank() && !thinkingList.contains(event.message)) {
                                thinkingList.add(event.message)
                            }
                        }
                        is StreamEvent.Token -> {
                            _thinkingStatus.value = null
                            val updated = assistantMsg.copy(
                                content = event.accumulated,
                                status = MessageStatus.STREAMING,
                                thinkingSteps = thinkingList.toList()
                            )
                            conversationManager.addMessageToActive(updated)
                        }
                        is StreamEvent.ToolCall -> {
                            _thinkingStatus.value = "Executing tool: ${event.tool}..."
                            if (!thinkingList.contains("Executing tool: ${event.tool}")) {
                                thinkingList.add("Executing tool: ${event.tool}")
                            }
                            val toolInfo = ToolCallInfo(
                                tool = event.tool,
                                arguments = event.arguments,
                                isExecuting = true
                            )
                            val updated = assistantMsg.copy(
                                toolCalls = assistantMsg.toolCalls + toolInfo,
                                thinkingSteps = thinkingList.toList()
                            )
                            conversationManager.addMessageToActive(updated)
                        }
                        is StreamEvent.ToolResult -> {
                            _thinkingStatus.value = null
                            val updatedToolCalls = assistantMsg.toolCalls.map {
                                if (it.tool == event.tool) {
                                    it.copy(result = event.result, isExecuting = false, isVerified = event.verified)
                                } else it
                            }
                            val updated = assistantMsg.copy(
                                toolCalls = updatedToolCalls,
                                thinkingSteps = thinkingList.toList()
                            )
                            conversationManager.addMessageToActive(updated)
                        }
                        is StreamEvent.Complete -> {
                            _thinkingStatus.value = null
                            val duration = maxOf(1, ((System.currentTimeMillis() - startTime) / 1000).toInt())
                            val finalMsg = assistantMsg.copy(
                                content = event.fullText,
                                status = MessageStatus.SUCCESS,
                                thinkingSteps = thinkingList.toList(),
                                durationSeconds = duration
                            )
                            conversationManager.addMessageToActive(finalMsg)

                            val activeTopic = brain.stoneCore.conversationState.activeTopic
                            if (!activeTopic.isNullOrBlank() && activeConvo.activeTopic != activeTopic) {
                                conversationManager.saveConversation(activeConvo.copy(activeTopic = activeTopic, updatedAt = System.currentTimeMillis()))
                            }
                        }
                        is StreamEvent.Error -> {
                            _thinkingStatus.value = null
                            val errorMsg = assistantMsg.copy(
                                content = event.message,
                                status = MessageStatus.ERROR,
                                errorMessage = event.message
                            )
                            conversationManager.addMessageToActive(errorMsg)
                        }
                        is StreamEvent.Cancelled -> {
                            _thinkingStatus.value = null
                            val cancelledMsg = assistantMsg.copy(
                                status = MessageStatus.CANCELLED
                            )
                            conversationManager.addMessageToActive(cancelledMsg)
                        }
                        else -> {}
                    }
                }
            } catch (e: Exception) {
                _thinkingStatus.value = null
                val err = assistantMsg.copy(
                    content = "ALONE couldn't complete that request. Please try again.",
                    status = MessageStatus.ERROR
                )
                conversationManager.addMessageToActive(err)
            } finally {
                _isGenerating.value = false
                _thinkingStatus.value = null
                streamingMessageId = null
            }
        }
    }

    /**
     * Instantly halts active generation and closes Stone 1.0 stream cleanly.
     */
    fun cancel() {
        if (_isGenerating.value) {
            activeJob?.cancel()
            activeJob = null
            _isGenerating.value = false
            _thinkingStatus.value = null
            streamingMessageId?.let { id ->
                val convo = conversationManager.activeConversation.value
                val existing = convo.messages.find { it.id == id }
                if (existing != null) {
                    val stopped = existing.copy(
                        status = MessageStatus.CANCELLED,
                        content = if (existing.content.isBlank()) "[Generation stopped]" else existing.content
                    )
                    conversationManager.addMessageToActive(stopped)
                }
            }
            streamingMessageId = null
        }
    }

    /**
     * Regenerates the last assistant response using the current conversation context.
     */
    fun regenerate() {
        if (_isGenerating.value) return
        val convo = conversationManager.activeConversation.value
        val lastUser = convo.messages.findLast { it.role == MessageRole.USER } ?: return
        // Remove trailing assistant message if present
        val pruned = convo.messages.toMutableList()
        if (pruned.isNotEmpty() && pruned.last().role == MessageRole.ASSISTANT) {
            pruned.removeAt(pruned.lastIndex)
        }
        val updatedConvo = convo.copy(messages = pruned)
        sendMessage(lastUser.content, lastUser.attachments)
    }

    /**
     * Reads aloud the assistant message using ALONE's English + Telugu natural voice system.
     */
    fun readAloud(text: String) {
        if (text.isNotBlank()) {
            voiceManager.speak(text)
        }
    }

    fun stopSpeaking() {
        voiceManager.stop()
    }
}
