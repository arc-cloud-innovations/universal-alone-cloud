package com.alone.tools

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.alone.naturallanguage.models.ActionResult
import com.alone.tools.model.ToolDefinition
import com.alone.tools.model.ToolRiskLevel
import com.alone.agent.search.SearchAgent
import com.alone.agent.search.SearchGoal
import com.alone.voice.VoiceLogger

/**
 * Controlled Android application lifecycle tools.
 */
class AppTools(private val context: Context) {

    private val commonPackageMap = mapOf(
        "youtube" to "com.google.android.youtube",
        "chrome" to "com.android.chrome",
        "browser" to "com.android.chrome",
        "maps" to "com.google.android.apps.maps",
        "whatsapp" to "com.whatsapp",
        "settings" to "com.android.settings",
        "camera" to "com.android.camera",
        "spotify" to "com.spotify.music"
    )

    fun getTools(): List<ToolDefinition> = listOf(
        ToolDefinition(
            name = "open_app",
            description = "Launches an application by name or package name",
            parametersSchema = mapOf("appName" to "String"),
            riskLevel = ToolRiskLevel.LOW,
            execute = { params ->
                val appName = params["appName"]?.toString() ?: params["application"]?.toString() ?: ""
                VoiceLogger.tool("Executing open_app for: \"$appName\"")
                openApp(appName)
            }
        ),

        ToolDefinition(
            name = "open_application",
            description = "Standard Action: Launches an application by name or package name",
            parametersSchema = mapOf("application" to "String"),
            riskLevel = ToolRiskLevel.LOW,
            execute = { params ->
                val app = params["application"]?.toString() ?: params["appName"]?.toString() ?: ""
                VoiceLogger.tool("Executing open_application for: \"$app\"")
                openApp(app)
            }
        ),

        ToolDefinition(
            name = "wait_for_application",
            description = "Standard Action: Waits until the target application is foreground and ready",
            parametersSchema = mapOf("application" to "String"),
            riskLevel = ToolRiskLevel.LOW,
            execute = { params ->
                val app = params["application"]?.toString() ?: params["appName"]?.toString() ?: ""
                VoiceLogger.tool("Executing wait_for_application for: \"$app\"")
                waitForAppReady(app)
            }
        ),

        ToolDefinition(
            name = "open_and_search",
            description = "Opens an application (e.g. YouTube, Google, Chrome, Play Store, Spotify, Maps) and searches for a specific query directly",
            parametersSchema = mapOf("appName" to "String", "query" to "String"),
            riskLevel = ToolRiskLevel.LOW,
            execute = { params ->
                val appName = params["appName"]?.toString() ?: "YouTube"
                val query = params["query"]?.toString() ?: ""
                VoiceLogger.tool("Executing open_and_search for: app=\"$appName\", query=\"$query\"")
                openAppAndSearch(appName, query)
            }
        ),

        ToolDefinition(
            name = "app_search",
            description = "Searches for a query within an application or the currently active application",
            parametersSchema = mapOf("query" to "String", "appName" to "String"),
            riskLevel = ToolRiskLevel.LOW,
            execute = { params ->
                val query = params["query"]?.toString() ?: ""
                val appName = params["appName"]?.toString() ?: "YouTube"
                VoiceLogger.tool("Executing app_search for: app=\"$appName\", query=\"$query\"")
                openAppAndSearch(appName, query)
            }
        ),

        ToolDefinition(
            name = "close_app",
            description = "Closes active app and returns to Home screen",
            riskLevel = ToolRiskLevel.LOW,
            execute = {
                val intent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
                ActionResult.success("close_app", "Returned to home screen.")
            }
        ),

        ToolDefinition(
            name = "get_installed_apps",
            description = "Returns list of installed application names",
            riskLevel = ToolRiskLevel.LOW,
            execute = {
                val pm = context.packageManager
                val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
                    .map { pm.getApplicationLabel(it).toString() }
                    .filter { it.isNotBlank() }
                    .distinct()
                ActionResult.success("get_installed_apps", "Retrieved ${apps.size} installed apps", data = apps)
            }
        ),
        // State-driven search using SearchAgent for robust in-app search
        ToolDefinition(
            name = "search_application",
            description = "Stateful in-app search using SearchAgent for robust search functionality.",
            parametersSchema = mapOf("application" to "String", "query" to "String"),
            riskLevel = ToolRiskLevel.LOW,
            execute = { params ->
                val app = params["application"]?.toString() ?: ""
                val query = params["query"]?.toString() ?: ""
                SearchAgent(context).executeSearchGoal(SearchGoal(application = app, query = query))
            }
        )
    )

    private fun openAppAndSearch(appName: String, query: String): ActionResult {
        val action = com.alone.actions.OpenAppAction(context)
        val res = action.executeSearch(appName, query)
        return ActionResult(
            success = res.success,
            action = "open_and_search",
            message = res.message,
            targetPackage = res.targetPackage,
            data = mapOf("app" to appName, "query" to query)
        )
    }

    private fun openApp(appName: String): ActionResult {
        // Defensive check: if appName contains a search directive, route directly to openAppAndSearch
        val searchSplitMatch = Regex("^(.*?)\\s+(?:and\\s+|then\\s+|to\\s+)?(?:search(?:\\s+for)?|find|play)\\s+(.+)$", RegexOption.IGNORE_CASE).find(appName)
        if (searchSplitMatch != null) {
            val app = searchSplitMatch.groupValues[1].trim()
            val query = searchSplitMatch.groupValues[2].trim()
            if (app.isNotBlank() && query.isNotBlank()) {
                return openAppAndSearch(app, query)
            }
        }

        val lower = appName.lowercase().trim()
        val pkg = commonPackageMap[lower] ?: resolvePackageByName(appName)

        if (pkg == null) {
            return ActionResult.failure("open_app", "Application \"$appName\" is not installed on this device.")
        }

        return try {
            val intent = context.packageManager.getLaunchIntentForPackage(pkg)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                ActionResult.success("open_app", "Opened $appName", targetPackage = pkg)
            } else {
                ActionResult.failure("open_app", "Application \"$appName\" not available.")
            }
        } catch (e: Exception) {
            ActionResult.failure("open_app", "Failed to launch $appName: ${e.message}")
        }
    }

    private fun waitForAppReady(appName: String): ActionResult {
        val lower = appName.lowercase().trim()
        val expectedPkg = commonPackageMap[lower] ?: resolvePackageByName(appName)
        val startTime = System.currentTimeMillis()
        val timeoutMs = 3000L

        while (System.currentTimeMillis() - startTime < timeoutMs) {
            val a11y = com.alone.accessibility.AloneAccessibilityService.instance
            val root = a11y?.rootInActiveWindow
            val currentPkg = root?.packageName?.toString()
                ?: com.alone.screen.CurrentAppDetector(context).getCurrentForegroundPackage()

            if (expectedPkg != null && currentPkg != null && currentPkg.contains(expectedPkg, ignoreCase = true)) {
                VoiceLogger.tool("Application $appName ($currentPkg) is ready and foreground.")
                return ActionResult.success("wait_for_application", "$appName is ready.", targetPackage = currentPkg)
            }
            if (expectedPkg == null && currentPkg != null && !currentPkg.contains("com.alone", ignoreCase = true)) {
                return ActionResult.success("wait_for_application", "$appName is foreground ($currentPkg).", targetPackage = currentPkg)
            }
            try { Thread.sleep(200) } catch (e: Exception) {}
        }
        return ActionResult.success("wait_for_application", "Proceeding with $appName ready check completed.", targetPackage = expectedPkg)
    }

    private fun resolvePackageByName(appName: String): String? {
        val pm = context.packageManager
        val installed = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        for (info in installed) {
            val label = pm.getApplicationLabel(info).toString()
            if (label.equals(appName, ignoreCase = true) || label.contains(appName, ignoreCase = true)) {
                return info.packageName
            }
        }
        return null
    }
}
