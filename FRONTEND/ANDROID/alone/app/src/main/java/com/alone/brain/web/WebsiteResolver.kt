package com.alone.brain.web

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.alone.assistant.results.AssistantResult
import com.alone.assistant.results.ResultAction
import com.alone.assistant.results.ResultItem
import com.alone.assistant.results.ResultType
import java.net.URI
import java.util.Locale

data class WebsiteResolutionResult(
    val success: Boolean,
    val title: String,
    val url: String,
    val domain: String,
    val spokenResponse: String,
    val card: AssistantResult? = null
)

/**
 * Intelligent Website Resolver & Direct Opener.
 * Resolves natural language website requests (e.g. "open website of Google Search Console")
 * to the exact canonical destination URL and directly launches it in the browser.
 */
object WebsiteResolver {

    private const val TAG = "WebsiteResolver"

    // High-frequency curated portal mappings for instant 0ms resolution
    internal val CURATED_SITES = mapOf(
        "google search console" to ("Google Search Console" to "https://search.google.com/search-console"),
        "search console" to ("Google Search Console" to "https://search.google.com/search-console"),
        "google analytics" to ("Google Analytics" to "https://analytics.google.com"),
        "google cloud" to ("Google Cloud Console" to "https://console.cloud.google.com"),
        "google cloud console" to ("Google Cloud Console" to "https://console.cloud.google.com"),
        "gcp" to ("Google Cloud Console" to "https://console.cloud.google.com"),
        "google drive" to ("Google Drive" to "https://drive.google.com"),
        "google docs" to ("Google Docs" to "https://docs.google.com"),
        "gmail" to ("Gmail" to "https://mail.google.com"),
        "google maps" to ("Google Maps" to "https://maps.google.com"),
        "google" to ("Google" to "https://www.google.com"),
        "chatgpt" to ("ChatGPT" to "https://chatgpt.com"),
        "chat gpt" to ("ChatGPT" to "https://chatgpt.com"),
        "openai" to ("OpenAI" to "https://openai.com"),
        "github" to ("GitHub" to "https://github.com"),
        "gitlab" to ("GitLab" to "https://gitlab.com"),
        "reddit" to ("Reddit" to "https://reddit.com"),
        "twitter" to ("X (Twitter)" to "https://x.com"),
        "x" to ("X" to "https://x.com"),
        "linkedin" to ("LinkedIn" to "https://linkedin.com"),
        "instagram" to ("Instagram" to "https://instagram.com"),
        "facebook" to ("Facebook" to "https://facebook.com"),
        "youtube" to ("YouTube" to "https://youtube.com"),
        "netflix" to ("Netflix" to "https://netflix.com"),
        "amazon" to ("Amazon" to "https://amazon.com"),
        "wikipedia" to ("Wikipedia" to "https://wikipedia.org"),
        "canva" to ("Canva" to "https://canva.com"),
        "notion" to ("Notion" to "https://notion.so"),
        "figma" to ("Figma" to "https://figma.com"),
        "medium" to ("Medium" to "https://medium.com"),
        "stackoverflow" to ("Stack Overflow" to "https://stackoverflow.com"),
        "stack overflow" to ("Stack Overflow" to "https://stackoverflow.com"),
        "huggingface" to ("Hugging Face" to "https://huggingface.co"),
        "hugging face" to ("Hugging Face" to "https://huggingface.co"),
        "mistral" to ("Stone 1.0" to "https://mistral.ai"),
        "mistral ai" to ("Stone 1.0" to "https://mistral.ai"),
        "stone" to ("Stone 1.0" to "https://mistral.ai"),
        "stone 1.0" to ("Stone 1.0" to "https://mistral.ai"),
        "claude" to ("Claude" to "https://claude.ai"),
        "anthropic" to ("Anthropic" to "https://anthropic.com")
    )

    private val WEBSITE_QUERY_REGEX = Regex(
        "^(?:please\\s+)?(?:open|launch|go\\s+to|take\\s+me\\s+to|visit|show\\s+me)\\s+(?:the\\s+)?(?:website|site|webpage|page|portal|url)?\\s*(?:of|for)?\\s*(.+)$",
        RegexOption.IGNORE_CASE
    )

    /**
     * Checks if the command is a request to open a website.
     */
    fun isWebsiteRequest(input: String): Boolean {
        val clean = input.trim().lowercase(Locale.ROOT)
        if (clean.contains("website") || clean.contains("site of") || clean.contains("portal of") || clean.contains("webpage")) {
            return true
        }
        if (clean.contains(".com") || clean.contains(".org") || clean.contains(".net") || clean.contains(".io") || clean.contains(".so") || clean.contains(".ai")) {
            return true
        }
        // Match specific known portals
        for (key in CURATED_SITES.keys) {
            if (clean == "open $key" || clean == "launch $key" || clean == "go to $key") {
                return true
            }
        }
        return false
    }

    /**
     * Extracts the target website name/query from phrases like "open website of Google Search Console".
     */
    fun extractTarget(input: String): String {
        var clean = input.trim()
        val match = WEBSITE_QUERY_REGEX.find(clean)
        if (match != null) {
            clean = match.groupValues[1].trim()
        }
        // Strip common prefixes
        clean = clean.replace(Regex("^(?:the\\s+)?(?:website|site|portal|page|url)\\s+(?:of|for)\\s+", RegexOption.IGNORE_CASE), "")
        clean = clean.replace(Regex("^(?:website|site|portal|url)\\s+", RegexOption.IGNORE_CASE), "")
        return clean.trim()
    }

    /**
     * Resolves the query to an exact URL, opens it in the Android browser, and returns the structured result.
     */
    suspend fun resolveAndOpen(
        context: Context,
        input: String,
        searchEngine: AloneWebSearchEngine = AloneWebSearchEngine()
    ): WebsiteResolutionResult {
        val target = extractTarget(input)
        val normalizedTarget = target.lowercase(Locale.ROOT).trim()

        Log.i(TAG, "Resolving website for target: \"$target\" (from: \"$input\")")

        // 1. Check curated instant dictionary
        val curated = CURATED_SITES[normalizedTarget]
        if (curated != null) {
            val (title, url) = curated
            launchUrl(context, url)
            return buildResult(title, url, "Opening $title.")
        }

        // 2. Direct domain check (e.g. user said "github.com" or "search.google.com")
        if (normalizedTarget.matches(Regex("^[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}(/.*)?$"))) {
            val url = "https://$normalizedTarget"
            val domain = extractDomain(url)
            val title = formatTitleFromDomain(domain)
            launchUrl(context, url)
            return buildResult(title, url, "Opening $title.")
        }

        // 3. Live search resolution for arbitrary websites
        return try {
            val results = searchEngine.searchWeb(target, maxResults = 3)
            if (results.isNotEmpty()) {
                val topResult = results.first()
                val url = topResult.url
                val title = topResult.title.ifBlank { target.replaceFirstChar { it.uppercase() } }
                launchUrl(context, url)
                buildResult(title, url, "Found and opening $title.")
            } else {
                // Fallback direct Google search
                val searchUrl = "https://www.google.com/search?q=${java.net.URLEncoder.encode(target, "UTF-8")}"
                launchUrl(context, searchUrl)
                buildResult(target, searchUrl, "Searching for $target.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error resolving website: ${e.message}", e)
            val searchUrl = "https://www.google.com/search?q=${java.net.URLEncoder.encode(target, "UTF-8")}"
            launchUrl(context, searchUrl)
            buildResult(target, searchUrl, "Searching for $target.")
        }
    }

    private fun launchUrl(context: Context, url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Log.i(TAG, "Directly launched browser URL: $url")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to launch URL: $url (${e.message})")
        }
    }

    private fun buildResult(title: String, url: String, spoken: String): WebsiteResolutionResult {
        val domain = extractDomain(url)
        val card = AssistantResult(
            type = ResultType.WEBPAGE_OR_SUMMARY,
            title = title,
            summary = "Direct official link: $domain",
            items = listOf(
                ResultItem(
                    id = "website_link",
                    title = title,
                    subtitle = url,
                    details = domain,
                    iconType = "WEB",
                    uri = url,
                    actionPayload = url
                )
            ),
            source = "Official Website",
            voiceExplanation = spoken,
            actions = listOf(
                ResultAction(
                    id = "OPEN_WEBSITE_AGAIN",
                    label = "Open Website",
                    actionType = "OPEN_URI",
                    payload = url
                )
            )
        )

        return WebsiteResolutionResult(
            success = true,
            title = title,
            url = url,
            domain = domain,
            spokenResponse = spoken,
            card = card
        )
    }

    internal fun extractDomain(url: String): String {
        return try {
            val host = URI(url).host
            host?.removePrefix("www.") ?: url
        } catch (e: Exception) {
            url
        }
    }

    private fun formatTitleFromDomain(domain: String): String {
        val mainPart = domain.split(".").firstOrNull() ?: domain
        return mainPart.replaceFirstChar { it.uppercase() }
    }
}
