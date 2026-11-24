package com.alone.ui.chat

import android.graphics.Color
import android.graphics.Typeface
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import java.util.regex.Pattern

/**
 * Fast, lightweight Markdown-to-Spannable renderer.
 * Handles Bold (**text**), Italic (*text*), Inline Code (`code`), Headings (# Heading), and Bullet lists (- item).
 * No third-party dependencies required.
 */
object SimpleMarkdownRenderer {

    private val BOLD_PATTERN = Pattern.compile("\\*\\*(.+?)\\*\\*|__(.+?)__")
    private val ITALIC_PATTERN = Pattern.compile("(?<!\\*)\\*(?!\\*)(.+?)(?<!\\*)\\*(?!\\*)|(?<!_)\\_(?!_)(.+?)(?<!_)\\_(?!_)")
    private val CODE_PATTERN = Pattern.compile("`([^`]+)`")

    fun render(raw: String): CharSequence {
        if (raw.isBlank()) return ""

        // Process line-by-line for headings and bullet points
        val lines = raw.split("\n")
        val processedLines = mutableListOf<String>()

        for (line in lines) {
            var processed = line
            // Headers: ###, ##, #
            if (processed.startsWith("### ")) {
                processed = processed.substring(4)
            } else if (processed.startsWith("## ")) {
                processed = processed.substring(3)
            } else if (processed.startsWith("# ")) {
                processed = processed.substring(2)
            } else if (processed.startsWith("- ") || processed.startsWith("* ")) {
                processed = "• " + processed.substring(2)
            }
            processedLines.add(processed)
        }

        var text = processedLines.joinToString("\n")
        val ssb = SpannableStringBuilder(text)

        // 1. Process Code (`...`)
        while (true) {
            val matcher = CODE_PATTERN.matcher(ssb.toString())
            if (!matcher.find()) break
            val start = matcher.start()
            val end = matcher.end()
            val innerText = matcher.group(1) ?: ""
            ssb.replace(start, end, innerText)
            val newEnd = start + innerText.length
            ssb.setSpan(TypefaceSpan("monospace"), start, newEnd, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            ssb.setSpan(BackgroundColorSpan(Color.parseColor("#EAEAEA")), start, newEnd, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
            ssb.setSpan(ForegroundColorSpan(Color.parseColor("#1B5E20")), start, newEnd, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }

        // 2. Process Bold (**...**)
        while (true) {
            val matcher = BOLD_PATTERN.matcher(ssb.toString())
            if (!matcher.find()) break
            val start = matcher.start()
            val end = matcher.end()
            val innerText = (matcher.group(1) ?: matcher.group(2)) ?: ""
            ssb.replace(start, end, innerText)
            val newEnd = start + innerText.length
            ssb.setSpan(StyleSpan(Typeface.BOLD), start, newEnd, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }

        // 3. Process Italic (*...*)
        while (true) {
            val matcher = ITALIC_PATTERN.matcher(ssb.toString())
            if (!matcher.find()) break
            val start = matcher.start()
            val end = matcher.end()
            val innerText = (matcher.group(1) ?: matcher.group(2)) ?: ""
            ssb.replace(start, end, innerText)
            val newEnd = start + innerText.length
            ssb.setSpan(StyleSpan(Typeface.ITALIC), start, newEnd, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }

        return ssb
    }
}
