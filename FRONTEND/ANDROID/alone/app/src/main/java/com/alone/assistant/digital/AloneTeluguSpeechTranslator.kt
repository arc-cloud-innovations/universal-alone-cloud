package com.alone.assistant.digital

import android.util.Log
import com.alone.voice.SpeechTextNormalizer
import com.alone.voice.VoiceLanguageDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

/**
 * Translates English assistant responses, summaries, and displayed text into natural Telugu
 * script (తెలుగు) for ALONE Digital AI Assistant's Telugu Text-to-Speech (te-IN) playback.
 *
 * Uses:
 * 1. Fast script detection (skips translation when text is already predominantly Telugu).
 * 2. Instant offline phrase dictionary for common ALONE Digital Assistant & Antigravity prompts.
 * 3. Bounded-timeout cloud translation with an in-memory cache and graceful fallback.
 */
object AloneTeluguSpeechTranslator {

    private const val TAG = "AloneTeluguTTS"
    private const val MAX_TTS_CHARS = 900

    private val translationCache = ConcurrentHashMap<String, String>()

    private val exactPhraseTranslations = mapOf(
        "ready, sir. tap proceed to send your greeting." to
            "సిద్ధంగా ఉన్నాను సర్. మీ గ్రీటింగ్ పంపడానికి ప్రొసీడ్ నొక్కండి.",
        "inspecting the workspace to prepare your implementation plan, sir." to
            "మీ అమలు ప్రణాళికను సిద్ధం చేయడానికి వర్క్‌స్పేస్‌ను పరిశీలిస్తున్నాను సర్.",
        "mac host is currently offline, sir. tap cloud run to execute via alone brain, or proceed to queue for your mac." to
            "మ్యాక్ హోస్ట్ ప్రస్తుతం ఆఫ్‌లైన్‌లో ఉంది సర్. ఎలోన్ బ్రెయిన్ ద్వారా అమలు చేయడానికి క్లౌడ్ రన్ నొక్కండి, లేదా మ్యాక్ కోసం క్యూలో ఉంచడానికి ప్రొసీడ్ నొక్కండి.",
        "plan ready, sir. tap proceed to execute, or reject to cancel." to
            "ప్లాన్ సిద్ధంగా ఉంది సర్. అమలు చేయడానికి ప్రొసీడ్ నొక్కండి, లేదా రద్దు చేయడానికి రిజెక్ట్ నొక్కండి.",
        "plan approved, sir. executing the planned steps now." to
            "ప్లాన్ ఆమోదించబడింది సర్. ఇప్పుడు నిర్ణయించిన దశలను అమలు చేస్తున్నాను.",
        "understood, sir. plan cancelled without executing." to
            "అర్థమైంది సర్. అమలు చేయకుండానే ప్లాన్ రద్దు చేశాను.",
        "approved, sir. resuming execution." to
            "ఆమోదించబడింది సర్. అమలును కొనసాగిస్తున్నాను.",
        "rejected, sir. task cancelled." to
            "తిరస్కరించబడింది సర్. టాస్క్ రద్దు చేయబడింది.",
        "i could not submit your approval decision, sir." to
            "మీ ఆమోద నిర్ణయాన్ని పంపలేకపోయాను సర్.",
        "task cancelled, sir." to
            "టాస్క్ రద్దు చేయబడింది సర్.",
        "i encountered an issue, sir. the task did not complete successfully." to
            "ఒక సమస్య ఎదురైంది సర్. టాస్క్ విజయవంతంగా పూర్తి కాలేదు.",
        "i apologize, sir, but i could not connect to the antigravity bridge." to
            "క్షమించండి సర్, యాంటీగ్రావిటీ బ్రిడ్జ్‌కు కనెక్ట్ కాలేకపోయాను.",
        "alone neural core overdrive active. google antigravity cloud bridge primed at maximum responsiveness." to
            "ఎలోన్ న్యూరల్ కోర్ ఓవర్‌డ్రైవ్ యాక్టివ్‌గా ఉంది. గూగుల్ యాంటీగ్రావిటీ క్లౌడ్ బ్రిడ్జ్ పూర్తి వేగంతో సిద్ధంగా ఉంది."
    )

    /**
     * Returns true when the text already contains Telugu script as its primary spoken content.
     */
    fun isAlreadyTelugu(text: String): Boolean {
        if (text.isBlank()) return false
        var teluguCount = 0
        var latinCount = 0
        for (c in text) {
            when {
                VoiceLanguageDetector.isTeluguChar(c) -> teluguCount++
                VoiceLanguageDetector.isLatinChar(c) -> latinCount++
            }
        }
        return teluguCount > 0 && (latinCount == 0 || teluguCount >= latinCount)
    }

    /**
     * Cleans markdown, code blocks, links, and long path noise into speakable prose.
     */
    fun prepareForSpeechTranslation(rawText: String): String {
        val cleanSummary = AloneRichTextStyler.extractCleanFinalSummary(rawText)
        val normalized = SpeechTextNormalizer.normalize(cleanSummary)
            .replace(Regex("""file:///[^\s)]+"""), "")
            .replace(Regex("""(?:/Users/[^\s]+|(?:FRONTEND|BACKEND|DATABASE)/[^\s]+)"""), "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
        return if (normalized.length > MAX_TTS_CHARS) {
            normalized.take(MAX_TTS_CHARS).substringBeforeLast(' ').ifBlank { normalized.take(MAX_TTS_CHARS) }
        } else {
            normalized
        }
    }

    /**
     * Translates English (or mixed) text to Telugu script for natural Telugu TTS synthesis.
     * Runs safely on IO and falls back gracefully if offline.
     */
    suspend fun translateToTelugu(
        rawText: String,
        translatorOverride: ((String) -> String?)? = null
    ): String {
        val prepared = prepareForSpeechTranslation(rawText)
        if (prepared.isBlank()) return ""
        if (isAlreadyTelugu(prepared)) return prepared

        val cacheKey = prepared.lowercase()
        translationCache[cacheKey]?.let { return it }

        exactPhraseTranslations[cacheKey]?.let { matched ->
            translationCache[cacheKey] = matched
            return matched
        }

        // Dynamic pattern match for step-count plan prompt
        Regex("""plan ready, sir\. i've inspected the workspace and prepared (\d+) steps\..*""", RegexOption.IGNORE_CASE)
            .matchEntire(prepared)?.let { m ->
                val count = m.groupValues[1]
                val localized = "ప్లాన్ సిద్ధంగా ఉంది సర్. వర్క్‌స్పేస్‌ను పరిశీలించి $count దశలను సిద్ధం చేశాను. అమలు చేయడానికి ప్రొసీడ్ నొక్కండి, లేదా రద్దు చేయడానికి రిజెక్ట్ నొక్కండి."
                translationCache[cacheKey] = localized
                return localized
            }

        val translated = withContext(Dispatchers.IO) {
            try {
                translatorOverride?.invoke(prepared) ?: fetchGoogleTranslateEnToTe(prepared)
            } catch (e: Exception) {
                Log.w(TAG, "Telugu translation fallback used: ${e.message}")
                null
            }
        }

        val finalResult = translated?.trim()?.takeIf { it.isNotBlank() } ?: prepared
        if (translated != null && finalResult.isNotBlank()) {
            if (translationCache.size > 150) {
                translationCache.clear()
            }
            translationCache[cacheKey] = finalResult
        }
        return finalResult
    }

    internal fun parseGoogleTranslateJson(body: String): String? {
        return try {
            val root = JSONArray(body)
            val sentences = root.optJSONArray(0) ?: return null
            val sb = StringBuilder()
            for (i in 0 until sentences.length()) {
                val seg = sentences.optJSONArray(i) ?: continue
                val piece = seg.optString(0, "")
                if (piece.isNotBlank()) {
                    sb.append(piece)
                }
            }
            sb.toString().trim().takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchGoogleTranslateEnToTe(text: String): String? {
        val encoded = URLEncoder.encode(text, "UTF-8")
        val endpoint = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=en&tl=te&dt=t&q=$encoded"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 3500
            readTimeout = 4500
            setRequestProperty("User-Agent", "Mozilla/5.0")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            if (conn.responseCode in 200..299) {
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                parseGoogleTranslateJson(body)
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }
}
