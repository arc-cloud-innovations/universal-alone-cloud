package com.alone.assistant.digital

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration

/**
 * Semantic Rich Text Styler for ALONE Digital AI Assistant.
 *
 * Applies distinct font families, weights, and colors per semantic element:
 *  - URLs / Links (`https://...`, `[label](url)`) → Sky Blue (#38BDF8), Underlined, SansSerif
 *  - File / Folder Paths (`/Users/...`, `FRONTEND/...`, `` `Jarvis/` ``) → Warm Amber (#F59E0B), Monospace
 *  - Plan Structure (`Goal`, `Plan Explanation`, `Findings`, `Verification`) → Indigo/Cyan (#818CF8 / #00E5FF), MainHeading Bold
 *  - Execution Steps (`✓`, `●`, `1. `, `[STATUS]`, `[TOOL_CALL]`) → Emerald (#34D399), Monospace
 *  - Feature Explanations / Summary Body → Crisp Off-White (#E6EDF3), Subtext
 */
object AloneRichTextStyler {

    val UrlColor = Color(0xFF38BDF8)
    val PathColor = Color(0xFFF59E0B)
    val PlanHeadingColor = Color(0xFF818CF8)
    val PlanAccentColor = Color(0xFF00E5FF)
    val StepExecColor = Color(0xFF34D399)
    val BodyTextColor = Color(0xFFE6EDF3)
    val BoldAccentColor = Color(0xFFF8FAFC)

    private val markdownLinkRegex = Regex("""\[([^\]]+)]\(([^)]+)\)""")
    private val httpUrlRegex = Regex("""https?://[^\s)\]>]+""")
    private val filePathRegex = Regex("""(?:file://)?(?:/Users/[^\s`'"\)\]]+|(?:FRONTEND|BACKEND|DATABASE|ALONE_[A-Z_]+|supabase|app/src)/[^\s`'"\)\]]+|`[^`\n]+`|\b[A-Za-z0-9_\-]+\.(?:kt|py|md|sql|json|gradle|xml|pdf|sh)\b)""")
    private val stepTagRegex = Regex("""(?:\[[A-Z_]{2,}]|^\d+\.\s+|✓|●|✕|○)""")

    /**
     * Converts raw markdown output into a clean, readable final summary for the chat/document screen
     * by stripping raw markdown noise (`###`, `**`, `[label](file:///...)` wrappers) while preserving
     * meaningful headings, paths, and links.
     */
    fun extractCleanFinalSummary(rawOutput: String): String {
        if (rawOutput.isBlank()) return ""
        val cleanedLines = rawOutput.lines().mapNotNull { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.startsWith("```")) return@mapNotNull null
            if (trimmed.startsWith("|") && trimmed.endsWith("|") &&
                trimmed.replace("|", "").replace("-", "").replace(":", "").isBlank()
            ) {
                return@mapNotNull null
            }
            var line = markdownLinkRegex.replace(rawLine) { m ->
                val label = m.groupValues[1]
                val target = m.groupValues[2]
                if (target.startsWith("http://") || target.startsWith("https://")) {
                    "$label ($target)"
                } else {
                    label
                }
            }
            line = line.replace("**", "")
            line
        }
        return cleanedLines.joinToString("\n").trim()
    }

    /**
     * Builds a styled [AnnotatedString] for a line of text with distinct fonts & colors for
     * URLs, file/folder paths, plan structure labels, step markers, and prose.
     */
    fun styleLine(
        rawLine: String,
        baseColor: Color = BodyTextColor,
        baseFont: FontFamily = FontFamily.SansSerif
    ): AnnotatedString {
        // Normalize markdown links [label](target) cleanly:
        // - http(s) links keep URL for underline/click
        // - file:/// links show clean path/label
        val normalized = markdownLinkRegex.replace(rawLine) { m ->
            val label = m.groupValues[1]
            val target = m.groupValues[2]
            if (target.startsWith("http://") || target.startsWith("https://")) {
                "$label ($target)"
            } else {
                label
            }
        }.replace("**", "")

        return buildAnnotatedString {
            append(normalized)
            addStyle(
                SpanStyle(color = baseColor, fontFamily = baseFont),
                0,
                normalized.length
            )

            // 1. Execution step tags / numbering (Emerald Monospace)
            stepTagRegex.findAll(normalized).forEach { m ->
                addStyle(
                    SpanStyle(
                        color = StepExecColor,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    ),
                    m.range.first,
                    m.range.last + 1
                )
            }

            // 2. File / Folder paths & code tokens (Warm Amber Monospace)
            filePathRegex.findAll(normalized).forEach { m ->
                addStyle(
                    SpanStyle(
                        color = PathColor,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium
                    ),
                    m.range.first,
                    m.range.last + 1
                )
            }

            // 3. URLs (Sky Blue Underlined SansSerif)
            httpUrlRegex.findAll(normalized).forEach { m ->
                addStyle(
                    SpanStyle(
                        color = UrlColor,
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Medium,
                        textDecoration = TextDecoration.Underline
                    ),
                    m.range.first,
                    m.range.last + 1
                )
                addStringAnnotation(
                    tag = "URL",
                    annotation = m.value,
                    start = m.range.first,
                    end = m.range.last + 1
                )
            }
        }
    }
}
