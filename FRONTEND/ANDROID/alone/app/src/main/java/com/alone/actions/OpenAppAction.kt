package com.alone.actions

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class OpenAppAction(private val context: Context) {

    companion object {
        private const val TAG = "OpenAppAction"

        private val KNOWN_PACKAGES = mapOf(
            "youtube" to "com.google.android.youtube",
            "chrome" to "com.android.chrome",
            "maps" to "com.google.android.apps.maps",
            "gmail" to "com.google.android.gm",
            "whatsapp" to "com.whatsapp",
            "spotify" to "com.spotify.music"
        )
    }

    fun execute(appName: String): ActionResult {
        val cleanName = appName.trim().lowercase()
        Log.i(TAG, "Attempting to open application: $appName")

        // 0. Compound search directive check (e.g. "YouTube and search for Telugu movies")
        val searchSplitMatch = Regex("^(.*?)\\s+(?:and\\s+|then\\s+|to\\s+)?(?:search(?:\\s+for)?|find|play)\\s+(.+)$", RegexOption.IGNORE_CASE).find(appName)
        if (searchSplitMatch != null) {
            val extractedApp = searchSplitMatch.groupValues[1].trim()
            val extractedQuery = searchSplitMatch.groupValues[2].trim()
            if (extractedApp.isNotBlank() && extractedQuery.isNotBlank()) {
                return executeSearch(extractedApp, extractedQuery)
            }
        }

        // 1. Settings special handling
        if (cleanName.contains("setting")) {
            val intent = Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return ActionResult(
                success = true,
                action = "OPEN_APPLICATION",
                message = "Settings opened.",
                targetPackage = "com.android.settings"
            )
        }

        // 2. Camera special handling
        if (cleanName.contains("camera")) {
            val cameraIntent = Intent("android.media.action.STILL_IMAGE_CAMERA").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (cameraIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(cameraIntent)
                return ActionResult(
                    success = true,
                    action = "OPEN_APPLICATION",
                    message = "Camera opened.",
                    targetPackage = "camera"
                )
            }
        }

        // 3. WhatsApp special handling
        if (cleanName.contains("whatsapp")) {
            val candidates = listOf("com.whatsapp", "com.whatsapp.w4b")
            for (pkg in candidates) {
                val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)
                if (launchIntent != null) {
                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launchIntent)
                    return ActionResult(
                        success = true,
                        action = "OPEN_APPLICATION",
                        message = "Opening WhatsApp.",
                        targetPackage = pkg
                    )
                }
            }
        }

        // 4. Known package lookup
        val knownPackage = KNOWN_PACKAGES[cleanName]
        if (knownPackage != null) {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(knownPackage)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
                return ActionResult(
                    success = true,
                    action = "OPEN_APPLICATION",
                    message = "$appName opened.",
                    targetPackage = knownPackage
                )
            }
        }

        // 5. PackageManager search across all installed launcher applications
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolvedApps = pm.queryIntentActivities(mainIntent, 0)
        for (resolveInfo in resolvedApps) {
            val label = resolveInfo.loadLabel(pm).toString().lowercase()
            if (label.contains(cleanName) || cleanName.contains(label)) {
                val pkgName = resolveInfo.activityInfo.packageName
                val launchIntent = pm.getLaunchIntentForPackage(pkgName)
                if (launchIntent != null) {
                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launchIntent)
                    return ActionResult(
                        success = true,
                        action = "OPEN_APPLICATION",
                        message = "$appName opened.",
                        targetPackage = pkgName
                    )
                }
            }
        }

        Log.w(TAG, "Could not find an installed application matching '$appName'")
        return ActionResult(
            success = false,
            action = "OPEN_APPLICATION",
            message = "Could not find $appName installed on this phone."
        )
    }

    /**
     * Directly executes an in-app or application-targeted search.
     * Supports direct search intents, deep links, and UI accessibility search execution.
     */
    fun executeSearch(appName: String, query: String): ActionResult {
        val cleanApp = if (appName.contains("systemui", ignoreCase = true) || appName.contains("system ui", ignoreCase = true) || appName.isBlank()) {
            "youtube"
        } else {
            appName.trim().lowercase()
        }
        val cleanQuery = query.trim().removeSuffix(".").removeSuffix("!").removeSuffix("?").trim()
        Log.i(TAG, "Executing in-app search: app='$appName' (clean='$cleanApp'), query='$cleanQuery'")

        // 1. YouTube Search
        if (cleanApp.contains("youtube")) {
            val uri = android.net.Uri.parse("https://www.youtube.com/results?search_query=" + android.net.Uri.encode(cleanQuery))
            val ytIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage("com.google.android.youtube")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (ytIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(ytIntent)
                return ActionResult(
                    success = true,
                    action = "OPEN_AND_SEARCH",
                    message = "Searching YouTube for \"$cleanQuery\".",
                    targetPackage = "com.google.android.youtube"
                )
            } else {
                val fallbackIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallbackIntent)
                return ActionResult(
                    success = true,
                    action = "OPEN_AND_SEARCH",
                    message = "Searching YouTube for \"$cleanQuery\".",
                    targetPackage = "browser"
                )
            }
        }

        // 2. Google / Google Search
        if (cleanApp == "google" || cleanApp.contains("google search") || cleanApp == "search") {
            try {
                val searchIntent = Intent(Intent.ACTION_WEB_SEARCH).apply {
                    putExtra(android.app.SearchManager.QUERY, cleanQuery)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(searchIntent)
                return ActionResult(
                    success = true,
                    action = "OPEN_AND_SEARCH",
                    message = "Searching Google for \"$cleanQuery\".",
                    targetPackage = "com.google.android.googlequicksearchbox"
                )
            } catch (e: Exception) {
                val uri = android.net.Uri.parse("https://www.google.com/search?q=" + android.net.Uri.encode(cleanQuery))
                val viewIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(viewIntent)
                return ActionResult(
                    success = true,
                    action = "OPEN_AND_SEARCH",
                    message = "Searching Google for \"$cleanQuery\".",
                    targetPackage = "browser"
                )
            }
        }

        // 3. Chrome
        if (cleanApp.contains("chrome") || cleanApp.contains("browser")) {
            val uri = android.net.Uri.parse("https://www.google.com/search?q=" + android.net.Uri.encode(cleanQuery))
            val chromeIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage("com.android.chrome")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (chromeIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(chromeIntent)
                return ActionResult(
                    success = true,
                    action = "OPEN_AND_SEARCH",
                    message = "Searching Chrome for \"$cleanQuery\".",
                    targetPackage = "com.android.chrome"
                )
            } else {
                val viewIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(viewIntent)
                return ActionResult(
                    success = true,
                    action = "OPEN_AND_SEARCH",
                    message = "Searching for \"$cleanQuery\".",
                    targetPackage = "browser"
                )
            }
        }

        // 4. Google Maps
        if (cleanApp.contains("map")) {
            val mapUri = android.net.Uri.parse("geo:0,0?q=" + android.net.Uri.encode(cleanQuery))
            val mapIntent = Intent(Intent.ACTION_VIEW, mapUri).apply {
                setPackage("com.google.android.apps.maps")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (mapIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(mapIntent)
                return ActionResult(
                    success = true,
                    action = "OPEN_AND_SEARCH",
                    message = "Searching Maps for \"$cleanQuery\".",
                    targetPackage = "com.google.android.apps.maps"
                )
            }
        }

        // 5. Play Store
        if (cleanApp.contains("play store") || cleanApp.contains("playstore") || cleanApp.contains("vending") || cleanApp.contains("google play") || cleanApp == "store") {
            val storeUri = android.net.Uri.parse("market://search?q=" + android.net.Uri.encode(cleanQuery))
            val storeIntent = Intent(Intent.ACTION_VIEW, storeUri).apply {
                setPackage("com.android.vending")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (storeIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(storeIntent)
                return ActionResult(
                    success = true,
                    action = "OPEN_AND_SEARCH",
                    message = "Searching Play Store for \"$cleanQuery\".",
                    targetPackage = "com.android.vending"
                )
            }
        }

        // 6. Spotify
        if (cleanApp.contains("spotify")) {
            val spotUri = android.net.Uri.parse("spotify:search:" + android.net.Uri.encode(cleanQuery))
            val spotIntent = Intent(Intent.ACTION_VIEW, spotUri).apply {
                setPackage("com.spotify.music")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (spotIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(spotIntent)
                return ActionResult(
                    success = true,
                    action = "OPEN_AND_SEARCH",
                    message = "Searching Spotify for \"$cleanQuery\".",
                    targetPackage = "com.spotify.music"
                )
            }
        }

        // 7. Generic Installed Application: open app and execute in-app accessibility search
        val openResult = execute(appName)
        if (openResult.success && openResult.targetPackage != null) {
            val pkg = openResult.targetPackage
            // Try standard Android ACTION_SEARCH intent first
            val appSearchIntent = Intent(Intent.ACTION_SEARCH).apply {
                setPackage(pkg)
                putExtra(android.app.SearchManager.QUERY, cleanQuery)
                putExtra("query", cleanQuery)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (appSearchIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(appSearchIntent)
            } else {
                CoroutineScope(Dispatchers.Default).launch {
                    delay(800)
                    try {
                        com.alone.agent.screen.ApplicationDiscoveryAgent(context).executeInAppSearch(cleanQuery)
                    } catch (e: Exception) {
                        Log.w(TAG, "In-app accessibility search execution exception: ${e.message}")
                    }
                }
            }
            return ActionResult(
                success = true,
                action = "OPEN_AND_SEARCH",
                message = "Opened $appName and searching for \"$cleanQuery\".",
                targetPackage = pkg
            )
        }

        // Fallback to Google Web Search rather than returning failure
        val uri = android.net.Uri.parse("https://www.google.com/search?q=" + android.net.Uri.encode(cleanQuery))
        val viewIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(viewIntent)
            return ActionResult(
                success = true,
                action = "OPEN_AND_SEARCH",
                message = "Searching for \"$cleanQuery\".",
                targetPackage = "browser"
            )
        } catch (e: Exception) {
            Log.e(TAG, "Search fallback failed: ${e.message}")
        }

        return ActionResult(
            success = false,
            action = "OPEN_AND_SEARCH",
            message = "Could not execute search for \"$cleanQuery\"."
        )
    }
}

