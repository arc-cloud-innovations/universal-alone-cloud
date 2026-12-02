package com.alone.assistant.digital

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class AloneSavedConversation(
    val id: String,
    val taskInput: String,
    val planMarkdown: String?,
    val finalSummary: String,
    val pdfPath: String?,
    val pdfFileName: String?,
    val pdfPageCount: Int,
    val modelName: String,
    val status: String,
    val latencyMs: Long,
    val timestampMs: Long
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("taskInput", taskInput)
        put("planMarkdown", planMarkdown ?: "")
        put("finalSummary", finalSummary)
        put("pdfPath", pdfPath ?: "")
        put("pdfFileName", pdfFileName ?: "")
        put("pdfPageCount", pdfPageCount)
        put("modelName", modelName)
        put("status", status)
        put("latencyMs", latencyMs)
        put("timestampMs", timestampMs)
    }

    companion object {
        fun fromJson(obj: JSONObject): AloneSavedConversation = AloneSavedConversation(
            id = obj.optString("id"),
            taskInput = obj.optString("taskInput"),
            planMarkdown = obj.optString("planMarkdown").takeIf { it.isNotBlank() },
            finalSummary = obj.optString("finalSummary"),
            pdfPath = obj.optString("pdfPath").takeIf { it.isNotBlank() },
            pdfFileName = obj.optString("pdfFileName").takeIf { it.isNotBlank() },
            pdfPageCount = obj.optInt("pdfPageCount", 1),
            modelName = obj.optString("modelName", "agy v1.5.17"),
            status = obj.optString("status", "COMPLETED"),
            latencyMs = obj.optLong("latencyMs", 0L),
            timestampMs = obj.optLong("timestampMs", System.currentTimeMillis())
        )
    }
}

/**
 * Persists past ALONE Digital AI Assistant conversations & generated PDF report references
 * so users can browse, reopen, copy, share, or delete any past conversation.
 */
class AloneDocumentHistoryStore(private val context: Context) {

    companion object {
        private const val PREFS_NAME = "alone_doc_history_prefs"
        private const val KEY_ITEMS = "saved_conversations_v1"
        private const val MAX_ITEMS = 60
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadAll(): List<AloneSavedConversation> {
        val raw = prefs.getString(KEY_ITEMS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val item = AloneSavedConversation.fromJson(arr.getJSONObject(i))
                    if (item.id.isNotBlank() && item.taskInput.isNotBlank()) {
                        add(item)
                    }
                }
            }.sortedByDescending { it.timestampMs }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun upsert(item: AloneSavedConversation): List<AloneSavedConversation> {
        val current = loadAll().filterNot { it.id == item.id }.toMutableList()
        current.add(0, item)
        val trimmed = current.take(MAX_ITEMS)
        saveList(trimmed)
        return trimmed
    }

    fun delete(id: String): List<AloneSavedConversation> {
        val current = loadAll()
        val target = current.firstOrNull { it.id == id }
        target?.pdfPath?.let { path ->
            try {
                File(path).takeIf { it.exists() }?.delete()
            } catch (_: Exception) {
            }
        }
        val remaining = current.filterNot { it.id == id }
        saveList(remaining)
        return remaining
    }

    private fun saveList(items: List<AloneSavedConversation>) {
        val arr = JSONArray()
        items.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(KEY_ITEMS, arr.toString()).apply()
    }

    fun buildShareText(item: AloneSavedConversation): String = buildString {
        appendLine("ALONE Digital AI Assistant")
        appendLine("Task: ${item.taskInput}")
        appendLine("Status: ${item.status} · Model: ${item.modelName}")
        appendLine()
        append(item.finalSummary)
    }.trim()

    fun copyToClipboard(item: AloneSavedConversation) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText("ALONE Conversation", buildShareText(item)))
        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
    }

    fun shareConversation(item: AloneSavedConversation) {
        val pdfFile = item.pdfPath?.let { File(it) }?.takeIf { it.exists() }
        if (pdfFile != null) {
            AlonePdfDocumentGenerator.sharePdf(context, pdfFile.absolutePath)
            return
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "ALONE: ${item.taskInput.take(60)}")
            putExtra(Intent.EXTRA_TEXT, buildShareText(item))
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Share Conversation").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }
}
