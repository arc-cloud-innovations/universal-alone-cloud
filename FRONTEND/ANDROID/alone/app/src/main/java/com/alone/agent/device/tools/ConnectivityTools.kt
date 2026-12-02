package com.alone.agent.device.tools

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.nfc.NfcAdapter
import android.os.Build
import android.provider.Settings
import android.util.Log
import com.alone.agent.device.DeviceTool
import com.alone.agent.device.DeviceToolResult
import com.alone.agent.device.RiskLevel

/**
 * Wi-Fi connectivity query and hardware controls.
 * Validates hardware feature presence before execution and verifies physical state before responding.
 */
class WiFiTool(private val context: Context) : DeviceTool {
    override val name: String = "WiFiTool"
    override val category: String = "Connectivity"
    override val riskLevel: RiskLevel = RiskLevel.MEDIUM

    override fun isSupported(): Boolean {
        return context.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI)
    }

    override fun execute(action: String, parameters: Map<String, Any>): DeviceToolResult {
        if (!isSupported()) {
            return DeviceToolResult(
                toolName = name,
                action = action,
                success = false,
                verified = true,
                message = "Wi-Fi is not supported on this device."
            )
        }

        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

        if (wifiManager == null) {
            return DeviceToolResult(
                toolName = name,
                action = action,
                success = false,
                verified = true,
                message = "Wi-Fi service is unavailable on this device."
            )
        }

        return when (action.uppercase()) {
            "QUERY", "STATUS", "IS_ON" -> {
                val isEnabled = wifiManager.isWifiEnabled
                val activeNetwork = connectivityManager?.activeNetwork
                val caps = connectivityManager?.getNetworkCapabilities(activeNetwork)
                val isConnected = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true

                val message = if (isConnected) {
                    val ssid = wifiManager.connectionInfo?.ssid?.replace("\"", "") ?: ""
                    if (ssid.isNotBlank() && ssid != "<unknown ssid>") {
                        "Wi-Fi is on and connected to $ssid."
                    } else {
                        "Wi-Fi is on and connected."
                    }
                } else if (isEnabled) {
                    "Wi-Fi is on, but not connected to a network."
                } else {
                    "Wi-Fi is turned off."
                }

                DeviceToolResult(
                    toolName = name,
                    action = action,
                    success = true,
                    verified = true,
                    message = message,
                    data = mapOf("enabled" to isEnabled, "connected" to isConnected)
                )
            }

            "TURN_ON", "TURN_OFF", "TOGGLE" -> {
                val turnOn = if (action.uppercase() == "TOGGLE") {
                    !wifiManager.isWifiEnabled
                } else {
                    action.uppercase() == "TURN_ON"
                }

                // Check if already in requested state
                if (turnOn && wifiManager.isWifiEnabled) {
                    return DeviceToolResult(
                        toolName = name,
                        action = action,
                        success = true,
                        verified = true,
                        message = "Wi-Fi is already on."
                    )
                }
                if (!turnOn && !wifiManager.isWifiEnabled) {
                    return DeviceToolResult(
                        toolName = name,
                        action = action,
                        success = true,
                        verified = true,
                        message = "Wi-Fi is already turned off."
                    )
                }

                // 1. Root / Shell command attempt (instant hardware control without opening UI)
                val rootCmd = if (turnOn) "svc wifi enable" else "svc wifi disable"
                if (tryRootToggle(rootCmd)) {
                    for (i in 0 until 6) {
                        try { Thread.sleep(100) } catch (e: Exception) {}
                        if (wifiManager.isWifiEnabled == turnOn) {
                            return DeviceToolResult(
                                toolName = name,
                                action = action,
                                success = true,
                                verified = true,
                                message = if (turnOn) "Wi-Fi turned on." else "Wi-Fi turned off."
                            )
                        }
                    }
                }

                // 2. Direct hardware toggle attempt
                var directToggled = false
                try {
                    @Suppress("DEPRECATION")
                    directToggled = wifiManager.setWifiEnabled(turnOn)
                } catch (e: Exception) {
                    Log.d("WiFiTool", "Direct setWifiEnabled failed: ${e.message}")
                    directToggled = false
                }

                // Verify hardware state transition
                var confirmed = false
                if (directToggled) {
                    for (i in 0 until 6) {
                        val current = wifiManager.isWifiEnabled
                        if (turnOn && (current || wifiManager.wifiState == WifiManager.WIFI_STATE_ENABLING)) {
                            confirmed = true
                            break
                        } else if (!turnOn && (!current || wifiManager.wifiState == WifiManager.WIFI_STATE_DISABLING)) {
                            confirmed = true
                            break
                        }
                        try { Thread.sleep(150) } catch (e: Exception) {}
                    }
                }

                if (confirmed) {
                    return DeviceToolResult(
                        toolName = name,
                        action = action,
                        success = true,
                        verified = true,
                        message = if (turnOn) "Wi-Fi turned on." else "Wi-Fi turned off."
                    )
                }

                // 3. Automated Settings Panel toggle with Accessibility Service
                val panelIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Intent(Settings.Panel.ACTION_WIFI).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
                } else {
                    Intent(Settings.ACTION_WIFI_SETTINGS).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
                }

                val launched = try {
                    context.startActivity(panelIntent)
                    true
                } catch (e: Exception) {
                    try {
                        context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        })
                        true
                    } catch (e2: Exception) {
                        false
                    }
                }

                val a11y = com.alone.accessibility.AloneAccessibilityService.instance
                if (a11y != null && launched) {
                    val toggled = a11y.toggleSettingSwitch(turnOn, listOf("Wi-Fi", "Wifi", "Internet", "Use Wi-Fi", "Use Wi‑Fi"))
                    if (toggled) {
                        confirmed = true
                    }
                }

                if (confirmed) {
                    DeviceToolResult(
                        toolName = name,
                        action = action,
                        success = true,
                        verified = true,
                        message = if (turnOn) "Wi-Fi turned on." else "Wi-Fi turned off."
                    )
                } else if (a11y == null) {
                    DeviceToolResult(
                        toolName = name,
                        action = action,
                        success = false,
                        verified = false,
                        message = "Please enable ALONE in Accessibility Settings so I can toggle Wi-Fi automatically.",
                        fallback = "OPEN_A11Y_SETTINGS"
                    )
                } else {
                    DeviceToolResult(
                        toolName = name,
                        action = action,
                        success = launched,
                        verified = false,
                        message = if (turnOn) "I've opened Wi-Fi settings so you can switch it on." else "I've opened Wi-Fi settings so you can switch it off.",
                        fallback = "OPEN_WIFI_SETTINGS"
                    )
                }
            }

            "OPEN_SETTINGS", "SETTINGS" -> {
                val intent = Intent(Settings.ACTION_WIFI_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
                DeviceToolResult(
                    toolName = name,
                    action = action,
                    success = true,
                    verified = true,
                    message = "Opened Wi-Fi settings."
                )
            }

            else -> DeviceToolResult(
                toolName = name,
                action = action,
                success = false,
                verified = false,
                message = "Unsupported Wi-Fi action: $action"
            )
        }
    }
}

private fun tryRootToggle(cmd: String): Boolean {
    return try {
        val process = Runtime.getRuntime().exec(arrayOf("su", "-c", cmd))
        process.waitFor() == 0
    } catch (e: Exception) {
        false
    }
}

/**
 * Bluetooth connectivity query and hardware controls.
 * Directly activates or disables Bluetooth hardware and verifies physical state.
 */
class BluetoothTool(private val context: Context) : DeviceTool {
    override val name: String = "BluetoothTool"
    override val category: String = "Connectivity"
    override val riskLevel: RiskLevel = RiskLevel.MEDIUM

    override fun isSupported(): Boolean {
        return context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)
    }

    @android.annotation.SuppressLint("MissingPermission")
    override fun execute(action: String, parameters: Map<String, Any>): DeviceToolResult {
        if (!isSupported()) {
            return DeviceToolResult(
                toolName = name,
                action = action,
                success = false,
                verified = true,
                message = "Bluetooth is not supported on this device."
            )
        }

        val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = bluetoothManager?.adapter ?: BluetoothAdapter.getDefaultAdapter()

        if (adapter == null) {
            return DeviceToolResult(
                toolName = name,
                action = action,
                success = false,
                verified = true,
                message = "Bluetooth hardware is not available on this device."
            )
        }

        return when (action.uppercase()) {
            "QUERY", "STATUS", "IS_ON" -> {
                val isEnabled = adapter.isEnabled
                DeviceToolResult(
                    toolName = name,
                    action = action,
                    success = true,
                    verified = true,
                    message = if (isEnabled) "Bluetooth is on." else "Bluetooth is turned off.",
                    data = mapOf("enabled" to isEnabled)
                )
            }

            "TURN_ON", "ENABLE", "ON" -> {
                if (adapter.isEnabled) {
                    return DeviceToolResult(
                        toolName = name,
                        action = action,
                        success = true,
                        verified = true,
                        message = "Bluetooth is already on."
                    )
                }

                // 1. Root / Shell command attempt
                if (tryRootToggle("svc bluetooth enable")) {
                    for (i in 0 until 6) {
                        try { Thread.sleep(100) } catch (e: Exception) {}
                        if (adapter.isEnabled) {
                            return DeviceToolResult(
                                toolName = name,
                                action = action,
                                success = true,
                                verified = true,
                                message = "Bluetooth turned on."
                            )
                        }
                    }
                }

                // 2. Direct hardware toggle attempt
                @Suppress("DEPRECATION")
                var directToggled = try {
                    adapter.enable()
                } catch (e: Exception) {
                    Log.w("BluetoothTool", "Direct adapter.enable failed: ${e.message}")
                    false
                }

                // Verify hardware transition
                var confirmed = false
                if (directToggled) {
                    for (i in 0 until 6) {
                        if (adapter.isEnabled || adapter.state == BluetoothAdapter.STATE_TURNING_ON || adapter.state == BluetoothAdapter.STATE_ON) {
                            confirmed = true
                            break
                        }
                        try { Thread.sleep(150) } catch (e: Exception) {}
                    }
                }

                if (confirmed) {
                    return DeviceToolResult(
                        toolName = name,
                        action = action,
                        success = true,
                        verified = true,
                        message = "Bluetooth turned on."
                    )
                }

                // 3. Automated Dialog / Settings via Accessibility Service
                val a11y = com.alone.accessibility.AloneAccessibilityService.instance
                val reqIntent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                val promptLaunched = try {
                    context.startActivity(reqIntent)
                    true
                } catch (e: Exception) {
                    false
                }

                if (promptLaunched && a11y != null) {
                    val dialogConfirmed = a11y.confirmSystemDialog(listOf("Allow", "Turn on", "Enable"))
                    if (dialogConfirmed) {
                        confirmed = true
                    }
                }

                if (!confirmed) {
                    val settingsIntent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    try { context.startActivity(settingsIntent) } catch (e: Exception) {}
                    if (a11y != null) {
                        val toggled = a11y.toggleSettingSwitch(true, listOf("Bluetooth", "Use Bluetooth"))
                        if (toggled) {
                            confirmed = true
                        }
                    }
                }

                if (confirmed) {
                    DeviceToolResult(
                        toolName = name,
                        action = action,
                        success = true,
                        verified = true,
                        message = "Bluetooth turned on."
                    )
                } else if (a11y == null) {
                    DeviceToolResult(
                        toolName = name,
                        action = action,
                        success = false,
                        verified = false,
                        message = "Please enable ALONE in Accessibility Settings so I can toggle Bluetooth automatically.",
                        fallback = "OPEN_A11Y_SETTINGS"
                    )
                } else {
                    DeviceToolResult(
                        toolName = name,
                        action = action,
                        success = false,
                        verified = false,
                        message = "Could not enable Bluetooth."
                    )
                }
            }

            "TURN_OFF", "DISABLE", "OFF" -> {
                if (!adapter.isEnabled) {
                    return DeviceToolResult(
                        toolName = name,
                        action = action,
                        success = true,
                        verified = true,
                        message = "Bluetooth is already turned off."
                    )
                }

                // 1. Root / Shell command attempt
                if (tryRootToggle("svc bluetooth disable")) {
                    for (i in 0 until 6) {
                        try { Thread.sleep(100) } catch (e: Exception) {}
                        if (!adapter.isEnabled) {
                            return DeviceToolResult(
                                toolName = name,
                                action = action,
                                success = true,
                                verified = true,
                                message = "Bluetooth turned off."
                            )
                        }
                    }
                }

                // 2. Direct hardware toggle attempt
                @Suppress("DEPRECATION")
                var directToggled = try {
                    adapter.disable()
                } catch (e: Exception) {
                    Log.w("BluetoothTool", "Direct adapter.disable failed: ${e.message}")
                    false
                }

                var confirmed = false
                if (directToggled) {
                    for (i in 0 until 6) {
                        if (!adapter.isEnabled || adapter.state == BluetoothAdapter.STATE_TURNING_OFF || adapter.state == BluetoothAdapter.STATE_OFF) {
                            confirmed = true
                            break
                        }
                        try { Thread.sleep(150) } catch (e: Exception) {}
                    }
                }

                if (confirmed) {
                    return DeviceToolResult(
                        toolName = name,
                        action = action,
                        success = true,
                        verified = true,
                        message = "Bluetooth turned off."
                    )
                }

                // 3. Automated Settings toggle via Accessibility Service
                val a11y = com.alone.accessibility.AloneAccessibilityService.instance
                val launched = try {
                    context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    })
                    true
                } catch (e: Exception) {
                    false
                }

                if (a11y != null && launched) {
                    val toggled = a11y.toggleSettingSwitch(false, listOf("Bluetooth", "Use Bluetooth"))
                    if (toggled) {
                        confirmed = true
                    }
                }

                if (confirmed) {
                    DeviceToolResult(
                        toolName = name,
                        action = action,
                        success = true,
                        verified = true,
                        message = "Bluetooth turned off."
                    )
                } else if (a11y == null) {
                    DeviceToolResult(
                        toolName = name,
                        action = action,
                        success = false,
                        verified = false,
                        message = "Please enable ALONE in Accessibility Settings so I can toggle Bluetooth automatically.",
                        fallback = "OPEN_A11Y_SETTINGS"
                    )
                } else {
                    DeviceToolResult(
                        toolName = name,
                        action = action,
                        success = false,
                        verified = false,
                        message = "Could not disable Bluetooth."
                    )
                }
            }

            "OPEN_SETTINGS", "SETTINGS" -> {
                val intent = Intent(Settings.ACTION_BLUETOOTH_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
                DeviceToolResult(
                    toolName = name,
                    action = action,
                    success = true,
                    verified = true,
                    message = "Opened Bluetooth settings."
                )
            }

            else -> DeviceToolResult(
                toolName = name,
                action = action,
                success = false,
                verified = false,
                message = "Unsupported Bluetooth action: $action"
            )
        }
    }
}

/**
 * Hotspot & Tethering controls and settings navigation.
 */
class HotspotTool(private val context: Context) : DeviceTool {
    override val name: String = "HotspotTool"
    override val category: String = "Connectivity"
    override val riskLevel: RiskLevel = RiskLevel.MEDIUM

    override fun isSupported(): Boolean = true

    override fun execute(action: String, parameters: Map<String, Any>): DeviceToolResult {
        val intent = Intent("android.settings.TETHER_SETTINGS").apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val opened = try {
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            try {
                context.startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                })
                true
            } catch (e2: Exception) {
                false
            }
        }

        return DeviceToolResult(
            toolName = name,
            action = action,
            success = opened,
            verified = opened,
            message = if (opened) "Opened Hotspot and tethering settings." else "Could not open hotspot settings."
        )
    }
}

/**
 * Airplane Mode status query and settings navigation.
 */
class AirplaneModeTool(private val context: Context) : DeviceTool {
    override val name: String = "AirplaneModeTool"
    override val category: String = "Connectivity"
    override val riskLevel: RiskLevel = RiskLevel.MEDIUM

    override fun isSupported(): Boolean = true

    override fun execute(action: String, parameters: Map<String, Any>): DeviceToolResult {
        return when (action.uppercase()) {
            "QUERY", "STATUS", "IS_ON" -> {
                val isAirplaneMode = Settings.Global.getInt(
                    context.contentResolver,
                    Settings.Global.AIRPLANE_MODE_ON,
                    0
                ) != 0
                DeviceToolResult(
                    toolName = name,
                    action = action,
                    success = true,
                    verified = true,
                    message = if (isAirplaneMode) "Airplane mode is enabled." else "Airplane mode is off.",
                    data = mapOf("enabled" to isAirplaneMode)
                )
            }

            else -> {
                val intent = Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
                DeviceToolResult(
                    toolName = name,
                    action = action,
                    success = true,
                    verified = true,
                    message = "Opened Airplane mode settings."
                )
            }
        }
    }
}

/**
 * Mobile Data & Cellular network query and settings.
 */
class MobileNetworkTool(private val context: Context) : DeviceTool {
    override val name: String = "MobileNetworkTool"
    override val category: String = "Connectivity"
    override val riskLevel: RiskLevel = RiskLevel.MEDIUM

    override fun isSupported(): Boolean = true

    override fun execute(action: String, parameters: Map<String, Any>): DeviceToolResult {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = connectivityManager?.activeNetwork
        val caps = connectivityManager?.getNetworkCapabilities(activeNetwork)
        val isMobileConnected = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true

        return when (action.uppercase()) {
            "QUERY", "STATUS" -> {
                DeviceToolResult(
                    toolName = name,
                    action = action,
                    success = true,
                    verified = true,
                    message = if (isMobileConnected) "Mobile data is connected." else "Mobile data is not currently connected.",
                    data = mapOf("connected" to isMobileConnected)
                )
            }

            else -> {
                val intent = Intent(Settings.ACTION_DATA_ROAMING_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                val opened = try {
                    context.startActivity(intent)
                    true
                } catch (e: Exception) {
                    try {
                        context.startActivity(Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        })
                        true
                    } catch (e2: Exception) {
                        false
                    }
                }
                DeviceToolResult(
                    toolName = name,
                    action = action,
                    success = opened,
                    verified = opened,
                    message = "Opened mobile network settings."
                )
            }
        }
    }
}

/**
 * NFC query and settings navigation.
 */
class NFCTool(private val context: Context) : DeviceTool {
    override val name: String = "NFCTool"
    override val category: String = "Connectivity"
    override val riskLevel: RiskLevel = RiskLevel.LOW

    override fun isSupported(): Boolean {
        val adapter = NfcAdapter.getDefaultAdapter(context)
        return adapter != null
    }

    override fun execute(action: String, parameters: Map<String, Any>): DeviceToolResult {
        val adapter = NfcAdapter.getDefaultAdapter(context)
        if (adapter == null) {
            return DeviceToolResult(
                toolName = name,
                action = action,
                success = false,
                verified = true,
                message = "NFC is not supported on this device."
            )
        }

        return when (action.uppercase()) {
            "QUERY", "STATUS", "IS_ON" -> {
                val isEnabled = adapter.isEnabled
                DeviceToolResult(
                    toolName = name,
                    action = action,
                    success = true,
                    verified = true,
                    message = if (isEnabled) "NFC is turned on." else "NFC is turned off.",
                    data = mapOf("enabled" to isEnabled)
                )
            }

            else -> {
                val intent = Intent(Settings.ACTION_NFC_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
                DeviceToolResult(
                    toolName = name,
                    action = action,
                    success = true,
                    verified = true,
                    message = "Opened NFC settings."
                )
            }
        }
    }
}

/**
 * Location query and settings navigation.
 */
class LocationTool(private val context: Context) : DeviceTool {
    override val name: String = "LocationTool"
    override val category: String = "Connectivity"
    override val riskLevel: RiskLevel = RiskLevel.MEDIUM

    override fun isSupported(): Boolean = true

    override fun execute(action: String, parameters: Map<String, Any>): DeviceToolResult {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

        return when (action.uppercase()) {
            "QUERY", "STATUS", "IS_ON" -> {
                val isEnabled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    locationManager?.isLocationEnabled ?: false
                } else {
                    locationManager?.isProviderEnabled(LocationManager.GPS_PROVIDER) ?: false
                }
                DeviceToolResult(
                    toolName = name,
                    action = action,
                    success = true,
                    verified = true,
                    message = if (isEnabled) "Location is enabled." else "Location is turned off.",
                    data = mapOf("enabled" to isEnabled)
                )
            }

            else -> {
                val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                context.startActivity(intent)
                DeviceToolResult(
                    toolName = name,
                    action = action,
                    success = true,
                    verified = true,
                    message = "Opened Location settings."
                )
            }
        }
    }
}
