package com.alone.assistant.digital

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.sqrt

data class LocalRagChunk(
    val id: String,
    val uid: String,
    val chatSessionId: String,
    val query: String,
    val reply: String,
    val timestampMs: Long
)

/**
 * UID-scoped Cross-Chat RAG Memory Engine on Android.
 *
 * Persists conversation exchanges across separate chat sessions and retrieves
 * the most semantically relevant past memories using cosine token-vector similarity
 * so Google Antigravity Cloud Bridge and ALONE Digital AI Assistant maintain
 * seamless chat-to-chat continuity and adapt how result text is presented.
 */
class AloneRagConversationStore(context: Context) {

    companion object {
        private const val PREFS_NAME = "alone_cross_chat_rag_store"
        private const val KEY_MEMORIES_PREFIX = "rag_memories_"
        private const val MAX_CHUNKS_PER_UID = 80

        private val STOP_WORDS = setOf(
            "the", "and", "for", "that", "this", "with", "from", "your", "have", "what",
            "about", "into", "just", "like", "you", "are", "was", "were", "can", "will",
            "how", "when", "where", "who", "why", "please", "alone", "hey", "hi", "hello"
        )
    }

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun keyFor(uid: String?): String {
        val safeUid = uid?.trim()?.takeIf { it.isNotBlank() } ?: "local_default"
        return "$KEY_MEMORIES_PREFIX$safeUid"
    }

    fun getAllMemories(uid: String?): List<LocalRagChunk> {
        val raw = prefs.getString(keyFor(uid), null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        LocalRagChunk(
                            id = o.optString("id"),
                            uid = o.optString("uid"),
                            chatSessionId = o.optString("chat_session_id"),
                            query = o.optString("query"),
                            reply = o.optString("reply"),
                            timestampMs = o.optLong("ts")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun memoryCount(uid: String?): Int = getAllMemories(uid).size

    fun ingestTurn(uid: String?, chatSessionId: String, query: String, reply: String) {
        val cleanQ = query.trim()
        val cleanR = reply.trim()
        if (cleanQ.length < 3 || cleanR.length < 5) return

        val existing = getAllMemories(uid).toMutableList()
        existing.add(
            LocalRagChunk(
                id = java.util.UUID.randomUUID().toString(),
                uid = uid ?: "local_default",
                chatSessionId = chatSessionId,
                query = cleanQ.take(300),
                reply = cleanR.take(500),
                timestampMs = System.currentTimeMillis()
            )
        )
        val trimmed = if (existing.size > MAX_CHUNKS_PER_UID) {
            existing.takeLast(MAX_CHUNKS_PER_UID)
        } else existing

        val arr = JSONArray()
        trimmed.forEach { chunk ->
            arr.put(JSONObject().apply {
                put("id", chunk.id)
                put("uid", chunk.uid)
                put("chat_session_id", chunk.chatSessionId)
                put("query", chunk.query)
                put("reply", chunk.reply)
                put("ts", chunk.timestampMs)
            })
        }
        prefs.edit().putString(keyFor(uid), arr.toString()).apply()
    }

    /**
     * Retrieves top-K most relevant cross-chat memories for `query`.
     * Applies Retrieval Relevance Gate (RRG):
     * 1. Requires semantic similarity > 0.18 (zero or weak keyword overlap is strictly rejected).
     * 2. Recency boost only breaks ties among truly similar chunks (NEVER elevates zero-overlap memories).
     * 3. Entity isolation: Discards memories discussing different entities from the active query.
     */
    fun retrieveRelevantMemories(uid: String?, query: String, topK: Int = 4): List<LocalRagChunk> {
        val all = getAllMemories(uid)
        if (all.isEmpty()) return emptyList()

        val qVec = toVector(query)
        if (qVec.isEmpty()) return emptyList()

        val qLow = query.lowercase()
        val queryEntities = extractEntities(qLow)
        val now = System.currentTimeMillis().toDouble()

        val candidates = mutableListOf<Pair<LocalRagChunk, Double>>()

        for (chunk in all) {
            val docText = "${chunk.query} ${chunk.reply}".lowercase()
            val chunkEntities = extractEntities(docText)

            // Cross-entity contamination guard:
            // If the query targets a specific entity (e.g. Reliance, Japan, Spotify) and the chunk targets a different entity (e.g. Google) without overlap, reject!
            if (queryEntities.isNotEmpty() && chunkEntities.isNotEmpty()) {
                val hasEntityOverlap = queryEntities.any { it in chunkEntities }
                if (!hasEntityOverlap) {
                    continue // REJECT: Cross-entity contamination
                }
            }

            val docVec = toVector(docText)
            val sim = cosineSimilarity(qVec, docVec)

            // Strict Semantic Relevance Gate: Reject if sim < 0.18
            if (sim < 0.18) {
                continue // REJECT: Weak or zero relevance
            }

            val ageHours = ((now - chunk.timestampMs) / 3_600_000.0).coerceAtLeast(0.0)
            val recencyBonus = 0.05 / (1.0 + ageHours / 24.0)
            val finalScore = sim + recencyBonus
            candidates.add(chunk to finalScore)
        }

        return candidates
            .sortedByDescending { it.second }
            .take(topK)
            .map { it.first }
    }

    private fun extractEntities(text: String): Set<String> {
        val textLow = text.lowercase()
        val known = setOf(
            "google", "spotify", "reliance", "apple", "microsoft", "openai",
            "anthropic", "meta", "tesla", "amazon", "nvidia", "youtube", "github",
            "japan", "united states", "india", "tokyo", "us", "uk"
        )
        return known.filter { Regex("\\b$it\\b").containsMatchIn(textLow) }.toSet()
    }

    /**
     * Shapes raw LLM output into clean, conversational editorial result text suited for the minimal HUD.
     * Cleans markdown clutter and dangling empty list numbers (e.g. "\n2. \n" or trailing "\n2. ").
     */
    fun formatResultText(raw: String): String {
        return raw
            .replace(Regex("^#{1,6}\\s*", RegexOption.MULTILINE), "")
            .replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
            .replace(Regex("`([^`]+)`"), "$1")
            .replace(Regex("\\n{3,}"), "\n\n")
            .replace(Regex("\\n\\s*\\d+[\\.\\)]\\s*(?=\\n|$)"), "")
            .replace(Regex("\\n\\s*[-*•]\\s*(?=\\n|$)"), "")
            .trim()
    }

    private fun toVector(text: String): Map<String, Double> {
        val counts = mutableMapOf<String, Double>()
        Regex("[a-zA-Z0-9_]{2,}").findAll(text.lowercase()).forEach { match ->
            val tok = match.value
            if (tok !in STOP_WORDS) {
                counts[tok] = (counts[tok] ?: 0.0) + 1.0
            }
        }
        return counts
    }

    private fun cosineSimilarity(a: Map<String, Double>, b: Map<String, Double>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        a.forEach { (k, v) ->
            normA += v * v
            val bv = b[k]
            if (bv != null) dot += v * bv
        }
        b.values.forEach { v -> normB += v * v }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom > 0.0) dot / denom else 0.0
    }
}
