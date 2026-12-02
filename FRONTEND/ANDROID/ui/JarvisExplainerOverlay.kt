package com.alone.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.isVisible
import com.alone.R
import java.util.Locale

/**
 * ALONE Jarvis Explainer Overlay
 *
 * Shows a transparent, blurred glass frame over the current screen and
 * reads an AI explanation line-by-line in a natural Jarvis/Iron-Man style voice.
 *
 * Usage:
 *   val overlay = JarvisExplainerOverlay(context, rootLayout)
 *   overlay.show("Here is the explanation text from ALONE AI.")
 *   overlay.dismiss()
 */
class JarvisExplainerOverlay(
    private val context: Context,
    private val rootContainer: ViewGroup
) {

    companion object {
        private const val TAG = "JarvisExplainer"

        /** Words per second for Jarvis reading pace — natural but deliberate */
        private const val WORDS_PER_SECOND = 2.8f

        /** TTS utterance ID prefix */
        private const val UTTERANCE_LINE = "jarvis_line_"
    }

    // ─── Views ───────────────────────────────────────────────────────────────
    private val overlayView: FrameLayout
    private val tvExplanation: TextView
    private val tvSpeakingLine: TextView
    private val speakingRow: LinearLayout
    private val pulseDot: View
    private val scrollView: ScrollView
    private val btnClose: ImageView
    private val btnPause: LinearLayout
    private val ivPauseIcon: ImageView
    private val tvPauseLabel: TextView
    private val btnDone: LinearLayout
    private val backdrop: View

    // ─── TTS ─────────────────────────────────────────────────────────────────
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var isPaused = false

    // ─── State ───────────────────────────────────────────────────────────────
    private var lines: List<String> = emptyList()
    private var currentLineIndex = 0
    private var displayedText = StringBuilder()
    private var pulseAnimator: ValueAnimator? = null
    private var onDismissCallback: (() -> Unit)? = null

    init {
        overlayView = LayoutInflater.from(context)
            .inflate(R.layout.layout_jarvis_explainer_overlay, rootContainer, false) as FrameLayout

        tvExplanation = overlayView.findViewById(R.id.tvJarvisExplanation)
        tvSpeakingLine = overlayView.findViewById(R.id.tvJarvisSpeakingLine)
        speakingRow = overlayView.findViewById(R.id.jarvisSpeakingRow)
        pulseDot = overlayView.findViewById(R.id.jarvisPulseDot)
        scrollView = overlayView.findViewById(R.id.jarvisScrollView)
        btnClose = overlayView.findViewById(R.id.btnJarvisClose)
        btnPause = overlayView.findViewById(R.id.btnJarvisPause)
        ivPauseIcon = overlayView.findViewById(R.id.ivJarvisPauseIcon)
        tvPauseLabel = overlayView.findViewById(R.id.tvJarvisPauseLabel)
        btnDone = overlayView.findViewById(R.id.btnJarvisDone)
        backdrop = overlayView.findViewById(R.id.jarvisBackdrop)

        btnClose.setOnClickListener { dismiss() }
        backdrop.setOnClickListener { /* consume — don't dismiss on backdrop tap */ }
        btnDone.setOnClickListener { dismiss() }
        btnPause.setOnClickListener { togglePause() }

        initTts()
    }

    // ─── Public API ───────────────────────────────────────────────────────────

    /**
     * Show the Jarvis overlay and start reading the [fullText] line by line.
     *
     * @param fullText   The AI-generated explanation text.
     * @param onDismiss  Optional callback when the overlay is dismissed.
     */
    fun show(fullText: String, onDismiss: (() -> Unit)? = null) {
        onDismissCallback = onDismiss

        // Split into natural sentences/lines for Jarvis pacing
        lines = splitIntoLines(fullText)
        currentLineIndex = 0
        displayedText.clear()
        tvExplanation.text = ""
        speakingRow.visibility = View.VISIBLE
        isPaused = false
        updatePauseButton()

        // Attach to root and fade in
        if (overlayView.parent == null) {
            rootContainer.addView(
                overlayView,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }
        overlayView.visibility = View.VISIBLE
        overlayView.alpha = 0f
        overlayView.animate()
            .alpha(1f)
            .setDuration(280)
            .setInterpolator(AccelerateDecelerateInterpolator())
            .start()

        startPulseDotAnimation()

        // Begin line-by-line reading
        if (ttsReady) {
            readNextLine()
        } else {
            // TTS may not be ready yet — queue start after init
            pendingText = fullText
        }
    }

    fun dismiss() {
        stopSpeaking()
        stopPulseDot()
        overlayView.animate()
            .alpha(0f)
            .setDuration(200)
            .setInterpolator(AccelerateDecelerateInterpolator())
            .withEndAction {
                overlayView.visibility = View.GONE
                if (overlayView.parent != null) {
                    rootContainer.removeView(overlayView)
                }
                onDismissCallback?.invoke()
            }
            .start()
    }

    fun release() {
        stopSpeaking()
        stopPulseDot()
        tts?.shutdown()
        tts = null
    }

    // ─── Private: Jarvis Line Reading ─────────────────────────────────────────

    private var pendingText: String? = null

    private fun readNextLine() {
        if (isPaused) return
        if (currentLineIndex >= lines.size) {
            // Done — hide speaking indicator
            speakingRow.visibility = View.GONE
            stopPulseDot()
            return
        }

        val line = lines[currentLineIndex]

        // Append line to displayed text area
        if (displayedText.isNotEmpty()) displayedText.append("\n\n")
        displayedText.append(line)
        tvExplanation.text = displayedText.toString()

        // Highlight currently-speaking sentence
        tvSpeakingLine.text = line.take(80)
        scrollView.post { scrollView.smoothScrollTo(0, scrollView.getChildAt(0)?.bottom ?: 0) }

        // Speak via TTS
        speakLine(line, UTTERANCE_LINE + currentLineIndex)
        currentLineIndex++
    }

    private fun speakLine(text: String, utteranceId: String) {
        tts?.speak(
            text,
            TextToSpeech.QUEUE_FLUSH,
            null,
            utteranceId
        )
    }

    private fun togglePause() {
        isPaused = !isPaused
        if (isPaused) {
            tts?.stop()
            stopPulseDot()
        } else {
            startPulseDotAnimation()
            readNextLine()
        }
        updatePauseButton()
    }

    private fun updatePauseButton() {
        tvPauseLabel.text = if (isPaused) "Resume" else "Pause"
        ivPauseIcon.setImageResource(
            if (isPaused) R.drawable.ic_gemini_sparkle else R.drawable.ic_gemini_mic
        )
    }

    private fun stopSpeaking() {
        tts?.stop()
        isPaused = false
    }

    // ─── Private: TTS Setup ──────────────────────────────────────────────────

    private fun initTts() {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                tts?.language = Locale.US
                // Slightly slower, deliberate tone — Jarvis style
                tts?.setSpeechRate(0.88f)
                tts?.setPitch(0.95f)

                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        Log.d(TAG, "TTS started: $utteranceId")
                    }

                    override fun onDone(utteranceId: String?) {
                        // Move to next line after current sentence finishes
                        overlayView.post {
                            if (!isPaused && utteranceId?.startsWith(UTTERANCE_LINE) == true) {
                                readNextLine()
                            }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        overlayView.post { readNextLine() }
                    }
                })

                // If show() was called before TTS was ready
                if (pendingText != null) {
                    overlayView.post {
                        readNextLine()
                        pendingText = null
                    }
                }
            } else {
                Log.e(TAG, "TTS init failed with status: $status")
            }
        }
    }

    // ─── Private: Pulse Animation ────────────────────────────────────────────

    private fun startPulseDotAnimation() {
        pulseAnimator?.cancel()
        pulseAnimator = ObjectAnimator.ofFloat(pulseDot, "alpha", 1f, 0.2f, 1f).apply {
            duration = 900
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.RESTART
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }
    }

    private fun stopPulseDot() {
        pulseAnimator?.cancel()
        pulseDot.alpha = 1f
    }

    // ─── Private: Text Splitting ─────────────────────────────────────────────

    /**
     * Splits full explanation text into Jarvis-paced lines:
     * - Splits on sentence boundaries (". ", "! ", "? ", ": ")
     * - Merges very short fragments (< 30 chars) with the next
     * - Limits each chunk to ~180 chars for natural pacing
     */
    private fun splitIntoLines(text: String): List<String> {
        // First, split on newlines to preserve paragraph structure
        val paragraphs = text.split("\n").map { it.trim() }.filter { it.isNotBlank() }
        val result = mutableListOf<String>()

        for (paragraph in paragraphs) {
            // Split on sentence boundaries
            val sentences = paragraph
                .split(Regex("(?<=[.!?:])\\s+"))
                .map { it.trim() }
                .filter { it.isNotBlank() }

            var buffer = StringBuilder()
            for (sentence in sentences) {
                if (buffer.isEmpty()) {
                    buffer.append(sentence)
                } else if (buffer.length + sentence.length < 180) {
                    buffer.append(" ").append(sentence)
                } else {
                    result.add(buffer.toString())
                    buffer = StringBuilder(sentence)
                }
            }
            if (buffer.isNotEmpty()) result.add(buffer.toString())
        }

        return result.filter { it.length > 5 }
    }
}
