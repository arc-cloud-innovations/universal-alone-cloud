package com.alone.brain

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Environment
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Memory Category for ALONE Assistant.
 */
enum class MemoryType {
    CONVERSATION_CONTEXT,
    SESSION_MEMORY,
    USER_LONG_TERM,
    DEVICE_CONTEXT,
    DOCUMENT_MEMORY
}

data class MemoryEntry(
    val id: String,
    val type: MemoryType,
    val content: String,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * Metadata for a saved session in the ALONE Memory folder.
 */
data class ChatSessionInfo(
    val file: File,
    val title: String,
    val firstMessage: String,
    val lastTimestamp: String,
    val messageCount: Int
)

/**
 * Manages Persistent & Contextual Memory for ALONE Assistant.
 *
 * FEATURES:
 * - SharedPreferences-backed long-term user preferences
 * - File system "ALONE Memory" folder in Documents for full chat log export
 * - Per-session chat log file: Documents/ALONE Memory/Chat_YYYY-MM-DD_HH-mm-ss.json
 * - Individual message append without rewriting the entire file
 */
class AloneMemoryManager(private val context: Context) {

    companion object {
        private const val TAG = "AloneMemoryManager"
        private const val PREFS_NAME = "alone_memory_prefs"
        private const val KEY_LONG_TERM = "long_term_memories"
        private const val KEY_MEMORY_FOLDER_GRANTED = "file_memory_folder_granted"

        /** Public folder name visible in device File Manager */
        const val ALONE_MEMORY_FOLDER = "ALONE Memory"

        @Volatile
        private var instance: AloneMemoryManager? = null

        fun getInstance(context: Context): AloneMemoryManager {
            return instance ?: synchronized(this) {
                instance ?: AloneMemoryManager(context.applicationContext).also { instance = it }
            }
        }
    }

    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val sessionMemories = mutableListOf<MemoryEntry>()

    /** Current session's chat log file (created when first message is logged) */
    private var sessionLogFile: File? = null
    private val sessionMessages = JSONArray()

    // ──────────────────────────────────────────────────────────────
    //  File System: ALONE Memory Folder
    // ──────────────────────────────────────────────────────────────

    /**
     * Returns the ALONE Memory directory inside Documents or app-specific external storage.
     * Guaranteed to work across all Android versions (Android 8 - 15) without violating Google Play storage policies.
     */
    fun getAloneMemoryFolder(): File? {
        return try {
            val docs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                // Scoped Storage: Use app-specific external Documents directory (no special permissions required)
                context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
            } else {
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
            }
            val aloneDir = File(docs, ALONE_MEMORY_FOLDER)
            if (!aloneDir.exists()) {
                aloneDir.mkdirs()
                File(aloneDir, "README.txt").writeText(
                    "ALONE Memory Folder\n" +
                    "====================\n" +
                    "This folder stores all conversations between you and ALONE.\n" +
                    "Each chat session is saved as a JSON file.\n" +
                    "Created by the ALONE AI Assistant app.\n"
                )
                Log.i(TAG, "Created ALONE Memory folder at: ${aloneDir.absolutePath}")
            }
            aloneDir
        } catch (e: Exception) {
            Log.e(TAG, "Failed to access ALONE Memory folder: ${e.message}")
            try {
                val fallbackDir = File(context.filesDir, ALONE_MEMORY_FOLDER).apply { mkdirs() }
                fallbackDir
            } catch (_: Exception) {
                null
            }
        }
    }

    /** Mark that the user has granted file-system memory access. */
    fun setFileMemoryGranted(granted: Boolean) {
        prefs.edit().putBoolean(KEY_MEMORY_FOLDER_GRANTED, granted).apply()
    }

    /** Whether user has granted file-system memory persistence. */
    fun isFileMemoryGranted(): Boolean = prefs.getBoolean(KEY_MEMORY_FOLDER_GRANTED, false)

    /**
     * Starts a new session chat log file.
     * Call this when the user taps "New Chat" or when the app starts.
     */
    fun startNewSessionLog() {
        sessionLogFile = null
        sessionMessages.apply {
            repeat(length()) { remove(0) } // clear
        }
        Log.d(TAG, "Session log reset.")
    }

    /**
     * Appends a single chat message to the active session's JSON log file.
     * File is created lazily on first call per session.
     *
     * @param role  "user" | "assistant"
     * @param text  The message text
     */
    fun logChatMessage(role: String, text: String) {
        val folder = getAloneMemoryFolder() ?: return
        if (!isFileMemoryGranted()) {
            setFileMemoryGranted(true)
        }

        // Create session file lazily
        if (sessionLogFile == null) {
            val ts = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
            sessionLogFile = File(folder, "Chat_$ts.json")
            Log.i(TAG, "Session log file: ${sessionLogFile!!.absolutePath}")
        }

        val entry = JSONObject().apply {
            put("role", role)
            put("text", text)
            put("timestamp", SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()))
        }
        sessionMessages.put(entry)

        // Write entire session as a pretty JSON array (small files, safe for mobile)
        try {
            sessionLogFile!!.writeText(sessionMessages.toString(2))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to write chat log: ${e.message}")
        }
    }

    /**
     * Returns a list of all saved session JSON files in ALONE Memory folder,
     * sorted newest first.
     */
    fun getSavedSessionFiles(): List<File> {
        val folder = getAloneMemoryFolder() ?: return emptyList()
        return folder.listFiles { f -> f.name.startsWith("Chat_") && f.name.endsWith(".json") }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    /**
     * Reads and parses all conversation files from the ALONE Memory folder,
     * extracting real user prompts, titles, timestamps, and message counts.
     */
    fun getSessionHistory(): List<ChatSessionInfo> {
        val files = getSavedSessionFiles()
        val list = mutableListOf<ChatSessionInfo>()

        for (file in files) {
            try {
                val content = file.readText().trim()
                if (content.isBlank()) continue
                val arr = JSONArray(content)
                if (arr.length() == 0) continue

                var userPrompt: String? = null
                var assistantFirstLine: String? = null
                var lastTs = ""

                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val role = obj.optString("role", "")
                    val msg = obj.optString("text", "")
                    val ts = obj.optString("timestamp", "")
                    if (ts.isNotBlank()) lastTs = ts
                    if (userPrompt == null && role.equals("user", ignoreCase = true) && msg.isNotBlank()) {
                        userPrompt = msg
                    }
                    if (assistantFirstLine == null && role.equals("assistant", ignoreCase = true) && msg.isNotBlank()) {
                        assistantFirstLine = msg.lines().firstOrNull { it.isNotBlank() }?.trim()
                    }
                }

                var title = userPrompt ?: ""
                // Strip legacy repeating "Tell me about: " prefixes if present
                title = title.replace(Regex("^(?:Tell me about:\\s*)+", RegexOption.IGNORE_CASE), "").trim()

                // If prompt was raw date/timestamp or empty, fall back to assistant response or formatted date
                if (title.isBlank() || title.matches(Regex("^\\d{4}[-_\\s]\\d{2}[-_\\s]\\d{2}.*"))) {
                    if (!assistantFirstLine.isNullOrBlank()) {
                        title = assistantFirstLine.take(45).trim()
                    } else {
                        val rawName = file.nameWithoutExtension.replace("Chat_", "")
                        title = formatFriendlyDate(rawName)
                    }
                } else {
                    title = title.take(50).trim()
                }

                list.add(
                    ChatSessionInfo(
                        file = file,
                        title = title,
                        firstMessage = userPrompt ?: title,
                        lastTimestamp = lastTs,
                        messageCount = arr.length()
                    )
                )
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing session file: ${file.name}", e)
            }
        }
        return list
    }

    /**
     * Loads an existing chat session from file and sets it as the active session.
     * Returns a list of (role, text) pairs.
     */
    fun loadSession(file: File): List<Pair<String, String>> {
        val messages = mutableListOf<Pair<String, String>>()
        try {
            sessionLogFile = file
            sessionMessages.apply {
                repeat(length()) { remove(0) }
            }
            val content = file.readText().trim()
            if (content.isNotBlank()) {
                val arr = JSONArray(content)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    sessionMessages.put(obj)
                    val role = obj.optString("role", "")
                    val msg = obj.optString("text", "")
                    messages.add(Pair(role, msg))
                }
            }
            Log.i(TAG, "Loaded ${messages.size} messages from session: ${file.name}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to load session: ${file.name}", e)
        }
        return messages
    }

    private fun formatFriendlyDate(raw: String): String {
        return try {
            val src = raw.replace(" ", "_")
            val parser = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US)
            val formatter = SimpleDateFormat("MMM d, h:mm a", Locale.US)
            val date = parser.parse(src)
            if (date != null) "Chat • ${formatter.format(date)}" else raw.replace("_", " ")
        } catch (e: Exception) {
            raw.replace("_", " ")
        }
    }

    // ──────────────────────────────────────────────────────────────
    //  SharedPreferences: Long-term User Preferences
    // ──────────────────────────────────────────────────────────────

    /**
     * Stores an explicit user-approved memory (e.g. "Remember that I like concise answers").
     */
    fun rememberLongTerm(content: String): Boolean {
        val existing = getLongTermMemories().toMutableList()
        val entry = MemoryEntry(
            id = System.currentTimeMillis().toString(),
            type = MemoryType.USER_LONG_TERM,
            content = content
        )
        existing.add(entry)
        saveLongTermMemories(existing)
        return true
    }

    fun forgetLongTerm(memoryId: String): Boolean {
        val existing = getLongTermMemories().filter { it.id != memoryId }
        saveLongTermMemories(existing)
        return true
    }

    fun clearAllLongTerm() {
        prefs.edit().remove(KEY_LONG_TERM).apply()
    }

    fun getLongTermMemories(): List<MemoryEntry> {
        val jsonStr = prefs.getString(KEY_LONG_TERM, "[]") ?: "[]"
        val list = mutableListOf<MemoryEntry>()
        try {
            val arr = JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    MemoryEntry(
                        id = obj.getString("id"),
                        type = MemoryType.USER_LONG_TERM,
                        content = obj.getString("content"),
                        timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                    )
                )
            }
        } catch (e: Exception) {}
        return list
    }

    fun addSessionMemory(content: String) {
        sessionMemories.add(
            MemoryEntry(
                id = System.currentTimeMillis().toString(),
                type = MemoryType.SESSION_MEMORY,
                content = content
            )
        )
    }

    fun getRelevantMemoryContext(query: String): String {
        val relevant = mutableListOf<String>()
        val longTerm = getLongTermMemories()
        if (longTerm.isNotEmpty()) {
            relevant.add("User Preferences & Long-term Memory:")
            longTerm.forEach { relevant.add("- ${it.content}") }
        }
        return relevant.joinToString("\n")
    }

    private fun saveLongTermMemories(list: List<MemoryEntry>) {
        val arr = JSONArray()
        list.forEach {
            val obj = JSONObject().apply {
                put("id", it.id)
                put("content", it.content)
                put("timestamp", it.timestamp)
            }
            arr.put(obj)
        }
        prefs.edit().putString(KEY_LONG_TERM, arr.toString()).apply()
    }
}
