package com.alone.control.features

import android.content.Context
import android.graphics.Rect
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import com.alone.accessibility.AloneAccessibilityService

/**
 * ScreenFeatureDetector — Identifies key controlling features of the active application.
 *
 * Scans the active foreground application window (e.g., YouTube, Chrome, Spotify, etc.)
 * and extracts screen coordinate bounds for:
 * 1. Search controls (Search icon / Search bar)
 * 2. Primary Navigation tabs (Home, Shorts, Subscriptions, You, Library)
 * 3. Media & Playback controls (Play, Pause, Like, Share, Cast, Comments)
 * 4. Primary action buttons
 */
class ScreenFeatureDetector(private val context: Context) {

    companion object {
        private const val TAG = "ScreenFeatureDetector"
    }

    /**
     * Inspects active window hierarchy and returns identified control features.
     */
    fun detectFeatures(): List<ControlFeatureTarget> {
        val a11y = AloneAccessibilityService.instance
        if (a11y == null) {
            Log.w(TAG, "AloneAccessibilityService not active; cannot detect features.")
            return emptyList()
        }

        var rootNode = a11y.getActiveWindowRoot()
        if (rootNode == null) {
            try {
                val wins = a11y.windows
                if (!wins.isNullOrEmpty()) {
                    for (win in wins) {
                        if (win.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION) {
                            val r = win.root ?: continue
                            val p = r.packageName?.toString() ?: ""
                            if (!p.contains("com.alone") && p != "com.android.systemui") {
                                rootNode = r
                                break
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error finding application window: ${e.message}")
            }
        }

        if (rootNode == null) {
            val fallback = a11y.rootInActiveWindow
            val fallbackPkg = fallback?.packageName?.toString() ?: ""
            if (!fallbackPkg.contains("com.alone") && fallbackPkg != "com.android.systemui") {
                rootNode = fallback
            }
        }

        if (rootNode == null) {
            Log.w(TAG, "Root accessibility node unavailable for feature detection.")
            return emptyList()
        }

        val collected = mutableListOf<ControlFeatureTarget>()
        val seenBounds = mutableSetOf<String>()

        try {
            traverseNodeForFeatures(rootNode, collected, seenBounds)
        } catch (e: Exception) {
            Log.w(TAG, "Error traversing node tree: ${e.message}")
        }

        // Prioritize: Search first, then Navigation tabs, then Media/Action controls
        val sorted = collected.sortedWith(
            compareBy<ControlFeatureTarget> { target ->
                when (target.category) {
                    FeatureCategory.SEARCH -> 0
                    FeatureCategory.NAVIGATION -> 1
                    FeatureCategory.MEDIA -> 2
                    FeatureCategory.ACTION -> 3
                }
            }.thenBy { it.bounds.top }
        )

        val distinctFeatures = mutableListOf<ControlFeatureTarget>()
        val addedNames = mutableSetOf<String>()

        for (item in sorted) {
            val key = "${item.category}_${item.name.lowercase()}"
            if (addedNames.add(key)) {
                distinctFeatures.add(item)
            }
            if (distinctFeatures.size >= 6) break
        }

        Log.i(TAG, "Detected ${distinctFeatures.size} controlling features: ${distinctFeatures.map { "${it.name} (${it.category})" }}")
        return distinctFeatures
    }

    private fun traverseNodeForFeatures(
        node: AccessibilityNodeInfo,
        outList: MutableList<ControlFeatureTarget>,
        seenBounds: MutableSet<String>
    ) {
        val pkg = node.packageName?.toString() ?: ""
        if (pkg.contains("com.alone") || pkg == "com.android.systemui") {
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                traverseNodeForFeatures(child, outList, seenBounds)
            }
            return
        }

        val bounds = Rect()
        node.getBoundsInScreen(bounds)

        // Ignore invisible or collapsed elements
        if (bounds.width() > 10 && bounds.height() > 10 && bounds.top >= 0) {
            val boundsKey = "${bounds.left}_${bounds.top}_${bounds.right}_${bounds.bottom}"
            val text = node.text?.toString()?.trim() ?: ""
            val desc = node.contentDescription?.toString()?.trim() ?: ""
            val viewId = node.viewIdResourceName?.lowercase() ?: ""
            val combined = "$text $desc $viewId".lowercase()

            var detectedTarget: ControlFeatureTarget? = null

            // 1. SEARCH FEATURE
            if (isSearchElement(combined, viewId, desc, text)) {
                if (seenBounds.add(boundsKey)) {
                    detectedTarget = ControlFeatureTarget(
                        id = viewId.ifBlank { "search_option" },
                        name = "Search",
                        category = FeatureCategory.SEARCH,
                        bounds = Rect(bounds),
                        node = node
                    )
                }
            }
            // 2. NAVIGATION TABS (e.g. Home, Shorts, Subscriptions, You, Library)
            else if (isNavTabElement(combined, desc, text)) {
                val tabName = resolveNavName(desc, text)
                if (tabName.isNotBlank() && seenBounds.add(boundsKey)) {
                    detectedTarget = ControlFeatureTarget(
                        id = viewId.ifBlank { "nav_${tabName.lowercase()}" },
                        name = tabName,
                        category = FeatureCategory.NAVIGATION,
                        bounds = Rect(bounds),
                        node = node
                    )
                }
            }
            // 3. MEDIA & PLAYBACK / INTERACTION CONTROLS (Play, Pause, Like, Share, Cast, Comments)
            else if (isMediaElement(combined, desc, text)) {
                val mediaName = resolveMediaName(desc, text)
                if (mediaName.isNotBlank() && seenBounds.add(boundsKey)) {
                    detectedTarget = ControlFeatureTarget(
                        id = viewId.ifBlank { "media_${mediaName.lowercase()}" },
                        name = mediaName,
                        category = FeatureCategory.MEDIA,
                        bounds = Rect(bounds),
                        node = node
                    )
                }
            }
            // 4. GENERAL ACTION BUTTONS (Subscribe, Add, More options)
            else if (isActionElement(combined, desc, text, node.isClickable)) {
                val actionName = resolveActionName(desc, text)
                if (actionName.isNotBlank() && seenBounds.add(boundsKey)) {
                    detectedTarget = ControlFeatureTarget(
                        id = viewId.ifBlank { "action_${actionName.lowercase()}" },
                        name = actionName,
                        category = FeatureCategory.ACTION,
                        bounds = Rect(bounds),
                        node = node
                    )
                }
            }

            detectedTarget?.let { outList.add(it) }
        }

        // Recurse children
        val childCount = node.childCount
        for (i in 0 until childCount) {
            val child = node.getChild(i) ?: continue
            traverseNodeForFeatures(child, outList, seenBounds)
        }
    }

    private fun isSearchElement(combined: String, viewId: String, desc: String, text: String): Boolean {
        if (viewId.contains("search_button") || viewId.contains("search_edit_text") || viewId.contains("menu_item_view")) {
            if (combined.contains("search")) return true
        }
        if (desc.equals("Search", ignoreCase = true) || desc.equals("Search YouTube", ignoreCase = true)) {
            return true
        }
        if (text.equals("Search", ignoreCase = true) || text.equals("Search YouTube", ignoreCase = true)) {
            return true
        }
        return false
    }

    private fun isNavTabElement(combined: String, desc: String, text: String): Boolean {
        val targets = listOf("home", "shorts", "subscriptions", "you", "library", "explore", "trending")
        val cleanDesc = desc.lowercase()
        val cleanText = text.lowercase()
        return targets.any { cleanDesc == it || cleanText == it || cleanDesc.startsWith("$it tab") }
    }

    private fun resolveNavName(desc: String, text: String): String {
        val targets = listOf("Home", "Shorts", "Subscriptions", "You", "Library", "Explore", "Trending")
        for (t in targets) {
            if (desc.contains(t, ignoreCase = true) || text.contains(t, ignoreCase = true)) {
                return t
            }
        }
        return text.ifBlank { desc }.take(12)
    }

    private fun isMediaElement(combined: String, desc: String, text: String): Boolean {
        val mediaKeys = listOf("play", "pause", "like", "dislike", "share", "cast", "comments", "download")
        val cleanDesc = desc.lowercase()
        val cleanText = text.lowercase()
        return mediaKeys.any { cleanDesc.contains(it) || cleanText.contains(it) }
    }

    private fun resolveMediaName(desc: String, text: String): String {
        val mediaKeys = listOf("Play", "Pause", "Like", "Dislike", "Share", "Cast", "Comments", "Download")
        for (m in mediaKeys) {
            if (desc.contains(m, ignoreCase = true) || text.contains(m, ignoreCase = true)) {
                return m
            }
        }
        return text.ifBlank { desc }.take(12)
    }

    private fun isActionElement(combined: String, desc: String, text: String, isClickable: Boolean): Boolean {
        if (!isClickable) return false
        val actionKeys = listOf("subscribe", "create", "notifications", "menu", "more options", "filter")
        val clean = "$desc $text".lowercase()
        return actionKeys.any { clean.contains(it) }
    }

    private fun resolveActionName(desc: String, text: String): String {
        val actionKeys = listOf("Subscribe", "Create", "Notifications", "More options", "Filter")
        for (a in actionKeys) {
            if (desc.contains(a, ignoreCase = true) || text.contains(a, ignoreCase = true)) {
                return a
            }
        }
        return text.ifBlank { desc }.take(14)
    }
}
