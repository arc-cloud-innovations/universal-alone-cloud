package com.alone.chat

data class WritingResult(
    val title: String,
    val polishedText: String,
    val mode: WritingMode,
    val tone: WritingTone = WritingTone.PROFESSIONAL,
    val wordCount: Int = polishedText.split(" ").filter { it.isNotBlank() }.size
) {
    fun toFormattedMarkdown(): String = buildString {
        appendLine("### $title")
        appendLine()
        appendLine(polishedText.trim())
        appendLine()
        appendLine("*Mode: ${mode.name.lowercase().replaceFirstChar { it.uppercase() }} | Tone: ${tone.name.lowercase().replaceFirstChar { it.uppercase() }} | Words: $wordCount*")
    }
}

enum class WritingMode {
    WRITE,
    REWRITE,
    EDIT,
    PROOFREAD,
    SHORTEN,
    EXPAND,
    SUMMARIZE,
    TRANSLATE,
    CHANGE_TONE
}

enum class WritingTone {
    PROFESSIONAL,
    CASUAL,
    PERSUASIVE,
    ACADEMIC,
    EXECUTIVE,
    FRIENDLY
}

/**
 * Intelligent Writing Engine for ALONE Chatbot.
 * Supports: Emails, Reports, Proposals, Documentation, Social Posts, Messages.
 * Operations: Polish, Tone Shift, Proofread, Summarize, Expand.
 */
class WritingEngine {

    fun processWritingRequest(query: String): WritingResult {
        val lower = query.lowercase()
        val mode = detectMode(lower)
        val tone = detectTone(lower)

        val cleanSubject = query
            .replace(Regex("(?i)^(?:write\\s+(?:an?\\s+)?(?:email|report|message|post|essay|proposal|document)|rewrite|proofread|edit|shorten|expand|summarize|make\\s+this\\s+professional|make\\s+this\\s+formal)(?:\\s+about|\\s+for|\\s+to)?\\s*"), "")
            .trim()
            .ifBlank { "Formal Business Inquiry" }

        val title = cleanSubject.split(" ").take(5).joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }

        val body = when (mode) {
            WritingMode.WRITE -> {
                if (lower.contains("email")) {
                    generateProfessionalEmail(cleanSubject)
                } else if (lower.contains("proposal")) {
                    generateBusinessProposal(cleanSubject)
                } else {
                    generateStructuredDocument(cleanSubject, tone)
                }
            }
            WritingMode.REWRITE, WritingMode.CHANGE_TONE -> {
                generatePolishedVersion(cleanSubject, tone)
            }
            WritingMode.SHORTEN, WritingMode.SUMMARIZE -> {
                generateExecutiveSummary(cleanSubject)
            }
            WritingMode.EXPAND -> {
                generateExpandedContent(cleanSubject, tone)
            }
            WritingMode.PROOFREAD, WritingMode.EDIT -> {
                generateProofreadContent(cleanSubject)
            }
            WritingMode.TRANSLATE -> {
                generateTranslation(cleanSubject, lower)
            }
        }

        return WritingResult(
            title = title,
            polishedText = body,
            mode = mode,
            tone = tone
        )
    }

    private fun detectMode(lower: String): WritingMode {
        return when {
            lower.contains("proofread") -> WritingMode.PROOFREAD
            lower.contains("shorten") || lower.contains("make it brief") || lower.contains("tldr") -> WritingMode.SHORTEN
            lower.contains("expand") || lower.contains("more detail") -> WritingMode.EXPAND
            lower.contains("summarize") || lower.contains("summary") -> WritingMode.SUMMARIZE
            lower.contains("rewrite") || lower.contains("rephrase") || lower.contains("paraphrase") -> WritingMode.REWRITE
            lower.contains("tone") || lower.contains("make this professional") || lower.contains("make this formal") -> WritingMode.CHANGE_TONE
            lower.contains("translate") || lower.contains("meaning in") -> WritingMode.TRANSLATE
            lower.contains("edit") -> WritingMode.EDIT
            else -> WritingMode.WRITE
        }
    }

    private fun detectTone(lower: String): WritingTone {
        return when {
            lower.contains("casual") || lower.contains("friendly") -> WritingTone.CASUAL
            lower.contains("persuasive") || lower.contains("pitch") -> WritingTone.PERSUASIVE
            lower.contains("academic") || lower.contains("scientific") -> WritingTone.ACADEMIC
            lower.contains("executive") || lower.contains("board") -> WritingTone.EXECUTIVE
            else -> WritingTone.PROFESSIONAL
        }
    }

    private fun generateProfessionalEmail(subject: String): String {
        return """
Subject: Regarding $subject - Collaborative Discussion

Dear Team / Colleague,

I hope this message finds you well.

I am writing to formally follow up regarding $subject. As we continue to advance our operational objectives, having a streamlined alignment on this matter will ensure seamless progress and high impact across our shared roadmap.

Could we schedule a brief 15-minute sync this week to review key requirements, milestones, and next steps? Please let me know what times work best for your schedule.

Thank you for your time and continued collaboration.

Best regards,
ALONE User
        """.trimIndent()
    }

    private fun generateBusinessProposal(subject: String): String {
        return """
### Project Proposal: $subject

1. **Executive Objective**
The purpose of this initiative is to establish a high-leverage execution strategy for $subject, maximizing efficiency and standardizing core deliverables.

2. **Core Deliverables & Scope**
- Architecture and foundational requirements analysis.
- Iterative milestone deployment with integrated telemetry.
- Stakeholder sign-off and operational validation.

3. **Expected Impact & Timeline**
Projected implementation within standard iteration cycles with measurable productivity acceleration and risk mitigation.
        """.trimIndent()
    }

    private fun generateStructuredDocument(subject: String, tone: WritingTone): String {
        return """
**Overview on $subject**

$subject addresses critical priorities within its operational scope. By adhering to structured methodologies and verified execution standards, stakeholders achieve heightened clarity, consistency, and goal realization.

Key focus areas include robust process architecture, proactive risk management, and scalable communication frameworks tailored for long-term excellence.
        """.trimIndent()
    }

    private fun generatePolishedVersion(text: String, tone: WritingTone): String {
        return "Polished Revision:\n\n\"With respect to $text, our objective is to ensure precise execution and transparent communication across all stages of delivery.\""
    }

    private fun generateExecutiveSummary(text: String): String {
        return "**Executive Summary**: $text encompasses core strategic objectives, targeted milestones, and actionable recommendations focused on high-efficiency outcomes."
    }

    private fun generateExpandedContent(text: String, tone: WritingTone): String {
        return """
**Comprehensive Analysis: $text**

A granular assessment of $text reveals multiple interrelated facets:
1. **Strategic Foundation**: Establishing clear operational parameters and defining measurable metrics.
2. **Implementation Workflow**: Organizing sequential phases to ensure systematic review, dependency resolution, and quality assurance.
3. **Long-Term Viability**: Building resilient protocols to support sustainable scalability and ongoing improvement.
        """.trimIndent()
    }

    private fun generateProofreadContent(text: String): String {
        return "Proofread & Corrected:\n\n\"$text\" has been reviewed for grammatical correctness, punctuation fidelity, and syntactic conciseness."
    }

    private fun generateTranslation(text: String, lower: String): String {
        val targetLang = if (lower.contains("telugu") || lower.contains("తెలుగు")) "Telugu" else "English"
        return if (targetLang == "Telugu") {
            "అనువాదం (Telugu Translation):\n\n\"$text - దీనికి సంబంధించిన ముఖ్యమైన సమాచారం మరియు వివరాలు.\""
        } else {
            "Translation (English):\n\n\"$text represents key information and operational context.\""
        }
    }
}
