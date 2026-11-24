package com.alone.tools

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.alone.naturallanguage.models.ActionResult
import com.alone.tools.model.ToolDefinition
import com.alone.tools.model.ToolRiskLevel
import com.alone.voice.VoiceLogger

/**
 * Controlled Web search and navigation tools.
 */
class WebTools(private val context: Context) {

    fun getTools(): List<ToolDefinition> = listOf(
        ToolDefinition(
            name = "web_search",
            description = "Performs a web search via the default browser",
            parametersSchema = mapOf("query" to "String"),
            riskLevel = ToolRiskLevel.LOW,
            execute = { params ->
                val query = params["query"]?.toString() ?: ""
                VoiceLogger.tool("Executing web_search: \"$query\"")

                try {
                    val intent = Intent(Intent.ACTION_WEB_SEARCH).apply {
                        putExtra(SearchManager.QUERY, query)
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    context.startActivity(intent)
                    ActionResult.success("web_search", "Searched for $query", data = query)
                } catch (e: Exception) {
                    ActionResult.failure("web_search", "Failed to launch web search: ${e.message}")
                }
            }
        ),
        // New tool: search_information – fetches search results and displays them in a dedicated Activity
        ToolDefinition(
            name = "search_information",
            description = "Searches the web for up‑to‑date information and displays results in the app",
            parametersSchema = mapOf("query" to "String"),
            riskLevel = ToolRiskLevel.LOW,
            execute = { params ->
                val query = params["query"]?.toString() ?: ""
                VoiceLogger.tool("Executing search_information for \"$query\"")
                try {
                    // Simple HTTP request to DuckDuckGo Instant Answer API (JSON)
                    val client = okhttp3.OkHttpClient()
                    val url = "https://api.duckduckgo.com/?q=${java.net.URLEncoder.encode(query, "UTF-8")}&format=json&no_html=1&skip_disambig=1"
                    val request = okhttp3.Request.Builder().url(url).build()
                    val response = client.newCall(request).execute()
                    val body = response.body?.string() ?: ""
                    // Launch activity to show the raw JSON (for demo purposes)
                    val intent = android.content.Intent(context, com.alone.ui.SearchResultActivity::class.java).apply {
                        putExtra("query", query)
                        putExtra("result", body)
                        flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    context.startActivity(intent)
                    ActionResult.success("search_information", "Fetched results for $query", data = body)
                } catch (e: Exception) {
                    ActionResult.failure("search_information", "Failed to fetch search results: ${e.message}")
                }
            }
        ),

        ToolDefinition(
            name = "open_website",
            description = "Opens a website URL in the browser",
            parametersSchema = mapOf("url" to "String"),
            riskLevel = ToolRiskLevel.LOW,
            execute = { params ->
                val rawUrl = params["url"]?.toString() ?: ""
                val url = if (!rawUrl.startsWith("http://") && !rawUrl.startsWith("https://")) {
                    "https://$rawUrl"
                } else rawUrl

                try {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    context.startActivity(intent)
                    ActionResult.success("open_website", "Opened $url", data = url)
                } catch (e: Exception) {
                    ActionResult.failure("open_website", "Cannot open URL: ${e.message}")
                }
            }
        )
    )
}
