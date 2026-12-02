package com.alone

import com.alone.agent.app.ScreenContext
import com.alone.agent.device.apps.ApplicationCategory
import com.alone.agent.device.apps.ApplicationVisibility
import com.alone.agent.device.apps.InstalledApplication
import com.alone.agent.device.collectors.DeviceInfoCollector
import com.alone.agent.device.control.DeviceAction
import com.alone.agent.device.model.BatteryInfo
import com.alone.agent.device.model.DataResult
import com.alone.agent.device.model.DataStatus
import com.alone.agent.device.model.DeviceInfo
import com.alone.agent.device.workspace.DeviceWorkspaceManager
import com.alone.brain.StructuredIntent
import com.alone.brain.boundary.ActionValidator
import com.alone.brain.boundary.ValidationStage
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * PHASE 15 — CONCRETE ANDROID IMPLEMENTATION BOUNDARIES
 * Unit test suite verifying architecture, truthfulness, data models,
 * action validation, security allowlists, and workspace isolation.
 */
class Phase15BoundariesTest {

    @Test
    fun testDataStatusAndTruthfulnessContract() {
        // 15.22 Truthfulness: Never convert unknown to false or unavailable to 0
        val successRes = DataResult.success("Good data")
        assertEquals(DataStatus.SUCCESS, successRes.status)
        assertEquals("Good data", successRes.data)

        val notAvailRes = DataResult.notAvailable<Int>("Temperature sensor not exposed")
        assertEquals(DataStatus.NOT_AVAILABLE, notAvailRes.status)
        assertNull(notAvailRes.data)
        assertEquals("Temperature sensor not exposed", notAvailRes.reason)

        val limitedRes = DataResult.limited(listOf("AppA"), "Package visibility restricted")
        assertEquals(DataStatus.LIMITED, limitedRes.status)
        assertEquals(1, limitedRes.data?.size)
    }

    @Test
    fun testBatteryInfoPreservesNullWhenUnavailable() {
        // 15.6 Battery Boundary: If temperature is unavailable, must be null, never 0.0
        val battery = BatteryInfo(
            percentage = 75,
            isCharging = true,
            status = "CHARGING",
            powerSource = "USB",
            health = "GOOD",
            temperature = null,
            voltage = 4150,
            currentNowMicroamperes = null
        )

        assertEquals(75, battery.percentage)
        assertTrue(battery.isCharging)
        assertEquals("USB", battery.powerSource)
        assertNull("Temperature must be null when unavailable, not 0.0", battery.temperature)
        assertNull("Current must be null when unavailable, not 0", battery.currentNowMicroamperes)
    }

    @Test
    fun testDeviceInfoCollectorUsesPublicBuildApis() {
        // 15.2 Android API Boundary
        val collector = DeviceInfoCollector()
        val result = collector.collect()

        assertEquals(DataStatus.SUCCESS, result.status)
        val info = result.data
        assertNotNull(info)
        assertNotNull(info?.manufacturer)
        assertNotNull(info?.model)
        assertNotNull(info?.osRelease)
        assertTrue(info?.sdkInt ?: 0 >= 0)
    }

    @Test
    fun testInstalledApplicationCategorization() {
        // 15.3 Application Discovery Boundary
        val sysApp = InstalledApplication(
            packageName = "com.android.settings",
            label = "Settings",
            category = ApplicationCategory.SYSTEM_APPLICATION,
            visibility = ApplicationVisibility.LAUNCHABLE_APPLICATION,
            isLaunchable = true
        )
        assertTrue(sysApp.isLaunchable)
        assertEquals(ApplicationCategory.SYSTEM_APPLICATION, sysApp.category)

        val userApp = InstalledApplication(
            packageName = "com.example.notes",
            label = "Notes",
            category = ApplicationCategory.USER_APPLICATION,
            visibility = ApplicationVisibility.LAUNCHABLE_APPLICATION,
            isLaunchable = true
        )
        assertEquals(ApplicationCategory.USER_APPLICATION, userApp.category)
    }

    @Test
    fun testScreenContextContainsOnlyMinimalControls() {
        // 15.11 Screen Reading Boundary: minimal necessary controls, no passwords
        val screenContext = ScreenContext(
            packageName = "com.google.android.youtube",
            screen = "search",
            visibleControls = listOf("Search", "Home", "Shorts", "Subscriptions")
        )
        assertEquals("com.google.android.youtube", screenContext.packageName)
        assertEquals("search", screenContext.screen)
        assertEquals(4, screenContext.visibleControls.size)
        assertTrue(screenContext.visibleControls.contains("Search"))
    }

    @Test
    fun testDeviceActionHierarchy() {
        // 15.14 Device Control Boundary
        val launchAction: DeviceAction = DeviceAction.LaunchApplication("com.google.android.youtube")
        val wifiAction: DeviceAction = DeviceAction.OpenWifiSettings
        val flashAction: DeviceAction = DeviceAction.SetFlashlight(true)

        assertTrue(launchAction is DeviceAction.LaunchApplication)
        assertEquals("com.google.android.youtube", (launchAction as DeviceAction.LaunchApplication).packageName)
        assertTrue(wifiAction is DeviceAction.OpenWifiSettings)
        assertTrue(flashAction is DeviceAction.SetFlashlight)
        assertTrue((flashAction as DeviceAction.SetFlashlight).enabled)
    }

    @Test
    fun testActionValidatorRejectsDangerousShellCommands() {
        // 15.18 & 15.19 No Direct AI-to-System Access / Safety Validation
        val fakeContext = FakeContext()
        val validator = ActionValidator(fakeContext)

        val badAdbIntent = StructuredIntent(
            intent = "BATTERY_INFO",
            target = "adb shell dumpsys battery",
            raw_text = "adb shell dumpsys battery"
        )
        val res1 = validator.validateIntent(badAdbIntent)
        assertFalse("Validator must block adb shell patterns", res1.isValid)
        assertEquals(ValidationStage.SAFETY, res1.stage)

        val badSuIntent = StructuredIntent(
            intent = "SYSTEM_INFO",
            target = "su -c id",
            raw_text = "run su"
        )
        val res2 = validator.validateIntent(badSuIntent)
        assertFalse("Validator must block su/root commands", res2.isValid)
        assertEquals(ValidationStage.SAFETY, res2.stage)

        val badCodeIntent = StructuredIntent(
            intent = "OPEN_SETTINGS",
            target = "eval(process.exit())",
            raw_text = "eval(process.exit())"
        )
        val res3 = validator.validateIntent(badCodeIntent)
        assertFalse("Validator must block code eval injection", res3.isValid)
        assertEquals(ValidationStage.SAFETY, res3.stage)
    }

    @Test
    fun testActionValidatorAcceptsAllowlistedCleanActions() {
        val fakeContext = FakeContext()
        val validator = ActionValidator(fakeContext)

        val cleanIntent = StructuredIntent(
            intent = "BATTERY_INFO",
            target = "battery",
            raw_text = "How much battery do I have?"
        )
        val res = validator.validateIntent(cleanIntent)
        assertTrue("Clean allowlisted action must pass validation", res.isValid)
        assertEquals(ValidationStage.PASSED, res.stage)

        val listAppsIntent = StructuredIntent(
            intent = "LIST_APPLICATIONS",
            target = "system",
            parameters = mapOf("type" to "system"),
            raw_text = "can you list out the system applications"
        )
        val listRes = validator.validateIntent(listAppsIntent)
        assertTrue("LIST_APPLICATIONS must pass validation", listRes.isValid)
        assertEquals(ValidationStage.PASSED, listRes.stage)
    }

    @Test
    fun testSystemApplicationsIntentParsing() {
        val queries = listOf(
            "can you list out the system applications",
            "can u list out the system application s",
            "list system apps",
            "show system applications",
            "what system apps are installed"
        )

        for (q in queries) {
            val intent = com.alone.brain.IntentParser.fallbackParse(q)
            assertEquals("Query '$q' should parse to LIST_APPLICATIONS", "LIST_APPLICATIONS", intent.intent)
            assertEquals("Query '$q' target should be 'system'", "system", intent.target)
        }
    }

    @Test
    fun testDeviceWorkspaceBlocksSensitiveData() {
        // 15.16 Workspace Storage Boundary: Never store passwords, tokens, or secret keys
        val tempDir = Files.createTempDirectory("alone_test_workspace").toFile()
        val fakeContext = FakeContext(filesDir = tempDir)
        val workspace = DeviceWorkspaceManager(fakeContext)

        // Try to save password or secret token
        val sensitiveData = mapOf(
            "account" to "user@example.com",
            "password" to "super_secret_password_123"
        )
        val savedSensitive = workspace.saveSnapshot("credentials.json", sensitiveData)
        assertFalse("DeviceWorkspaceManager must block saving passwords", savedSensitive)

        // Safe device data should save cleanly
        val safeData = mapOf(
            "model" to "Pixel 8",
            "batteryPercent" to 85,
            "status" to "GOOD"
        )
        val savedSafe = workspace.saveSnapshot("device_info.json", safeData)
        assertTrue("Safe metadata should be persisted", savedSafe)

        val content = workspace.readSnapshot("device_info.json")
        assertNotNull(content)
        assertTrue(content!!.contains("Pixel 8"))

        tempDir.deleteRecursively()
    }

    @Test
    fun testAloneToolRegistryHasListApplicationsTool() {
        val fakeContext = FakeContext()
        val registry = com.alone.brain.tools.AloneToolRegistry(fakeContext)
        val tool = registry.getTool("list_applications")
        assertNotNull("AloneToolRegistry must contain 'list_applications' tool", tool)
        assertEquals(com.alone.brain.tools.RiskLevel.LOW, tool?.riskLevel)
        assertTrue(tool?.parameters?.containsKey("type") == true)
    }

    @Test
    fun testAloneLocalCommandRouterHandlesListApplicationsDirectly() {
        val fakeContext = FakeContext()
        val router = com.alone.assistant.router.AloneLocalCommandRouter(fakeContext)
        val result = router.routeAndExecute("can u list out the system application s")
        assertTrue("Router must directly handle app listing on-device", result.handled)
        assertEquals("LIST_APPLICATIONS", result.actionType)
        assertEquals("system", result.target)
        assertTrue(result.spokenResponse.isNotBlank())
        assertFalse("Spoken response must not be generic LLM hallucination", result.spokenResponse.contains("Mistral Brain"))
    }
}

/**
 * Minimal fake Android Context for unit testing without instrumentation.
 */
private class FakeContext(
    private val filesDir: File = File(System.getProperty("java.io.tmpdir"), "alone_test_files")
) : android.content.ContextWrapper(null) {

    init {
        if (!filesDir.exists()) filesDir.mkdirs()
    }

    override fun getFilesDir(): File = filesDir

    override fun getApplicationContext(): android.content.Context = this

    override fun getPackageName(): String = "com.alone"

    override fun getSystemService(name: String): Any? = null
}
