package com.alone.assistant.digital

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.core.content.FileProvider
import com.alone.cloud.AntigravityAgentStep
import com.alone.cloud.AntigravityArtifact
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class GeneratedPdfReport(
    val filePath: String,
    val fileName: String,
    val pageCount: Int,
    val createdAtMs: Long
)

/**
 * Generates a full-lifecycle A4 PDF document capturing:
 *   1. Task Input (prompt, model, status, duration)
 *   2. Plan Structure (explanation, findings, implementation steps, verification)
 *   3. Working, Thinking & Execution Steps
 *   4. Final Output & Verification Report
 *
 * Uses distinct font families and colors per semantic element (URLs, file paths,
 * plan headings, step execution, and prose).
 */
object AlonePdfDocumentGenerator {

    private const val PAGE_WIDTH = 595   // A4 @ 72dpi
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 40f
    private const val MARGIN_TOP = 46f
    private const val MARGIN_BOTTOM = 44f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN_X * 2f)

    fun generateTaskReportPdf(
        context: Context,
        taskInput: String,
        planMarkdown: String?,
        steps: List<AntigravityAgentStep>,
        finalOutput: String,
        modelName: String,
        statusLabel: String,
        latencyMs: Long,
        artifact: AntigravityArtifact?
    ): GeneratedPdfReport? {
        return try {
            val reportsDir = File(context.filesDir, "alone_reports").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "ALONE_Report_$stamp.pdf"
            val outFile = File(reportsDir, fileName)

            val pdf = PdfDocument()
            var pageNum = 1
            var pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
            var page = pdf.startPage(pageInfo)
            var canvas: Canvas = page.canvas
            var y = MARGIN_TOP

            // Paint palette matching ALONE Rich Styling
            val bgPaint = Paint().apply { color = AndroidColor.parseColor("#0B111A") }
            val headerBarPaint = Paint().apply { color = AndroidColor.parseColor("#111A27") }
            val dividerPaint = Paint().apply {
                color = AndroidColor.parseColor("#263448")
                strokeWidth = 1f
            }
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.parseColor("#00E5FF")
                textSize = 15f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.parseColor("#94A3B8")
                textSize = 9.5f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            }
            val sectionPlanPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.parseColor("#818CF8")
                textSize = 12f
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            }
            val sectionExecPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.parseColor("#34D399")
                textSize = 12f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            val sectionOutputPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.parseColor("#38BDF8")
                textSize = 12f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.parseColor("#E6EDF3")
                textSize = 10f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val pathPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.parseColor("#F59E0B")
                textSize = 9.5f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            }
            val urlPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.parseColor("#38BDF8")
                textSize = 9.5f
                isUnderlineText = true
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val stepPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.parseColor("#34D399")
                textSize = 9.5f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            }

            fun initPageBackground(c: Canvas, num: Int) {
                c.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), PAGE_HEIGHT.toFloat(), bgPaint)
                c.drawText("ALONE · Page $num", PAGE_WIDTH - MARGIN_X - 70f, PAGE_HEIGHT - 18f, metaPaint)
            }

            fun newPageIfNeeded(neededHeight: Float) {
                if (y + neededHeight > PAGE_HEIGHT - MARGIN_BOTTOM) {
                    pdf.finishPage(page)
                    pageNum += 1
                    pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
                    page = pdf.startPage(pageInfo)
                    canvas = page.canvas
                    initPageBackground(canvas, pageNum)
                    y = MARGIN_TOP
                }
            }

            fun wrapAndDraw(text: String, paint: Paint, indent: Float = 0f, lineHeight: Float = 14f) {
                val maxW = CONTENT_WIDTH - indent
                text.lines().forEach { rawLine ->
                    val line = rawLine.trimEnd()
                    if (line.isBlank()) {
                        y += 6f
                        return@forEach
                    }
                    val words = line.split(" ")
                    val current = StringBuilder()
                    for (word in words) {
                        val candidate = if (current.isEmpty()) word else "$current $word"
                        if (paint.measureText(candidate) <= maxW) {
                            current.clear().append(candidate)
                        } else {
                            if (current.isNotEmpty()) {
                                newPageIfNeeded(lineHeight)
                                canvas.drawText(current.toString(), MARGIN_X + indent, y, paint)
                                y += lineHeight
                                current.clear().append(word)
                            } else {
                                // Long unbroken token (URL / path): hard-slice cleanly
                                var rest = word
                                while (rest.isNotEmpty()) {
                                    val count = paint.breakText(rest, true, maxW, null).coerceAtLeast(1)
                                    newPageIfNeeded(lineHeight)
                                    canvas.drawText(rest.substring(0, count), MARGIN_X + indent, y, paint)
                                    y += lineHeight
                                    rest = rest.substring(count)
                                }
                            }
                        }
                    }
                    if (current.isNotEmpty()) {
                        newPageIfNeeded(lineHeight)
                        canvas.drawText(current.toString(), MARGIN_X + indent, y, paint)
                        y += lineHeight
                    }
                }
            }

            fun drawSectionHeader(title: String, paint: Paint) {
                newPageIfNeeded(28f)
                y += 8f
                canvas.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, dividerPaint)
                y += 16f
                canvas.drawText(title, MARGIN_X, y, paint)
                y += 14f
            }

            fun drawSemanticLine(rawLine: String) {
                val clean = AloneRichTextStyler.extractCleanFinalSummary(rawLine)
                if (clean.isBlank()) {
                    y += 5f
                    return
                }
                val chosenPaint = when {
                    clean.contains("https://") || clean.contains("http://") -> urlPaint
                    clean.contains("/Users/") || clean.contains("file://") ||
                        clean.contains("FRONTEND/") || clean.contains("BACKEND/") -> pathPaint
                    clean.startsWith("### ") || clean.startsWith("## ") || clean.startsWith("# ") -> sectionPlanPaint
                    clean.matches(Regex("^\\d+\\.\\s+.*")) || clean.startsWith("• [") -> stepPaint
                    else -> bodyPaint
                }
                val display = clean
                    .removePrefix("### ")
                    .removePrefix("## ")
                    .removePrefix("# ")
                wrapAndDraw(display, chosenPaint, indent = 4f)
            }

            // ── Page 1 Header Banner ──────────────────────────────────────
            initPageBackground(canvas, pageNum)
            canvas.drawRect(MARGIN_X, y - 16f, PAGE_WIDTH - MARGIN_X, y + 36f, headerBarPaint)
            canvas.drawText("ALONE DIGITAL AI ASSISTANT · EXECUTION REPORT", MARGIN_X + 10f, y + 4f, titlePaint)
            val humanTime = SimpleDateFormat("dd MMM yyyy · HH:mm:ss", Locale.getDefault()).format(Date())
            val secs = (latencyMs / 1000L).coerceAtLeast(0L)
            canvas.drawText(
                "$humanTime  |  $modelName  |  $statusLabel  |  ${secs}s",
                MARGIN_X + 10f,
                y + 22f,
                metaPaint
            )
            y += 50f

            // ── 1. Task Input ─────────────────────────────────────────────
            drawSectionHeader("1. TASK INPUT", sectionOutputPaint)
            wrapAndDraw(taskInput.ifBlank { "(No input recorded)" }, bodyPaint, indent = 4f)

            // ── 2. Plan Structure ─────────────────────────────────────────
            drawSectionHeader("2. PLAN STRUCTURE", sectionPlanPaint)
            if (!planMarkdown.isNullOrBlank()) {
                planMarkdown.lines().forEach { drawSemanticLine(it) }
            } else {
                wrapAndDraw("Direct execution without separate plan artifact.", metaPaint, indent = 4f)
            }

            // ── 3. Working, Thinking & Execution Steps ────────────────────
            drawSectionHeader("3. WORKING, THINKING & EXECUTION STEPS (${steps.size})", sectionExecPaint)
            if (steps.isNotEmpty()) {
                steps.forEachIndexed { idx, st ->
                    val prefix = "${idx + 1}. [${st.type.name}] "
                    val detail = st.title.ifBlank { st.detail }
                    wrapAndDraw("$prefix$detail", stepPaint, indent = 4f, lineHeight = 13f)
                }
            } else {
                wrapAndDraw("No intermediate step events recorded.", metaPaint, indent = 4f)
            }

            // ── 4. Final Output & Verification ────────────────────────────
            drawSectionHeader("4. FINAL OUTPUT & VERIFICATION", sectionOutputPaint)
            finalOutput.lines().forEach { drawSemanticLine(it) }

            artifact?.let { art ->
                y += 8f
                wrapAndDraw(
                    "Artifact: ${art.title} (+${art.linesAdded} -${art.linesRemoved})",
                    pathPaint,
                    indent = 4f
                )
            }

            pdf.finishPage(page)
            FileOutputStream(outFile).use { fos -> pdf.writeTo(fos) }
            pdf.close()

            GeneratedPdfReport(
                filePath = outFile.absolutePath,
                fileName = fileName,
                pageCount = pageNum,
                createdAtMs = System.currentTimeMillis()
            )
        } catch (_: Exception) {
            null
        }
    }

    fun renderPdfPages(filePath: String, maxWidthPx: Int = 1080): List<Bitmap> {
        val file = File(filePath)
        if (!file.exists()) return emptyList()
        val bitmaps = mutableListOf<Bitmap>()
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        try {
            pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            renderer = PdfRenderer(pfd)
            for (i in 0 until renderer.pageCount) {
                renderer.openPage(i).use { page ->
                    val scale = maxWidthPx.toFloat() / page.width.toFloat().coerceAtLeast(1f)
                    val w = (page.width * scale).toInt().coerceAtLeast(1)
                    val h = (page.height * scale).toInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(AndroidColor.parseColor("#0B111A"))
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmaps.add(bmp)
                }
            }
        } catch (_: Exception) {
            // ignore render error
        } finally {
            try { renderer?.close() } catch (_: Exception) {}
            try { pfd?.close() } catch (_: Exception) {}
        }
        return bitmaps
    }

    fun sharePdf(context: Context, filePath: String) {
        val file = File(filePath)
        if (!file.exists()) return
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Share ALONE Report PDF").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    fun openExternalPdf(context: Context, filePath: String) {
        val file = File(filePath)
        if (!file.exists()) return
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            sharePdf(context, filePath)
        }
    }
}
