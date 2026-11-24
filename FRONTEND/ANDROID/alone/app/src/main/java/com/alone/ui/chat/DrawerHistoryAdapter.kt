package com.alone.ui.chat

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.alone.R
import com.alone.brain.ChatSessionInfo

/**
 * Adapter for the left navigation drawer's recent chat history list.
 * Displays real chat titles fetched from Documents/ALONE Memory/
 */
class DrawerHistoryAdapter(
    private val onItemClick: (ChatSessionInfo) -> Unit
) : RecyclerView.Adapter<DrawerHistoryAdapter.HistoryVH>() {

    private val items = mutableListOf<ChatSessionInfo>()

    fun setItems(newItems: List<ChatSessionInfo>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    fun addItem(sessionInfo: ChatSessionInfo) {
        // Insert at top — most recent first
        items.add(0, sessionInfo)
        notifyItemInserted(0)
    }

    override fun getItemCount() = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HistoryVH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_drawer_history, parent, false)
        return HistoryVH(view)
    }

    override fun onBindViewHolder(holder: HistoryVH, position: Int) {
        holder.bind(items[position])
    }

    inner class HistoryVH(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvTitle: TextView = itemView.findViewById(R.id.tvHistoryTitle)

        fun bind(sessionInfo: ChatSessionInfo) {
            tvTitle.text = sessionInfo.title
            itemView.setOnClickListener { onItemClick(sessionInfo) }
        }
    }
}

