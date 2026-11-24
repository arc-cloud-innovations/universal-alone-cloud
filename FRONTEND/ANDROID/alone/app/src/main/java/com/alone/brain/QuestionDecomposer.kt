package com.alone.brain

import java.util.Locale

/**
 * Structured breakdown of a user's question / task.
 * Divides compound queries into domain, aspect, and core subject.
 */
data class DecomposedQuestion(
    val rawQuery: String,
    val normalizedQuery: String,
    val coreSubject: String,
    val domain: String? = null,
    val aspect: String? = null,
    val isInformational: Boolean = true,
    val searchOptimizedQuery: String = coreSubject
) {
    val structuredTitle: String
        get() = when {
            domain != null && aspect != null -> "$coreSubject — $domain $aspect"
            domain != null -> "$coreSubject ($domain)"
            aspect != null -> "$coreSubject ($aspect)"
            else -> coreSubject
        }
}

/**
 * Question Understanding and Task Decomposition Engine.
 *
 * Divides user queries into constituent parts:
 * - Domain / Category (e.g. Technology, Medical, Science, Business, Programming)
 * - Aspect / Focus (e.g. Definition, Architecture, Workflow, Use cases, Revenue)
 * - Core Subject / Entity (e.g. RAG AI, Retrieval-Augmented Generation, Kotlin, Google)
 *
 * Normalizes spelling mistakes (e.g., "Technogoy Defination" -> "Technology Definition")
 * and strips conversational lead-ins ("I need", "can u know about", "tell me").
 */
object QuestionDecomposer {

    private val TYPO_MAP = mapOf(
        "(?i)\\btechnogoy\\b" to "technology",
        "(?i)\\btechnolgy\\b" to "technology",
        "(?i)\\btecnology\\b" to "technology",
        "(?i)\\btechology\\b" to "technology",
        "(?i)\\bdefination\\b" to "definition",
        "(?i)\\bdefenition\\b" to "definition",
        "(?i)\\bdefinision\\b" to "definition",
        "(?i)\\bintellegence\\b" to "intelligence",
        "(?i)\\binteligence\\b" to "intelligence",
        "(?i)\\bcomputor\\b" to "computer",
        "(?i)\\blenguage\\b" to "language",
        "(?i)\\blangauge\\b" to "language",
        "(?i)\\bconpany\\b" to "company",
        "(?i)\\bcompnay\\b" to "company",
        "(?i)\\bdevelopar\\b" to "developer",
        "(?i)\\bdevloper\\b" to "developer",
        "(?i)\\bartifical\\b" to "artificial",
        "(?i)\\bretrival\\b" to "retrieval",
        "(?i)\\bretreival\\b" to "retrieval",
        "(?i)\\barchitechture\\b" to "architecture",
        "(?i)\\barchtecture\\b" to "architecture",
        "(?i)\\balgoritm\\b" to "algorithm",
        "(?i)\\bgamming\\b" to "gaming"
    )

    private val DIRECTIVE_LEAD_IN_REGEX = Regex(
        "^(?:" +
        "(?:now|so|also|and|then|next)\\s+|" +
        "hey\\s+alone|ok\\s+alone|alone|" +
        "(?:can|could)\\s+(?:you|u)\\s+(?:please\\s+)?(?:know\\s+(?:about(?:\\s+the)?\\s*)?|tell\\s+me\\s+(?:about(?:\\s+the)?\\s*)?|give\\s+me\\s+(?:the\\s+)?|provide\\s+(?:me\\s+with\\s+)?|explain\\s+(?:the\\s+)?|find\\s+)?|" +
        "can\\s+you\\s+(?:please\\s+)?|could\\s+you\\s+(?:please\\s+)?|" +
        "can\\s+u\\s+(?:please\\s+)?|could\\s+u\\s+(?:please\\s+)?|" +
        "please\\s+|" +
        "i\\s+need\\s+(?:to\\s+know(?:\\s+about)?\\s+|more\\s+information(?:\\s+(?:about|on|regarding|for))?\\s+|more\\s+details(?:\\s+(?:about|on|regarding|for))?\\s+|more\\s+info(?:\\s+(?:about|on|regarding|for))?\\s+|a\\s+|an\\s+|the\\s+|some\\s+)?|" +
        "i\\s+want\\s+(?:to\\s+know(?:\\s+about)?\\s+|more\\s+information(?:\\s+(?:about|on|regarding|for))?\\s+|more\\s+details(?:\\s+(?:about|on|regarding|for))?\\s+|more\\s+info(?:\\s+(?:about|on|regarding|for))?\\s+|a\\s+|an\\s+|the\\s+|some\\s+)?|" +
        "i\\s+require\\s+(?:a\\s+|an\\s+|the\\s+)?|" +
        "give\\s+(?:me\\s+)?(?:more\\s+)?(?:information|details|info)?(?:\\s+(?:about|on|for|the))?\\s+|" +
        "(?:give\\s+me\\s+)?(?:more\\s+)?information\\s+(?:about|on|regarding|for|the)?\\s+|" +
        "(?:give\\s+me\\s+)?(?:more\\s+)?details\\s+(?:about|of|on|regarding|for|the)?\\s+|" +
        "(?:give\\s+me\\s+)?(?:more\\s+)?info\\s+(?:about|of|on|regarding|for|the)?\\s+|" +
        "provide\\s+(?:me\\s+with\\s+)?(?:a\\s+|an\\s+|the\\s+)?|" +
        "show\\s+me\\s+(?:a\\s+|an\\s+|the\\s+)?|" +
        "tell\\s+me\\s+(?:more\\s+)?(?:about(?:\\s+the)?\\s+|a\\s+|an\\s+|the\\s+)?|" +
        "know\\s+about(?:\\s+the)?\\s+|" +
        "do\\s+you\\s+know\\s+(?:about(?:\\s+the)?)?\\s+|" +
        "what\\s+do\\s+you\\s+know\\s+(?:about(?:\\s+the)?)?\\s+|" +
        "what\\s+(?:is|are|was|were)(?:\\s+the)?\\s+|" +
        "who\\s+(?:is|was|are|were)(?:\\s+the)?\\s+|" +
        "which\\s+(?:are|is|was|were)(?:\\s+the)?\\s+|" +
        "which\\s+(?:programming\\s+languages|languages|tools|frameworks|models|systems|technologies)(?:\\s+(?:are|is|the|popular|best|used\\s+in))?\\s*|" +
        "which\\s+(?:popular|best|top)\\s+(?:programming\\s+languages|languages|tools|frameworks|models|systems|technologies)(?:\\s+(?:are|is|used\\s+in))?\\s*|" +
        "which\\s+(?:one|ones)\\s+(?:is|are)(?:\\s+the)?\\s+|" +
        "which\\s+(?:of\\s+the)?\\s+|" +
        "list\\s+(?:the|all|some)?\\s+(?:of\\s+the)?\\s+|" +
        "name\\s+(?:the|all|some)?\\s+(?:of\\s+the)?\\s+|" +
        "how\\s+does(?:\\s+the)?\\s+|how\\s+do(?:\\s+the)?\\s+|" +
        "explain\\s+(?:more\\s+)?(?:about(?:\\s+the)?\\s+|the\\s+)?|" +
        "describe(?:\\s+the)?\\s+|" +
        "define(?:\\s+the)?\\s+|" +
        "details\\s+(?:about|of)(?:\\s+the)?\\s+" +
        ")",
        RegexOption.IGNORE_CASE
    )

    private val DOMAINS = listOf(
        "Technology", "Computer Science", "Artificial Intelligence", "AI",
        "Science", "Physics", "Chemistry", "Biology",
        "Medical", "Healthcare", "Medicine",
        "Business", "Finance", "Economics", "Marketing",
        "Programming", "Software Engineering",
        "History", "Law", "Legal", "Gaming", "Education"
    )

    private val ASPECTS = listOf(
        "Definition", "Meaning", "Explanation", "Architecture", "Workflow",
        "Overview", "Summary", "How it works", "Features", "Advantages",
        "Benefits", "Use cases", "Applications", "History", "Revenue", "Valuation"
    )

    /**
     * Normalizes spelling mistakes in the user query.
     */
    fun normalizeSpelling(query: String): String {
        var text = query.trim()
        for ((pattern, replacement) in TYPO_MAP) {
            text = text.replace(Regex(pattern), replacement)
        }
        return text
    }

    /**
     * Checks if the query represents an informational inquiry / question.
     */
    fun isInformationalQuestion(query: String): Boolean {
        val lower = normalizeSpelling(query).lowercase(Locale.ROOT).trim()

        if (lower.startsWith("i need") || lower.startsWith("i want") || lower.startsWith("i require") ||
            lower.startsWith("can u know") || lower.startsWith("can you know") ||
            lower.startsWith("do you know") || lower.startsWith("what do you know") ||
            lower.startsWith("tell me") || lower.startsWith("give me") || lower.startsWith("provide") ||
            lower.startsWith("what is") || lower.startsWith("what are") || lower.startsWith("who is") ||
            lower.startsWith("how does") || lower.startsWith("why is") || lower.startsWith("explain") ||
            lower.startsWith("describe") || lower.startsWith("define") || lower.startsWith("know about") ||
            lower.startsWith("which") || lower.startsWith("list") || lower.startsWith("name")
        ) {
            return true
        }

        if (lower.contains("definition") || lower.contains("defination") || lower.contains("meaning of") ||
            lower.contains("what is") || lower.contains("tell me about") || lower.contains("know about") ||
            lower.contains("how does") || lower.contains("explain") || lower.contains("history of") ||
            lower.contains("architecture of") || lower.contains("use cases of") || lower.contains("features of") ||
            lower.contains("rag ai") || lower.contains("retrieval augmented") ||
            lower.contains("programming language") || lower.contains("popular in") || lower.contains("languages in")
        ) {
            return true
        }

        if (lower.endsWith("?") && (lower.contains("what") || lower.contains("which") || lower.contains("who") || lower.contains("how") || lower.contains("why") || lower.contains("is ") || lower.contains("can "))) {
            return true
        }

        return false
    }

    /**
     * Decomposes the user question into Domain, Aspect, and Core Subject.
     */
    fun decompose(query: String): DecomposedQuestion {
        val raw = query.trim()
        val normalized = normalizeSpelling(raw)
        val isInfo = isInformationalQuestion(normalized)

        // 1. Strip directive lead-ins iteratively
        var stripped = normalized
        var changed = true
        while (changed) {
            val before = stripped
            stripped = stripped.replace(DIRECTIVE_LEAD_IN_REGEX, "").trim()
            stripped = stripped.replace(Regex("^(?:the|a|an|about)\\s+", RegexOption.IGNORE_CASE), "").trim()
            changed = before != stripped
        }
        stripped = stripped.replace(Regex("[?.!,]+$"), "").trim()

        var detectedDomain: String? = null
        var detectedAspect: String? = null
        var coreSubject = stripped

        // 2. Pattern Matching: "[Domain] [Aspect] for/of/about [Subject]"
        // e.g., "Technology Definition for RAG AI"
        val patternForOf = Regex(
            "^([a-zA-Z\\s]+?)\\s+([a-zA-Z\\s]+?)\\s+(?:for|of|about|in|regarding)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        ).find(stripped)

        if (patternForOf != null) {
            val part1 = patternForOf.groupValues[1].trim()
            val part2 = patternForOf.groupValues[2].trim()
            val subjectPart = patternForOf.groupValues[3].trim()

            val matchedDomain = DOMAINS.firstOrNull { it.equals(part1, ignoreCase = true) }
            val matchedAspect = ASPECTS.firstOrNull { it.equals(part2, ignoreCase = true) }

            if (matchedDomain != null || matchedAspect != null) {
                detectedDomain = matchedDomain ?: part1.replaceFirstChar { it.uppercase() }
                detectedAspect = matchedAspect ?: part2.replaceFirstChar { it.uppercase() }
                coreSubject = subjectPart
            }
        }

        // 3. Pattern Matching: "[Aspect] of/for [Subject] in/from [Domain]"
        // e.g., "Definition of RAG AI in Technology"
        if (detectedDomain == null && detectedAspect == null) {
            val patternAspectInDomain = Regex(
                "^([a-zA-Z\\s]+?)\\s+(?:of|for)\\s+(.+?)\\s+(?:in|from|under)\\s+([a-zA-Z\\s]+)$",
                RegexOption.IGNORE_CASE
            ).find(stripped)

            if (patternAspectInDomain != null) {
                val aspectPart = patternAspectInDomain.groupValues[1].trim()
                val subjectPart = patternAspectInDomain.groupValues[2].trim()
                val domainPart = patternAspectInDomain.groupValues[3].trim()

                detectedAspect = ASPECTS.firstOrNull { it.equals(aspectPart, ignoreCase = true) } ?: aspectPart.replaceFirstChar { it.uppercase() }
                detectedDomain = DOMAINS.firstOrNull { it.equals(domainPart, ignoreCase = true) } ?: domainPart.replaceFirstChar { it.uppercase() }
                coreSubject = subjectPart
            }
        }

        // 4. Pattern Matching: "[Domain] [Aspect] [Subject]"
        // e.g., "Technology Definition RAG AI"
        if (detectedDomain == null && detectedAspect == null) {
            val parts = stripped.split(Regex("\\s+"))
            if (parts.size >= 3) {
                val firstWord = parts[0]
                val secondWord = parts[1]
                val remainder = parts.drop(2).joinToString(" ")

                val matchedDomain = DOMAINS.firstOrNull { it.equals(firstWord, ignoreCase = true) }
                val matchedAspect = ASPECTS.firstOrNull { it.equals(secondWord, ignoreCase = true) }

                if (matchedDomain != null && matchedAspect != null) {
                    detectedDomain = matchedDomain
                    detectedAspect = matchedAspect
                    coreSubject = remainder
                }
            }
        }

        // 5. Pattern Matching: "[Aspect] of [Subject]"
        // e.g., "Definition of RAG AI", "Meaning of RAG AI"
        if (detectedAspect == null) {
            val patternAspectOf = Regex(
                "^(definition|meaning|explanation|architecture|workflow|features|overview|use cases)\\s+(?:of|for|about)\\s+(.+)$",
                RegexOption.IGNORE_CASE
            ).find(stripped)

            if (patternAspectOf != null) {
                val aspectPart = patternAspectOf.groupValues[1].trim()
                val subjectPart = patternAspectOf.groupValues[2].trim()
                detectedAspect = aspectPart.replaceFirstChar { it.uppercase() }
                coreSubject = subjectPart
            }
        }

        // 6. Pattern Matching: "[Subject] [Aspect]"
        // e.g., "RAG AI Definition", "RAG AI Architecture"
        if (detectedAspect == null) {
            val patternSubjectAspect = Regex(
                "^(.+?)\\s+(definition|meaning|explanation|architecture|workflow|features|overview)$",
                RegexOption.IGNORE_CASE
            ).find(stripped)

            if (patternSubjectAspect != null) {
                val subjectPart = patternSubjectAspect.groupValues[1].trim()
                val aspectPart = patternSubjectAspect.groupValues[2].trim()
                detectedAspect = aspectPart.replaceFirstChar { it.uppercase() }
                coreSubject = subjectPart
            }
        }

        // 7. Clean and normalize coreSubject
        coreSubject = coreSubject
            .replace(Regex("^(?:the|a|an)\\s+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("[?.!,]+$"), "")
            .trim()

        if (coreSubject.isBlank()) {
            coreSubject = stripped
        }

        // 7b. AI Programming Languages specialization
        val lowerNorm = normalized.lowercase(Locale.ROOT)
        if ((lowerNorm.contains("programming language") || lowerNorm.contains("languages in ai") || lowerNorm.contains("language in ai") || (lowerNorm.contains("languages") && lowerNorm.contains("ai"))) &&
            (lowerNorm.contains("ai") || lowerNorm.contains("artificial intelligence") || lowerNorm.contains("machine learning"))) {
            detectedDomain = "Artificial Intelligence"
            detectedAspect = "Popular Languages"
            coreSubject = "Programming Languages in AI"
        }

        // 8. Build search-optimized query
        val searchOptimized = buildString {
            if (coreSubject.equals("rag", ignoreCase = true) || coreSubject.equals("rag ai", ignoreCase = true) || coreSubject.contains("rag ai", ignoreCase = true)) {
                append("RAG AI Retrieval Augmented Generation")
            } else if (coreSubject.equals("Programming Languages in AI", ignoreCase = true)) {
                append("popular programming languages in artificial intelligence machine learning Python C++")
            } else {
                append(coreSubject)
            }
            if (detectedDomain != null && !coreSubject.contains(detectedDomain, ignoreCase = true)) {
                append(" $detectedDomain")
            }
            if (detectedAspect != null && !coreSubject.contains(detectedAspect, ignoreCase = true)) {
                append(" $detectedAspect")
            }
        }.trim()

        return DecomposedQuestion(
            rawQuery = raw,
            normalizedQuery = normalized,
            coreSubject = coreSubject,
            domain = detectedDomain,
            aspect = detectedAspect,
            isInformational = isInfo,
            searchOptimizedQuery = searchOptimized
        )
    }

    /**
     * Extracts just the clean Core Subject for quick lookups and entity matching.
     */
    fun extractCoreSubject(query: String): String {
        return decompose(query).coreSubject
    }
}
