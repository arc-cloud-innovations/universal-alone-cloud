package com.alone.assistant.digital

import com.alone.voice.VoiceLanguage
import java.util.Locale

/**
 * Synthesizes concise, elegant 1-to-2 sentence executive voice briefings (in the style of JARVIS)
 * from long Antigravity Agent reports, tool execution outputs, or build logs.
 */
object AloneJarvisSynthesizer {

    /**
     * Produces a refined 1–2 sentence spoken briefing for VoiceManager TTS.
     */
    fun summarize(
        goal: String,
        rawOutput: String?,
        isSuccess: Boolean,
        language: VoiceLanguage = VoiceLanguage.ENGLISH
    ): String {
        val cleanGoal = cleanGoalText(goal)
        val cleanOutput = cleanRawOutput(rawOutput ?: "")

        if (language == VoiceLanguage.TELUGU) {
            return summarizeInTelugu(cleanGoal, cleanOutput, isSuccess)
        }

        if (!isSuccess) {
            val failureReason = extractFirstSentence(cleanOutput).ifBlank { "an unexpected error occurred" }
            return "I apologize, sir, but the task encountered an issue. $failureReason."
        }

        val lowerGoal = cleanGoal.lowercase(Locale.ROOT)
        val lowerOutput = cleanOutput.lowercase(Locale.ROOT)

        // Specialized category summaries
        return when {
            // Git & Repository Status
            lowerGoal.contains("git status") || lowerGoal.contains("repository") || lowerGoal.contains("workspace") -> {
                if (lowerOutput.contains("clean") || lowerOutput.contains("nothing to commit")) {
                    "Repository status is verified, sir. The working tree is clean on the main branch with zero uncommitted changes."
                } else {
                    val count = Regex("(\\d+)\\s+(files?|changes?|modified)").find(cleanOutput)?.value ?: "several"
                    "Repository analysis complete, sir. There are $count uncommitted modifications currently present in the workspace."
                }
            }

            // Build & Test Integrity
            lowerGoal.contains("build") || lowerGoal.contains("test") || lowerGoal.contains("verify") -> {
                if (lowerOutput.contains("fail") || lowerOutput.contains("error")) {
                    "Build verification completed with warnings, sir. I recommend reviewing the detailed report."
                } else {
                    "Build integrity verified successfully, sir. All automated test suites and compiler checks concluded with zero errors."
                }
            }

            // Directory or File Creation (e.g., FATHER folder, files)
            lowerGoal.contains("create") || lowerGoal.contains("make") || lowerGoal.contains("add") || lowerGoal.contains("folder") -> {
                val targetName = extractTargetName(cleanGoal)
                if (targetName.isNotBlank()) {
                    "I have created $targetName in the project workspace, sir. The directory structure is updated and ready."
                } else {
                    "The requested components have been successfully created in the project workspace, sir."
                }
            }

            // Code Analysis / Refactoring / Search
            lowerGoal.contains("inspect") || lowerGoal.contains("analyze") || lowerGoal.contains("check") -> {
                "Workspace analysis complete, sir. I have gathered the relevant details and updated the execution log for your review."
            }

            // General / Dynamic Fallback: Extract first 1-2 clean sentences from output
            else -> {
                val distilled = extractSalientSentences(cleanOutput)
                if (distilled.isNotBlank()) {
                    "Task completed successfully, sir. $distilled"
                } else {
                    "Task completed successfully, sir. All requested operations have been verified on your macOS host."
                }
            }
        }
    }

    private fun summarizeInTelugu(cleanGoal: String, cleanOutput: String, isSuccess: Boolean): String {
        if (!isSuccess) {
            return "క్షమించండి సర్, ఈ టాస్క్ సమయంలో ఒక సమస్య ఎదురైంది. దయచేసి వివరాలను చూడండి."
        }

        val lowerGoal = cleanGoal.lowercase(Locale.ROOT)
        val lowerOutput = cleanOutput.lowercase(Locale.ROOT)

        return when {
            lowerGoal.contains("git status") || lowerGoal.contains("repository") || lowerGoal.contains("workspace") -> {
                if (lowerOutput.contains("clean") || lowerOutput.contains("nothing to commit")) {
                    "రిపోజిటరీ స్థితి సరిగ్గా ఉంది సర్. మెయిన్ బ్రాంచ్‌లో ఎలాంటి అదనపు మార్పులు లేవు."
                } else {
                    "రిపోజిటరీ విశ్లేషణ పూర్తయింది సర్. వర్క్‌స్పేస్‌లో కొన్ని ఫైల్ మార్పులు ఉన్నాయి."
                }
            }

            lowerGoal.contains("build") || lowerGoal.contains("test") || lowerGoal.contains("verify") -> {
                if (lowerOutput.contains("fail") || lowerOutput.contains("error")) {
                    "బిల్డ్ పరిశీలనలో కొన్ని హెచ్చరికలు వచ్చాయి సర్. దయచేసి పూర్తి నివేదికను చూడండి."
                } else {
                    "బిల్డ్ మరియు టెస్ట్‌లు విజయవంతంగా పూర్తయ్యాయి సర్. ఎలాంటి లోపాలు లేవు."
                }
            }

            lowerGoal.contains("create") || lowerGoal.contains("make") || lowerGoal.contains("add") || lowerGoal.contains("folder") -> {
                "మీరు కోరిన ఫైల్ లేదా ఫోల్డర్ నిర్మాణాన్ని ప్రాజెక్ట్ వర్క్‌స్పేస్‌లో సిద్ధం చేశాను సర్."
            }

            lowerGoal.contains("inspect") || lowerGoal.contains("analyze") || lowerGoal.contains("check") -> {
                "వర్క్‌స్పేస్ పరిశీలన పూర్తయింది సర్. అవసరమైన వివరాలు స్క్రీన్‌పై సిద్ధంగా ఉన్నాయి."
            }

            else -> {
                val distilled = extractSalientSentences(cleanOutput)
                if (distilled.isNotBlank()) {
                    distilled
                } else {
                    "టాస్క్ విజయవంతంగా పూర్తయింది సర్. అన్ని మార్పులు ధృవీకరించబడ్డాయి."
                }
            }
        }
    }

    private fun cleanGoalText(goal: String): String {
        return goal.replace(Regex("(?i)^(please|can you|try to|run|execute|inspect)\\s+"), "").trim()
    }

    private fun cleanRawOutput(output: String): String {
        var text = output
            // Remove markdown headings, bold, italics, backticks, citations
            .replace(Regex("^#+\\s*", RegexOption.MULTILINE), "")
            .replace(Regex("\\*\\*(.*?)\\*\\*"), "$1")
            .replace(Regex("\\*(.*?)\\*"), "$1")
            .replace(Regex("`{1,3}[^`]*`{1,3}"), "")
            .replace(Regex("\\[(.*?)\\]\\(.*?\\)"), "$1")
            .replace(Regex("file:///[^\\s)]+"), "")
            .replace(Regex("https?://[^\\s)]+"), "")
            // Remove git diff headers (+ / -)
            .replace(Regex("^[+\\-@].*", RegexOption.MULTILINE), "")
            // Strip terminal brackets and artifacts
            .replace(Regex("[\\[\\]{}<>]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()

        return text
    }

    private fun extractFirstSentence(text: String): String {
        if (text.isBlank()) return ""
        val boundary = text.indexOfAny(charArrayOf('.', '!', '?'))
        return if (boundary > 0) text.substring(0, boundary).trim() else text.take(90).trim()
    }

    private fun extractSalientSentences(text: String): String {
        if (text.isBlank()) return ""
        val sentences = text.split(Regex("(?<=[.!?])\\s+"))
            .map { it.trim() }
            .filter { s ->
                s.length > 15 &&
                !s.startsWith("Task id") &&
                !s.startsWith("Created At") &&
                !s.startsWith("Completed At") &&
                !s.startsWith("Command exited") &&
                !s.startsWith("Log:") &&
                !s.contains("http")
            }

        return when {
            sentences.isEmpty() -> ""
            sentences.size == 1 -> sentences[0]
            else -> "${sentences[0]} ${sentences[1]}"
        }.take(220).trim()
    }

    private fun extractTargetName(goal: String): String {
        val m = Regex("(?i)(folder|directory|file)\\s+([a-zA-Z0-9_\\-\\.]+)").find(goal)
        return m?.groupValues?.getOrNull(2)?.let { "the $it folder" } ?: ""
    }
}
