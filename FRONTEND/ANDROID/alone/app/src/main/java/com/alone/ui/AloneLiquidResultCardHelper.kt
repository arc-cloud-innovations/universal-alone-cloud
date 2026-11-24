package com.alone.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.TextUtils
import android.util.Log
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.widget.NestedScrollView
import android.graphics.Typeface
import coil.load
import com.alone.R
import com.alone.assistant.AloneAssistantController
import com.alone.assistant.AssistantEvent
import com.alone.assistant.results.AssistantResult
import com.alone.assistant.results.ResultType
import com.alone.brain.person.PersonProfile
import com.alone.brain.person.PersonProfileRegistry

/**
 * Controller for the Bottom Rectangle Result Frame.
 *
 * Implements the morphing transition from the circular Siri liquid wave orb
 * into the marked bottom rectangular card frame when the ALONE Chatbot
 * yields information/results (e.g. for Claude AI features, search queries, etc.).
 */
class AloneLiquidResultCardHelper(
    private val rootView: View,
    private val assistantController: AloneAssistantController,
    private val onDismissRequest: () -> Unit
) {

    companion object {
        private const val TAG = "AloneLiquidResultCard"
    }

    val waterBallWaveView: WaterBallWaveView? = rootView.findViewById(R.id.waterBallWaveView)
    val tvAssistantStatus: TextView? = rootView.findViewById(R.id.tvAssistantStatus)
    val cardResultFrame: LinearLayout? = rootView.findViewById(R.id.cardResultFrame)
    val cardMiniWaveView: WaterBallWaveView? = rootView.findViewById(R.id.cardMiniWaveView)
    val tvCardTitle: TextView? = rootView.findViewById(R.id.tvCardTitle)
    val tvCardSummary: TextView? = rootView.findViewById(R.id.tvCardSummary)
    val tvCardDetails: TextView? = rootView.findViewById(R.id.tvCardDetails)
    val tvCardSource: TextView? = rootView.findViewById(R.id.tvCardSource)
    val btnCardClose: ImageView? = rootView.findViewById(R.id.btnCardClose)
    val btnCardSpeakResult: View? = rootView.findViewById(R.id.btnCardSpeakResult)
    val cardScrollView: NestedScrollView? = rootView.findViewById(R.id.cardScrollView)

    // Modern Sources Views (Replacing raw unstyled markdown links with sleek interactive chips)
    val containerCardSources: LinearLayout? = rootView.findViewById(R.id.containerCardSources)
    val llSourcesPills: LinearLayout? = rootView.findViewById(R.id.llSourcesPills)

    // Person Profile Infobox Views (Image 1 Standard)
    val layoutPersonProfile: LinearLayout? = rootView.findViewById(R.id.layoutPersonProfile)
    val ivPersonPhoto: ImageView? = rootView.findViewById(R.id.ivPersonPhoto)
    val tvPersonFullName: TextView? = rootView.findViewById(R.id.tvPersonFullName)
    val tvPersonHeadline: TextView? = rootView.findViewById(R.id.tvPersonHeadline)
    val tvPersonPhotoCaption: TextView? = rootView.findViewById(R.id.tvPersonPhotoCaption)
    val llPersonAttributes: LinearLayout? = rootView.findViewById(R.id.llPersonAttributes)

    private val density = rootView.resources.displayMetrics.density
    var isCardVisible = false
        private set
    private var lastCollectedInfo: String = ""

    init {
        // Setup compact mode for the card's mini liquid visualizer
        cardMiniWaveView?.compactMode = true

        // Apply photorealistic glowing frosted liquid glassmorphism (matching reference image)
        cardResultFrame?.background = com.alone.ui.visualizer.AloneGlassmorphismDrawable(
            rootView.context, cornerRadiusDp = 30f, strokeWidthDp = 2.2f, isPill = false
        )
        tvAssistantStatus?.background = com.alone.ui.visualizer.AloneGlassmorphismDrawable(
            rootView.context, cornerRadiusDp = 24f, strokeWidthDp = 2.0f, isPill = true
        )

        // 1. Tapping the main circular orb activates speech listening on-demand
        waterBallWaveView?.setOnClickListener {
            Log.i(TAG, "Main circular liquid wave orb tapped -> Triggering speech listening.")
            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            assistantController.onOrbTapped()
        }

        // 2. Card Close button
        btnCardClose?.setOnClickListener {
            Log.i(TAG, "Card Close tapped -> Dismissing assistant.")
            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            assistantController.hasActiveResultCard = false
            onDismissRequest()
        }

        // 3. Mini Liquid Wave at bottom-right tapped -> Morph back to circular wave & listen
        cardMiniWaveView?.setOnClickListener {
            Log.i(TAG, "Card mini liquid wave tapped -> Morphing back to circular wave & listening.")
            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            morphCardBackToOrbAndListen()
        }

        // 4. Speak Icon Button tapped -> Read aloud the collected information
        btnCardSpeakResult?.setOnClickListener {
            Log.i(TAG, "Card Speak button tapped -> Reading aloud collected information.")
            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            val textToSpeak = lastCollectedInfo.ifBlank {
                val summary = tvCardSummary?.text?.toString() ?: ""
                val details = tvCardDetails?.text?.toString() ?: ""
                if (summary.isNotBlank()) "$summary. $details" else details
            }
            if (textToSpeak.isNotBlank()) {
                assistantController.readAloud(textToSpeak)
            }
        }

        // Cancel auto-dismiss when user interacts with card
        cardScrollView?.setOnScrollChangeListener { _, _, _, _, _ ->
            cancelCardAutoDismiss()
        }
    }

    private var cardAutoDismissRunnable: Runnable? = null
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    private fun scheduleCardAutoDismiss(delayMs: Long = 4500L) {
        // Auto-dismissal intentionally disabled:
        // Result frame is retained on screen so the user can fully read the explanation,
        // examine source citations, and listen to the entire speech without premature exit.
        cancelCardAutoDismiss()
    }

    private fun cancelCardAutoDismiss() {
        cardAutoDismissRunnable?.let { mainHandler.removeCallbacks(it) }
        cardAutoDismissRunnable = null
    }

    /**
     * Handles event dispatch from AloneAssistantController.
     */
    fun handleEvent(event: AssistantEvent) {
        when (event) {
            is AssistantEvent.ListeningStarted -> {
                if (!isCardVisible) {
                    tvAssistantStatus?.text = "Listening... Speak now"
                    tvAssistantStatus?.alpha = 0f
                    tvAssistantStatus?.visibility = View.VISIBLE
                    tvAssistantStatus?.animate()?.alpha(1f)?.setDuration(220)?.start()
                }
            }

            is AssistantEvent.PartialSpeech -> {
                // Only show subtle subtitle pill if speech is actively detected
                if (!isCardVisible && event.text.isNotBlank()) {
                    tvAssistantStatus?.text = "\"${event.text}\""
                    tvAssistantStatus?.visibility = View.VISIBLE
                }
            }

            is AssistantEvent.UserCommand -> {
                tvAssistantStatus?.visibility = View.GONE
            }

            is AssistantEvent.ThinkingStarted -> {
                tvAssistantStatus?.visibility = View.GONE
            }

            is AssistantEvent.Timeout -> {
                tvAssistantStatus?.visibility = View.GONE
            }

            is AssistantEvent.AssistantError -> {
                tvAssistantStatus?.visibility = View.GONE
            }

            is AssistantEvent.AssistantResultAvailable -> {
                morphCircleWaveToRectangleFrame(event.result)
            }

            is AssistantEvent.AudioLevelChanged -> {
                if (isCardVisible) {
                    cardMiniWaveView?.onRmsChanged(event.rms, event.isTts)
                }
            }

            is AssistantEvent.SessionDismissed -> {
                dismissCard(null)
            }

            else -> {}
        }
    }

    /**
     * Morphs the circle liquid wave into the rectangular bottom card frame
     * populated with the ALONE Chatbot information.
     */
    fun morphCircleWaveToRectangleFrame(result: AssistantResult) {
        isCardVisible = true
        assistantController.hasActiveResultCard = true
        Log.i(TAG, "Morphing circular liquid wave into rectangular frame for result: \"${result.title}\"")

        // 1. Hide status pill
        tvAssistantStatus?.animate()?.alpha(0f)?.setDuration(160)?.withEndAction {
            tvAssistantStatus.visibility = View.GONE
        }?.start()

        // 2. Animate circular orb scaling down & fading out
        waterBallWaveView?.animate()
            ?.scaleX(0.25f)
            ?.scaleY(0.25f)
            ?.alpha(0f)
            ?.setDuration(240)
            ?.setInterpolator(AccelerateDecelerateInterpolator())
            ?.withEndAction {
                waterBallWaveView.visibility = View.GONE
            }
            ?.start()

        // 3. Populate rectangular card content with Stone 1.0 branding & Person Profile
        val isPerson = result.type == ResultType.PERSON ||
            PersonProfileRegistry.findProfile(result.title) != null ||
            result.items.any { it.title in listOf("Born", "Citizenship", "Education", "Title", "Occupation", "Spouse", "Awards") }

        lastCollectedInfo = result.voiceExplanation.ifBlank { result.summary.ifBlank { result.content ?: result.title } }

        if (isPerson) {
            renderPersonProfile(result)
        } else {
            renderGeneralResult(result)
        }

        // Dynamic adaptive sizing for cardScrollView to fix rigid default frame size
        cardScrollView?.scrollTo(0, 0)
        cardScrollView?.post {
            val screenHeight = rootView.resources.displayMetrics.heightPixels
            val maxAllowedHeight = (screenHeight * 0.48f).toInt()
            val contentHeight = cardScrollView.getChildAt(0)?.measuredHeight ?: 0
            val targetHeight = if (contentHeight in 1..maxAllowedHeight) {
                ViewGroup.LayoutParams.WRAP_CONTENT
            } else {
                maxAllowedHeight
            }
            val lp = cardScrollView.layoutParams
            if (lp != null && lp.height != targetHeight) {
                lp.height = targetHeight
                cardScrollView.layoutParams = lp
            }
        }

        // 4. Animate rectangular card expanding smoothly into place
        cardResultFrame?.let { card ->
            card.visibility = View.VISIBLE
            card.alpha = 0f
            card.scaleX = 0.72f
            card.scaleY = 0.72f
            card.translationY = 45f * density

            card.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .translationY(0f)
                .setDuration(340)
                .setInterpolator(OvershootInterpolator(1.15f))
                .withEndAction {
                    // Connect card's mini liquid wave to visualizer so it lives & breathes with TTS
                    cardMiniWaveView?.let { miniWave ->
                        assistantController.visualizerController.attachView(miniWave, assistantController.currentState)
                    }
                    // Retain result frame open until user explicitly dismisses ('X') or asks another query
                    cancelCardAutoDismiss()
                }
                .start()
        }
    }

    data class AssistantSourceItem(
        val title: String,
        val url: String,
        val domain: String
    )

    private fun extractSources(result: AssistantResult, profile: PersonProfile?): Pair<String, List<AssistantSourceItem>> {
        val sourcesList = mutableListOf<AssistantSourceItem>()

        // 1. Add structured sources from person profile
        profile?.sources?.forEach { (title, url) ->
            val domain = extractDomain(url, title)
            sourcesList.add(AssistantSourceItem(title = title, url = url, domain = domain))
        }

        var cleanSummary = result.summary
        // 2. Parse sources section from summary if present
        val sourcesRegex = Regex("(?i)\n*Sources?:\\s*\n(.*)", RegexOption.DOT_MATCHES_ALL)
        val match = sourcesRegex.find(cleanSummary)
        if (match != null) {
            val sourcesBlock = match.groupValues[1]
            // Extract markdown links: [Title](URL)
            val linkRegex = Regex("\\[([^\\]]+)\\]\\((https?://[^)]+)\\)")
            linkRegex.findAll(sourcesBlock).forEach { m ->
                val title = m.groupValues[1].trim()
                val url = m.groupValues[2].trim()
                val domain = extractDomain(url, title)
                if (sourcesList.none { it.url == url }) {
                    sourcesList.add(AssistantSourceItem(title = title, url = url, domain = domain))
                }
            }
            // Strip the sources block so raw markdown links do not pollute the summary card
            cleanSummary = cleanSummary.substring(0, match.range.first).trim()
        }

        // Clean Wikipedia-style citation brackets like [1], [4][5]
        cleanSummary = cleanSummary.replace(Regex("\\[\\d+\\]"), "").trim()

        return Pair(cleanSummary, sourcesList)
    }

    private fun extractDomain(url: String, fallback: String): String {
        return try {
            val uri = Uri.parse(url)
            val host = uri.host ?: fallback
            host.removePrefix("www.")
        } catch (_: Exception) {
            fallback
        }
    }

    private fun renderModernSources(sources: List<AssistantSourceItem>) {
        llSourcesPills?.removeAllViews()
        if (sources.isEmpty()) {
            containerCardSources?.visibility = View.GONE
            return
        }

        containerCardSources?.visibility = View.VISIBLE
        val context = rootView.context

        sources.forEach { source ->
            val pillCard = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = ContextCompat.getDrawable(context, R.drawable.alone_assistant_source_chip_bg)
                val padHoriz = (10 * density).toInt()
                val padVert = (6 * density).toInt()
                setPadding(padHoriz, padVert, padHoriz + (2 * density).toInt(), padVert)
                isClickable = true
                isFocusable = true
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    marginEnd = (8 * density).toInt()
                }

                setOnClickListener {
                    try {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(source.url)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                    } catch (e: Exception) {
                        Log.w(TAG, "Cannot open source url: ${source.url}")
                    }
                }
            }

            // Favicon Image
            val ivFavicon = ImageView(context).apply {
                val size = (16 * density).toInt()
                layoutParams = LinearLayout.LayoutParams(size, size).apply {
                    marginEnd = (7 * density).toInt()
                }
                scaleType = ImageView.ScaleType.FIT_CENTER
                val faviconUrl = "https://www.google.com/s2/favicons?domain=${source.domain}&sz=64"
                load(faviconUrl) {
                    crossfade(true)
                    placeholder(R.drawable.ic_globe)
                    error(R.drawable.ic_globe)
                }
            }
            pillCard.addView(ivFavicon)

            // Text Column: Title + Domain
            val textCol = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }

            val tvTitle = TextView(context).apply {
                text = source.title
                textSize = 11.5f
                setTypeface(Typeface.DEFAULT_BOLD)
                setTextColor(android.graphics.Color.parseColor("#F1F5F9"))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                maxWidth = (175 * density).toInt()
            }
            textCol.addView(tvTitle)

            val tvDomain = TextView(context).apply {
                text = source.domain
                textSize = 9.5f
                setTextColor(android.graphics.Color.parseColor("#94A3B8"))
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                maxWidth = (175 * density).toInt()
            }
            textCol.addView(tvDomain)

            pillCard.addView(textCol)
            llSourcesPills?.addView(pillCard)
        }
    }

    private fun renderPersonProfile(result: AssistantResult) {
        val profile = PersonProfileRegistry.findProfile(result.title)

        val name = profile?.name ?: result.title
        val headline = profile?.headline ?: result.items.firstOrNull { it.title == "Title" || it.title == "Occupation" }?.subtitle ?: "Public Profile"
        val caption = profile?.imageCaption ?: ""
        val photoUrl = profile?.imageUrl ?: result.imageUrl
        val (cleanedSummary, sourcesList) = extractSources(result, profile)
        val summary = profile?.summary ?: cleanedSummary.replace(Regex("^###[^\n]*\n+"), "").trim()
        val attributes = profile?.attributes ?: result.items.map { it.title to (it.subtitle ?: "") }

        layoutPersonProfile?.visibility = View.VISIBLE
        tvPersonFullName?.text = name
        tvPersonHeadline?.text = headline

        if (caption.isNotBlank()) {
            tvPersonPhotoCaption?.text = caption
            tvPersonPhotoCaption?.visibility = View.VISIBLE
        } else {
            tvPersonPhotoCaption?.visibility = View.GONE
        }

        if (!photoUrl.isNullOrBlank()) {
            ivPersonPhoto?.visibility = View.VISIBLE
            ivPersonPhoto?.load(photoUrl) {
                crossfade(true)
            }
        } else {
            ivPersonPhoto?.visibility = View.GONE
        }

        // Populate Key-Value Table (Image 1 Style)
        llPersonAttributes?.removeAllViews()
        val context = rootView.context
        attributes.forEachIndexed { index, (key, value) ->
            if (key.isNotBlank() && value.isNotBlank()) {
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(
                        (6 * density).toInt(),
                        (5 * density).toInt(),
                        (6 * density).toInt(),
                        (5 * density).toInt()
                    )
                    background = if (index % 2 == 0) {
                        android.graphics.drawable.ColorDrawable(android.graphics.Color.parseColor("#172033"))
                    } else {
                        android.graphics.drawable.ColorDrawable(android.graphics.Color.parseColor("#0F172A"))
                    }
                }

                val tvKey = TextView(context).apply {
                    layoutParams = LinearLayout.LayoutParams((96 * density).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT)
                    text = key
                    textSize = 12f
                    setTypeface(Typeface.DEFAULT_BOLD)
                    setTextColor(android.graphics.Color.parseColor("#94A3B8")) // Slate
                }

                val tvVal = TextView(context).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f)
                    text = value
                    textSize = 12f
                    setTextColor(android.graphics.Color.WHITE)
                    setLineSpacing(2f * density, 1f)
                }

                row.addView(tvKey)
                row.addView(tvVal)
                llPersonAttributes?.addView(row)
            }
        }

        // Summary below profile
        tvCardTitle?.text = name
        tvCardSummary?.text = summary
        tvCardSummary?.visibility = View.VISIBLE
        tvCardDetails?.visibility = View.GONE

        // Render modern sources
        renderModernSources(sourcesList)

        val rawSource = profile?.sources?.firstOrNull()?.first ?: result.source?.ifBlank { "Wikipedia & Web Search" } ?: "Wikipedia"
        tvCardSource?.text = "Source: $rawSource"
    }

    private fun renderGeneralResult(result: AssistantResult) {
        layoutPersonProfile?.visibility = View.GONE

        val sanitizedTitle = result.title.ifBlank { "ALONE Chatbot Response" }
            .replace("Mistral AI", "Stone 1.0", ignoreCase = true)
            .replace("Mistral", "Stone 1.0", ignoreCase = true)

        val (cleanedSummary, sourcesList) = extractSources(result, null)

        // Strip duplicate header from summary (e.g. ### agentic AR (Definition))
        val sanitizedSummary = cleanedSummary
            .replace("Mistral AI", "Stone 1.0", ignoreCase = true)
            .replace("Mistral", "Stone 1.0", ignoreCase = true)
            .replace(Regex("^###\\s*" + Regex.escape(sanitizedTitle) + "[^\n]*\n*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^###[^\n]*\n*"), "")
            .trim()

        tvCardTitle?.text = sanitizedTitle

        if (sanitizedSummary.isNotBlank()) {
            tvCardSummary?.text = sanitizedSummary
            tvCardSummary?.visibility = View.VISIBLE
        } else {
            tvCardSummary?.visibility = View.GONE
        }

        // Format details only if not redundant with summary
        val detailsText = buildString {
            if (result.items.isNotEmpty()) {
                result.items.forEach { item ->
                    append("• ")
                    if (item.title.isNotBlank()) {
                        append(item.title)
                        append(": ")
                    }
                    append(item.subtitle)
                    append("\n\n")
                }
            } else if (result.voiceExplanation.isNotBlank() && !sanitizedSummary.contains(result.voiceExplanation.take(30))) {
                append(result.voiceExplanation)
            }
        }.trim()

        val sanitizedDetails = detailsText
            .replace("Mistral AI", "Stone 1.0", ignoreCase = true)
            .replace("Mistral", "Stone 1.0", ignoreCase = true)

        val shouldShowDetails = sanitizedDetails.isNotBlank() &&
            !sanitizedSummary.contains(sanitizedDetails.take(35))

        tvCardDetails?.text = sanitizedDetails
        tvCardDetails?.visibility = if (shouldShowDetails) View.VISIBLE else View.GONE

        // Render modern sources
        renderModernSources(sourcesList)

        val rawSource = result.source?.ifBlank { "Stone 1.0 & Web Search" } ?: "Stone 1.0 & Web Search"
        val sanitizedSource = rawSource
            .replace("Mistral AI", "Stone 1.0", ignoreCase = true)
            .replace("Mistral", "Stone 1.0", ignoreCase = true)

        tvCardSource?.text = "Source: $sanitizedSource"
    }

    /**
     * Smoothly morphs the rectangular frame back into the circular orb and listens for a new command.
     */
    fun morphCardBackToOrbAndListen() {
        if (!isCardVisible) return
        isCardVisible = false
        assistantController.hasActiveResultCard = false

        cardMiniWaveView?.let { assistantController.visualizerController.detachView() }

        cardResultFrame?.animate()
            ?.alpha(0f)
            ?.scaleX(0.72f)
            ?.scaleY(0.72f)
            ?.translationY(45f * density)
            ?.setDuration(220)
            ?.setInterpolator(AccelerateDecelerateInterpolator())
            ?.withEndAction {
                cardResultFrame.visibility = View.GONE

                // Re-expand main circular orb
                waterBallWaveView?.let { orb ->
                    orb.visibility = View.VISIBLE
                    orb.scaleX = 0.35f
                    orb.scaleY = 0.35f
                    orb.alpha = 0f
                    orb.animate()
                        .alpha(1f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(280)
                        .setInterpolator(OvershootInterpolator(1.2f))
                        .withEndAction {
                            assistantController.visualizerController.attachView(orb, assistantController.currentState)
                            assistantController.onOrbTapped()
                        }
                        .start()
                }
            }
            ?.start()
    }

    fun dismissCard(onComplete: (() -> Unit)?) {
        assistantController.hasActiveResultCard = false
        if (!isCardVisible) {
            // Even if card wasn't visible, ensure main liquid orb is ready
            waterBallWaveView?.let { orb ->
                orb.visibility = View.VISIBLE
                orb.alpha = 1f
                orb.scaleX = 1f
                orb.scaleY = 1f
                orb.translationY = 0f
                orb.resetEntranceState()
            }
            onComplete?.invoke()
            return
        }
        isCardVisible = false
        cancelCardAutoDismiss()
        cardMiniWaveView?.let { assistantController.visualizerController.detachView() }
        cardResultFrame?.animate()
            ?.alpha(0f)
            ?.scaleX(0.72f)
            ?.scaleY(0.72f)
            ?.translationY(40f * density)
            ?.setDuration(200)
            ?.withEndAction {
                cardResultFrame.visibility = View.GONE
                // Ensure main liquid orb is only restored if central wave is not suppressed
                if (!assistantController.visualizerController.suppressCentralWave) {
                    waterBallWaveView?.let { orb ->
                        orb.visibility = View.VISIBLE
                        orb.alpha = 1f
                        orb.scaleX = 1f
                        orb.scaleY = 1f
                        orb.translationY = 0f
                        orb.resetEntranceState()
                        assistantController.visualizerController.attachView(orb, assistantController.currentState)
                    }
                }
                onComplete?.invoke()
            }
            ?.start() ?: run {
                cardResultFrame?.visibility = View.GONE
                if (!assistantController.visualizerController.suppressCentralWave) {
                    waterBallWaveView?.let { orb ->
                        orb.visibility = View.VISIBLE
                        orb.alpha = 1f
                        orb.scaleX = 1f
                        orb.scaleY = 1f
                        orb.translationY = 0f
                        orb.resetEntranceState()
                        assistantController.visualizerController.attachView(orb, assistantController.currentState)
                    }
                }
                onComplete?.invoke()
            }
    }

    /**
     * Resets the UI state for a fresh assistant activation session,
     * presenting the full-screen Glassmorphism layout matching the reference standard.
     */
    fun resetForNewSession() {
        isCardVisible = true
        assistantController.hasActiveResultCard = true
        cancelCardAutoDismiss()
        cardResultFrame?.visibility = View.VISIBLE
        cardResultFrame?.alpha = 1f
        tvAssistantStatus?.text = "Listening... Speak now"
        tvAssistantStatus?.visibility = View.VISIBLE
        tvAssistantStatus?.alpha = 1f
        waterBallWaveView?.let { orb ->
            orb.visibility = View.VISIBLE
            orb.alpha = 1f
            orb.scaleX = 1f
            orb.scaleY = 1f
            orb.translationY = 0f
            assistantController.visualizerController.attachView(orb, assistantController.currentState)
        }
    }
}
