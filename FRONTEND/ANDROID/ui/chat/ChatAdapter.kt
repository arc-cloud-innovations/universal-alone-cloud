package com.alone.ui.chat

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.text.method.LinkMovementMethod
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.RecyclerView
import com.alone.R
import com.alone.ui.ResultCardRenderer
import java.net.URL

/**
 * Modern RecyclerView adapter powering the Mistral AI + ChatGPT-grade ALONE conversational chat.
 * Handles:
 * - Markdown & Code formatting
 * - Citations & Web Search source pills
 * - Image generation responses
 * - Action toolbar (Copy, Regenerate, Share, Speak)
 * - User message long-press menu
 * - 3-Dot pulsating thinking animation
 */
class ChatAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val TYPE_USER = 0
        private const val TYPE_ASSISTANT = 1
        private const val TYPE_STREAMING = 2
        private const val TYPE_IMAGE = 3
        private const val TYPE_WEBSITE = 4
        private const val TYPE_RESULT_CARD = 5
        private const val TYPE_LOADING = 6
    }

    private val messages = mutableListOf<ChatMessage>()

    var onRegenerateClicked: ((String) -> Unit)? = null
    var onEditUserMessage: ((String) -> Unit)? = null
    var onDeleteMessage: ((ChatMessage) -> Unit)? = null
    var onSpeakMessage: ((String) -> Unit)? = null

    fun addMessage(message: ChatMessage) {
        removeLoading()
        messages.add(message)
        notifyItemInserted(messages.size - 1)
    }

    fun updateStreamingMessage(id: String, text: String, mode: String? = null) {
        val index = messages.indexOfFirst { it.id == id }
        if (index >= 0) {
            messages[index] = messages[index].copy(text = text, mode = mode ?: messages[index].mode)
            notifyItemChanged(index)
        } else {
            addMessage(ChatMessage.streamingMessage(initialText = text, id = id, mode = mode))
        }
    }

    fun finalizeStreamingMessage(id: String, finalText: String, citations: List<String> = emptyList()) {
        val index = messages.indexOfFirst { it.id == id }
        if (index >= 0) {
            messages[index] = messages[index].copy(
                type = ChatMessage.MessageType.ASSISTANT,
                text = finalText,
                citations = citations
            )
            notifyItemChanged(index)
        }
    }

    fun showLoading() {
        if (messages.none { it.type == ChatMessage.MessageType.LOADING }) {
            messages.add(ChatMessage.loading())
            notifyItemInserted(messages.size - 1)
        }
    }

    fun removeLoading() {
        val loadingIndex = messages.indexOfFirst { it.type == ChatMessage.MessageType.LOADING }
        if (loadingIndex >= 0) {
            messages.removeAt(loadingIndex)
            notifyItemRemoved(loadingIndex)
        }
    }

    fun deleteMessage(message: ChatMessage) {
        val index = messages.indexOfFirst { it.id == message.id }
        if (index >= 0) {
            messages.removeAt(index)
            notifyItemRemoved(index)
        }
    }

    fun clearMessages() {
        val size = messages.size
        messages.clear()
        notifyItemRangeRemoved(0, size)
    }

    fun getMessages(): List<ChatMessage> = messages.toList()

    override fun getItemViewType(position: Int): Int {
        return when (messages[position].type) {
            ChatMessage.MessageType.USER -> TYPE_USER
            ChatMessage.MessageType.ASSISTANT -> TYPE_ASSISTANT
            ChatMessage.MessageType.STREAMING -> TYPE_STREAMING
            ChatMessage.MessageType.IMAGE_RESPONSE -> TYPE_IMAGE
            ChatMessage.MessageType.WEBSITE_CARD -> TYPE_WEBSITE
            ChatMessage.MessageType.RESULT_CARD -> TYPE_RESULT_CARD
            ChatMessage.MessageType.LOADING -> TYPE_LOADING
        }
    }

    override fun getItemCount() = messages.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_USER -> UserViewHolder(
                inflater.inflate(R.layout.item_chat_user, parent, false),
                onCopy = { copyToClipboard(parent.context, it) },
                onEdit = { onEditUserMessage?.invoke(it) },
                onDelete = { deleteMessage(it) }
            )
            TYPE_ASSISTANT -> AssistantViewHolder(
                inflater.inflate(R.layout.item_chat_assistant, parent, false),
                onCopy = { copyToClipboard(parent.context, it) },
                onRegenerate = { onRegenerateClicked?.invoke(it) },
                onShare = { shareMessage(parent.context, it) },
                onSpeak = { onSpeakMessage?.invoke(it) }
            )
            TYPE_STREAMING -> StreamingViewHolder(
                inflater.inflate(R.layout.item_chat_assistant, parent, false)
            )
            TYPE_IMAGE -> ImageResponseViewHolder(
                inflater.inflate(R.layout.item_chat_image_response, parent, false),
                onShare = { shareMessage(parent.context, it) }
            )
            TYPE_WEBSITE -> WebsiteViewHolder(
                inflater.inflate(R.layout.item_chat_website_card, parent, false)
            )
            TYPE_RESULT_CARD -> ResultCardViewHolder(
                inflater.inflate(R.layout.item_chat_result_card, parent, false)
            )
            TYPE_LOADING -> LoadingViewHolder(
                inflater.inflate(R.layout.item_chat_loading, parent, false)
            )
            else -> throw IllegalArgumentException("Unknown view type: $viewType")
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val message = messages[position]
        when (holder) {
            is UserViewHolder -> holder.bind(message)
            is AssistantViewHolder -> holder.bind(message)
            is StreamingViewHolder -> holder.bind(message)
            is ImageResponseViewHolder -> holder.bind(message)
            is WebsiteViewHolder -> holder.bind(message)
            is ResultCardViewHolder -> holder.bind(message)
            is LoadingViewHolder -> holder.startAnimation()
        }
    }

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        super.onViewRecycled(holder)
        if (holder is LoadingViewHolder) {
            holder.stopAnimation()
        }
    }

    private fun copyToClipboard(context: Context, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("ALONE Chat", text)
        clipboard.setPrimaryClip(clip)
        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
    }

    private fun shareMessage(context: Context, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "Share ALONE Response").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    // ── ViewHolders ──

    class UserViewHolder(
        view: View,
        private val onCopy: (String) -> Unit,
        private val onEdit: (String) -> Unit,
        private val onDelete: (ChatMessage) -> Unit
    ) : RecyclerView.ViewHolder(view) {
        private val tvUserMessage: TextView = view.findViewById(R.id.tvUserMessage)

        fun bind(message: ChatMessage) {
            tvUserMessage.text = message.text

            tvUserMessage.setOnLongClickListener { anchor ->
                val popup = PopupMenu(anchor.context, anchor)
                popup.menu.add(0, 1, 0, "Copy Text")
                popup.menu.add(0, 2, 1, "Edit Message")
                popup.menu.add(0, 3, 2, "Delete")

                popup.setOnMenuItemClickListener { item ->
                    when (item.itemId) {
                        1 -> onCopy(message.text)
                        2 -> onEdit(message.text)
                        3 -> onDelete(message)
                    }
                    true
                }
                popup.show()
                true
            }
        }
    }

    class AssistantViewHolder(
        view: View,
        private val onCopy: (String) -> Unit,
        private val onRegenerate: (String) -> Unit,
        private val onShare: (String) -> Unit,
        private val onSpeak: (String) -> Unit
    ) : RecyclerView.ViewHolder(view) {
        private val tvAssistantMessage: TextView = view.findViewById(R.id.tvAssistantMessage)
        private val tvModeBadge: TextView? = view.findViewById(R.id.tvModeBadge)
        private val containerCitations: LinearLayout? = view.findViewById(R.id.containerCitations)
        private val layoutActionRow: View? = view.findViewById(R.id.layoutActionRow)
        private val btnCopy: View? = view.findViewById(R.id.btnActionCopy)
        private val btnRegenerate: View? = view.findViewById(R.id.btnActionRegenerate)
        private val btnShare: View? = view.findViewById(R.id.btnActionShare)
        private val btnSpeak: View? = view.findViewById(R.id.btnActionSpeak)

        fun bind(message: ChatMessage) {
            tvAssistantMessage.text = SimpleMarkdownRenderer.render(message.text)
            tvAssistantMessage.movementMethod = LinkMovementMethod.getInstance()

            if (!message.mode.isNullOrBlank()) {
                tvModeBadge?.text = message.mode
                tvModeBadge?.visibility = View.VISIBLE
            } else {
                tvModeBadge?.visibility = View.GONE
            }

            // Citations rendering
            containerCitations?.removeAllViews()
            if (message.citations.isNotEmpty()) {
                containerCitations?.visibility = View.VISIBLE
                val header = TextView(itemView.context).apply {
                    text = "Sources & Citations:"
                    textSize = 11.5f
                    setTextColor(0xFF5F6368.toInt())
                    setPadding(4, 4, 4, 2)
                }
                containerCitations?.addView(header)

                message.citations.take(4).forEach { cit ->
                    val chip = TextView(itemView.context).apply {
                        text = "• $cit"
                        textSize = 11.5f
                        setTextColor(0xFF1A73E8.toInt())
                        setPadding(4, 2, 4, 2)
                        if (cit.startsWith("http")) {
                            setOnClickListener {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(cit)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                itemView.context.startActivity(intent)
                            }
                        }
                    }
                    containerCitations?.addView(chip)
                }
            } else {
                containerCitations?.visibility = View.GONE
            }

            layoutActionRow?.visibility = View.VISIBLE

            btnCopy?.setOnClickListener { onCopy(message.text) }
            btnRegenerate?.setOnClickListener { onRegenerate(message.text) }
            btnShare?.setOnClickListener { onShare(message.text) }
            btnSpeak?.setOnClickListener { onSpeak(message.text) }
        }
    }

    class StreamingViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val tvAssistantMessage: TextView = view.findViewById(R.id.tvAssistantMessage)
        private val layoutActionRow: View? = view.findViewById(R.id.layoutActionRow)

        fun bind(message: ChatMessage) {
            val formatted = SimpleMarkdownRenderer.render(message.text)
            tvAssistantMessage.text = "$formatted ▌"
            layoutActionRow?.visibility = View.GONE
        }
    }

    class ImageResponseViewHolder(
        view: View,
        private val onShare: (String) -> Unit
    ) : RecyclerView.ViewHolder(view) {
        private val ivGeneratedImage: ImageView = view.findViewById(R.id.ivGeneratedImage)
        private val tvImagePrompt: TextView = view.findViewById(R.id.tvImagePrompt)
        private val btnShareImage: View = view.findViewById(R.id.btnShareImage)

        fun bind(message: ChatMessage) {
            tvImagePrompt.text = message.text
            btnShareImage.setOnClickListener { onShare(message.imageUrl ?: message.text) }

            val url = message.imageUrl
            if (!url.isNullOrBlank()) {
                Thread {
                    try {
                        val input = URL(url).openStream()
                        val bitmap = BitmapFactory.decodeStream(input)
                        ivGeneratedImage.post {
                            ivGeneratedImage.setImageBitmap(bitmap)
                        }
                    } catch (e: Exception) {
                        ivGeneratedImage.post {
                            ivGeneratedImage.setImageResource(R.drawable.alone_siri_wave_squircle)
                        }
                    }
                }.start()
            }
        }
    }

    class WebsiteViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val tvWebsiteTitle: TextView = view.findViewById(R.id.tvWebsiteTitle)
        private val tvWebsiteUrl: TextView = view.findViewById(R.id.tvWebsiteUrl)
        private val tvWebsiteDomain: TextView = view.findViewById(R.id.tvWebsiteDomain)
        private val btnOpenWebsite: TextView = view.findViewById(R.id.btnOpenWebsite)

        fun bind(message: ChatMessage) {
            tvWebsiteTitle.text = message.websiteTitle ?: "Website"
            tvWebsiteUrl.text = message.websiteUrl ?: ""
            tvWebsiteDomain.text = message.websiteDomain ?: ""

            val url = message.websiteUrl
            val openAction = View.OnClickListener {
                if (!url.isNullOrBlank()) {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    it.context.startActivity(intent)
                }
            }
            btnOpenWebsite.setOnClickListener(openAction)
            itemView.setOnClickListener(openAction)
        }
    }

    class ResultCardViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val cardContainer: FrameLayout = view.findViewById(R.id.cardContainer)

        fun bind(message: ChatMessage) {
            cardContainer.removeAllViews()
            val result = message.result ?: return
            val renderer = ResultCardRenderer(itemView.context)
            renderer.renderResult(cardContainer, result)
        }
    }

    class LoadingViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val dot1: View = view.findViewById(R.id.dot1)
        private val dot2: View = view.findViewById(R.id.dot2)
        private val dot3: View = view.findViewById(R.id.dot3)
        private var animatorSet: AnimatorSet? = null

        fun startAnimation() {
            stopAnimation()

            val anim1 = createPulseAnimator(dot1, 0)
            val anim2 = createPulseAnimator(dot2, 160)
            val anim3 = createPulseAnimator(dot3, 320)

            animatorSet = AnimatorSet().apply {
                playTogether(anim1, anim2, anim3)
                start()
            }
        }

        private fun createPulseAnimator(target: View, startDelayMs: Long): ObjectAnimator {
            return ObjectAnimator.ofFloat(target, "alpha", 0.3f, 1.0f, 0.3f).apply {
                duration = 900
                repeatCount = ObjectAnimator.INFINITE
                startDelay = startDelayMs
                interpolator = AccelerateDecelerateInterpolator()
            }
        }

        fun stopAnimation() {
            animatorSet?.cancel()
            animatorSet = null
            dot1.alpha = 1.0f
            dot2.alpha = 1.0f
            dot3.alpha = 1.0f
        }
    }
}
