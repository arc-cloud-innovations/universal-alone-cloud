package com.alone.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.alone.R
import com.alone.assistant.results.AssistantResult
import com.alone.assistant.results.ResultAction
import com.alone.assistant.results.ResultType

class ResultCardRenderer(
    private val context: Context,
    private val onActionTriggered: ((ResultAction) -> Unit)? = null
) {

    /**
     * Inflates and renders an AssistantResult card into the provided container.
     */
    fun renderResult(container: ViewGroup, result: AssistantResult): View? {
        container.removeAllViews()
        val inflater = LayoutInflater.from(context)

        val cardView: View? = when (result.type) {
            ResultType.FILE -> renderFileCard(inflater, container, result)
            ResultType.PERSON -> renderContactCard(inflater, container, result)
            ResultType.CALENDAR, ResultType.ACTION_CONFIRMATION -> renderCalendarCard(inflater, container, result)
            ResultType.WEBPAGE_OR_SUMMARY -> renderExplanationCard(inflater, container, result)
            ResultType.SEARCH_LIST -> renderSearchCard(inflater, container, result)
            ResultType.CONVERSATIONAL, ResultType.LOCATION, ResultType.EMAIL_OR_MESSAGE, ResultType.ERROR -> {
                // If there are structured items, render as search list; otherwise let standard transcript render
                if (result.items.isNotEmpty()) {
                    renderSearchCard(inflater, container, result)
                } else null
            }
        }

        if (cardView != null) {
            cardView.alpha = 0f
            cardView.translationY = 20f
            container.addView(cardView)
            cardView.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(220)
                .start()
        }

        return cardView
    }

    private fun renderFileCard(inflater: LayoutInflater, parent: ViewGroup, result: AssistantResult): View {
        val view = inflater.inflate(R.layout.layout_card_file, parent, false)
        val tvSource = view.findViewById<TextView>(R.id.tvCardSource)
        val tvHeaderTitle = view.findViewById<TextView>(R.id.tvCardHeaderTitle)
        val containerFiles = view.findViewById<LinearLayout>(R.id.containerFileItems)
        val btnPrimary = view.findViewById<TextView>(R.id.btnPrimaryAction)

        result.source?.let { tvSource.text = "📁 $it" }
        tvHeaderTitle.text = result.title

        // Populate file rows
        result.items.take(4).forEach { item ->
            val row = inflater.inflate(R.layout.layout_item_file_row, containerFiles, false)
            val tvIcon = row.findViewById<TextView>(R.id.tvFileIcon)
            val tvName = row.findViewById<TextView>(R.id.tvFileName)
            val tvSub = row.findViewById<TextView>(R.id.tvFileSubtitle)

            tvIcon.text = when (item.iconType) {
                "FILE_PPT" -> "📊"
                "FILE_PDF" -> "📕"
                "FILE_DOC" -> "📄"
                "FILE_SHEET" -> "📈"
                "FILE_IMAGE" -> "🖼️"
                else -> "📄"
            }
            tvName.text = item.title
            tvSub.text = item.subtitle ?: item.details ?: ""

            row.setOnClickListener {
                item.uri?.let { uriStr ->
                    openUri(uriStr)
                }
            }
            containerFiles.addView(row)
        }

        val topAction = result.actions.firstOrNull()
        if (topAction != null) {
            btnPrimary.text = topAction.label
            btnPrimary.setOnClickListener {
                handleAction(topAction)
            }
        } else if (result.items.isNotEmpty()) {
            btnPrimary.setOnClickListener {
                result.items.first().uri?.let { openUri(it) }
            }
        } else {
            btnPrimary.visibility = View.GONE
        }

        return view
    }

    private fun renderContactCard(inflater: LayoutInflater, parent: ViewGroup, result: AssistantResult): View {
        val view = inflater.inflate(R.layout.layout_card_contact, parent, false)
        val tvSource = view.findViewById<TextView>(R.id.tvCardSource)
        val tvInitials = view.findViewById<TextView>(R.id.tvAvatarInitials)
        val tvName = view.findViewById<TextView>(R.id.tvContactName)
        val tvDetail = view.findViewById<TextView>(R.id.tvContactDetail)
        val btnCall = view.findViewById<TextView>(R.id.btnCallAction)
        val btnMsg = view.findViewById<TextView>(R.id.btnMessageAction)

        result.source?.let { tvSource.text = "👤 $it" }
        tvName.text = result.title
        tvDetail.text = result.summary

        val initial = result.title.trim().take(1).uppercase()
        tvInitials.text = if (initial.isNotBlank()) initial else "C"

        val callAction = result.actions.firstOrNull { it.actionType == "DIAL" }
        val msgAction = result.actions.firstOrNull { it.actionType == "SMS" }

        if (callAction != null) {
            btnCall.setOnClickListener { handleAction(callAction) }
        } else {
            btnCall.visibility = View.GONE
        }

        if (msgAction != null) {
            btnMsg.setOnClickListener { handleAction(msgAction) }
        } else {
            btnMsg.visibility = View.GONE
        }

        return view
    }

    private fun renderCalendarCard(inflater: LayoutInflater, parent: ViewGroup, result: AssistantResult): View {
        val view = inflater.inflate(R.layout.layout_card_calendar, parent, false)
        val tvSource = view.findViewById<TextView>(R.id.tvCardSource)
        val tvConfirmBadge = view.findViewById<TextView>(R.id.tvConfirmationBadge)
        val tvTitle = view.findViewById<TextView>(R.id.tvEventTitle)
        val tvTime = view.findViewById<TextView>(R.id.tvEventTime)
        val tvLoc = view.findViewById<TextView>(R.id.tvEventLocation)
        val btnConfirm = view.findViewById<TextView>(R.id.btnConfirmAction)
        val btnCancel = view.findViewById<TextView>(R.id.btnCancelAction)

        result.source?.let { tvSource.text = "📅 $it" }

        val primaryItem = result.items.firstOrNull()
        tvTitle.text = primaryItem?.title ?: result.title
        tvTime.text = primaryItem?.subtitle ?: result.content ?: result.summary

        if (!primaryItem?.details.isNullOrBlank() && primaryItem?.details != "No location") {
            tvLoc.text = primaryItem?.details
            tvLoc.visibility = View.VISIBLE
        } else {
            tvLoc.visibility = View.GONE
        }

        if (result.requiresConfirmation) {
            tvConfirmBadge.visibility = View.VISIBLE
            btnCancel.visibility = View.VISIBLE

            val confirmAction = result.actions.firstOrNull { it.actionType == "CONFIRM_ACTION" }
            val cancelAction = result.actions.firstOrNull { it.actionType == "CANCEL_ACTION" }

            btnConfirm.text = confirmAction?.label ?: "Create Event"
            btnConfirm.setOnClickListener {
                confirmAction?.let { handleAction(it) }
            }

            btnCancel.setOnClickListener {
                cancelAction?.let { handleAction(it) }
            }
        } else {
            tvConfirmBadge.visibility = View.GONE
            btnCancel.visibility = View.GONE
            btnConfirm.text = "View Calendar"
            btnConfirm.setOnClickListener {
                openCalendar()
            }
        }

        return view
    }

    private fun renderExplanationCard(inflater: LayoutInflater, parent: ViewGroup, result: AssistantResult): View {
        val view = inflater.inflate(R.layout.layout_card_ai_response, parent, false)
        val tvHeadlineSummary = view.findViewById<TextView>(R.id.tvHeadlineSummary)
        val tvHeadlineSource = view.findViewById<TextView>(R.id.tvHeadlineSource)
        val containerPoints = view.findViewById<LinearLayout>(R.id.containerKeyPoints)
        val btnSpeakResult = view.findViewById<View>(R.id.btnSpeakResult)

        // Set bold headline summary
        val headline = if (result.summary.isNotBlank()) result.summary else result.title
        tvHeadlineSummary.text = headline

        // Set headline source pill badge (e.g. "Apple", "Wikipedia", "ALONE AI")
        val source = result.source
        if (!source.isNullOrBlank()) {
            tvHeadlineSource.text = source
            tvHeadlineSource.visibility = View.VISIBLE
        } else {
            tvHeadlineSource.visibility = View.GONE
        }

        // Render topic-related image separately in the result frame
        val layoutImageFrame = view.findViewById<View>(R.id.layoutResultImageFrame)
        val ivResultImage = view.findViewById<android.widget.ImageView>(R.id.ivResultImage)
        if (result.imageResId != null) {
            ivResultImage.setImageResource(result.imageResId)
            layoutImageFrame.visibility = View.VISIBLE
        } else if (!result.imageUrl.isNullOrBlank()) {
            // Load remote image via background thread if valid URL
            layoutImageFrame.visibility = View.VISIBLE
            loadRemoteImage(ivResultImage, result.imageUrl)
        } else {
            layoutImageFrame?.visibility = View.GONE
        }

        // Render structured bullet points
        containerPoints.removeAllViews()
        if (result.items.isNotEmpty()) {
            containerPoints.visibility = View.VISIBLE
            result.items.forEach { pt ->
                val pointRow = inflater.inflate(R.layout.layout_item_ai_key_point, containerPoints, false)
                val tvPointContent = pointRow.findViewById<TextView>(R.id.tvPointContent)
                val tvPointSource = pointRow.findViewById<TextView>(R.id.tvPointSource)

                // Format: Bold title + regular body text
                val title = pt.title.trim()
                val body = (pt.subtitle ?: pt.details ?: "").trim()

                if (title.isNotBlank() && body.isNotBlank()) {
                    val fullText = if (title.endsWith(":")) "$title $body" else "$title: $body"
                    val spannable = android.text.SpannableStringBuilder(fullText)
                    val boldLen = if (title.endsWith(":")) title.length else title.length + 1
                    spannable.setSpan(
                        android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
                        0,
                        boldLen.coerceAtMost(fullText.length),
                        android.text.Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    tvPointContent.text = spannable
                } else {
                    tvPointContent.text = title.ifBlank { body }
                }

                // Optional source tag chip (e.g. "Livemint", "Apple")
                val ptSource = pt.details?.takeIf { it != body } ?: pt.metadata["source"] as? String
                if (!ptSource.isNullOrBlank()) {
                    tvPointSource.text = ptSource
                    tvPointSource.visibility = View.VISIBLE
                } else {
                    tvPointSource.visibility = View.GONE
                }

                containerPoints.addView(pointRow)
            }
        } else {
            containerPoints.visibility = View.GONE
        }

        // Wire floating speaker button in bottom right
        btnSpeakResult?.setOnClickListener {
            val tts = com.alone.assistant.AssistantManager.instance?.textToSpeech
            if (tts?.isSpeaking == true) {
                tts.stop()
            } else {
                val toSpeak = result.voiceExplanation.ifBlank { headline }
                tts?.speak(toSpeak)
            }
        }

        return view
    }

    private fun renderSearchCard(inflater: LayoutInflater, parent: ViewGroup, result: AssistantResult): View {
        val view = inflater.inflate(R.layout.layout_card_search, parent, false)
        val tvSource = view.findViewById<TextView>(R.id.tvCardSource)
        val tvHeader = view.findViewById<TextView>(R.id.tvSearchHeader)
        val containerItems = view.findViewById<LinearLayout>(R.id.containerSearchItems)
        val btnPrimary = view.findViewById<TextView>(R.id.btnPrimaryAction)

        result.source?.let { tvSource.text = "🔍 $it" }
        tvHeader.text = result.title

        result.items.take(3).forEach { item ->
            val row = inflater.inflate(R.layout.layout_item_file_row, containerItems, false)
            val tvIcon = row.findViewById<TextView>(R.id.tvFileIcon)
            val tvName = row.findViewById<TextView>(R.id.tvFileName)
            val tvSub = row.findViewById<TextView>(R.id.tvFileSubtitle)

            tvIcon.text = "🌐"
            tvName.text = item.title
            tvSub.text = item.subtitle ?: ""

            row.setOnClickListener {
                item.uri?.let { openUri(it) }
            }
            containerItems.addView(row)
        }

        val primaryAction = result.actions.firstOrNull()
        if (primaryAction != null) {
            btnPrimary.text = primaryAction.label
            btnPrimary.setOnClickListener { handleAction(primaryAction) }
        } else {
            btnPrimary.visibility = View.GONE
        }

        return view
    }

    private fun handleAction(action: ResultAction) {
        onActionTriggered?.invoke(action)
        when (action.actionType) {
            "OPEN_URI" -> action.payload?.let { openUri(it) }
            "DIAL" -> action.payload?.let { dialPhone(it) }
            "SMS" -> action.payload?.let { sendSms(it) }
            "MAPS" -> action.payload?.let { openMaps(it) }
        }
    }

    private fun openUri(uriStr: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uriStr)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            android.util.Log.w("ResultCardRenderer", "Failed to open uri: $uriStr (${e.message})")
        }
    }

    private fun dialPhone(phone: String) {
        try {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            android.util.Log.w("ResultCardRenderer", "Failed to dial phone: $phone (${e.message})")
        }
    }

    private fun sendSms(phone: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("sms:$phone")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            android.util.Log.w("ResultCardRenderer", "Failed to open sms: $phone (${e.message})")
        }
    }

    private fun openMaps(location: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(location)}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            android.util.Log.w("ResultCardRenderer", "Failed to open maps: $location (${e.message})")
        }
    }

    private fun openCalendar() {
        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                data = android.provider.CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build()
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            android.util.Log.w("ResultCardRenderer", "Failed to open calendar: ${e.message}")
        }
    }

    private fun loadRemoteImage(imageView: android.widget.ImageView, url: String) {
        Thread {
            try {
                val input = java.net.URL(url).openStream()
                val bitmap = android.graphics.BitmapFactory.decodeStream(input)
                imageView.post {
                    imageView.setImageBitmap(bitmap)
                }
            } catch (e: Exception) {
                android.util.Log.w("ResultCardRenderer", "Failed to load remote image: ${e.message}")
            }
        }.start()
    }
}
