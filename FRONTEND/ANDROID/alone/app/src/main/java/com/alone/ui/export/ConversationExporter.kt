package com.alone.ui.export

import android.content.Context
import android.content.Intent
import com.alone.ui.chat.ChatMessage
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Handles exporting and sharing the ALONE conversation history
 * in clean Plain Text or structured JSON format.
 */
object ConversationExporter {

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())

    fun exportAsText(messages: List<ChatMessage>): String {
        val sb = StringBuilder()
        sb.append("========================================\n")
        sb.append("ALONE AI Chatbot — Conversation Transcript\n")
        sb.append("Exported: ${dateFormat.format(Date())}\n")
        sb.append("========================================\n\n")

        val validMessages = messages.filter {
            it.type != ChatMessage.MessageType.LOADING
        }

        for (msg in validMessages) {
            val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(msg.timestamp))
            val sender = when (msg.type) {
                ChatMessage.MessageType.USER -> "User ($timeStr)"
                ChatMessage.MessageType.ASSISTANT, ChatMessage.MessageType.STREAMING -> "ALONE AI ($timeStr)"
                ChatMessage.MessageType.IMAGE_RESPONSE -> "ALONE Image Generation ($timeStr)"
                ChatMessage.MessageType.WEBSITE_CARD -> "ALONE Web Card ($timeStr)"
                ChatMessage.MessageType.RESULT_CARD -> "ALONE Result Card ($timeStr)"
                ChatMessage.MessageType.LOADING -> continue
            }

            sb.append("[$sender]:\n")
            if (msg.type == ChatMessage.MessageType.WEBSITE_CARD) {
                sb.append("Title: ${msg.websiteTitle ?: "Website"}\n")
                sb.append("URL: ${msg.websiteUrl ?: ""}\n")
            } else if (msg.type == ChatMessage.MessageType.RESULT_CARD) {
                val res = msg.result
                if (res != null) {
                    sb.append("${res.title}\n")
                    if (res.summary.isNotBlank()) sb.append("${res.summary}\n")
                    res.items.forEach { item ->
                        sb.append(" • ${item.title}: ${item.subtitle ?: item.details ?: ""}\n")
                    }
                } else {
                    sb.append("${msg.text}\n")
                }
            } else {
                sb.append("${msg.text}\n")
            }
            sb.append("\n----------------------------------------\n\n")
        }

        return sb.toString()
    }

    fun exportAsJson(messages: List<ChatMessage>): String {
        val root = JSONObject()
        root.put("app", "ALONE AI")
        root.put("exportedAt", dateFormat.format(Date()))

        val jsonArray = JSONArray()
        val validMessages = messages.filter {
            it.type != ChatMessage.MessageType.LOADING
        }

        for (msg in validMessages) {
            val obj = JSONObject()
            obj.put("id", msg.id)
            obj.put("type", msg.type.name)
            obj.put("text", msg.text)
            obj.put("timestamp", msg.timestamp)
            msg.websiteTitle?.let { obj.put("websiteTitle", it) }
            msg.websiteUrl?.let { obj.put("websiteUrl", it) }
            msg.websiteDomain?.let { obj.put("websiteDomain", it) }
            msg.result?.let { res ->
                val resObj = JSONObject()
                resObj.put("title", res.title)
                resObj.put("summary", res.summary)
                resObj.put("source", res.source)
                val itemsArr = JSONArray()
                res.items.forEach { item ->
                    val itObj = JSONObject()
                    itObj.put("title", item.title)
                    item.subtitle?.let { itObj.put("subtitle", it) }
                    item.details?.let { itObj.put("details", it) }
                    itemsArr.put(itObj)
                }
                resObj.put("items", itemsArr)
                obj.put("resultCard", resObj)
            }
            jsonArray.put(obj)
        }
        root.put("messages", jsonArray)
        return root.toString(2)
    }

    fun shareConversation(context: Context, messages: List<ChatMessage>, asJson: Boolean = false) {
        val content = if (asJson) exportAsJson(messages) else exportAsText(messages)
        val title = if (asJson) "ALONE Chat (JSON)" else "ALONE Chat Transcript"

        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = if (asJson) "application/json" else "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, content)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        val chooser = Intent.createChooser(sendIntent, "Export ALONE Conversation").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
