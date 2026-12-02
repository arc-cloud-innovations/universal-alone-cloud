package com.alone.nexus.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alone.nexus.client.StoneNexusClient
import com.alone.nexus.model.NexusQrPayload
import com.alone.nexus.model.TrustedDevice
import com.alone.nexus.server.StoneNexusServer
import com.alone.nexus.registry.CloudAuthorizedDevice
import com.alone.nexus.registry.SupabaseDeviceManager
import kotlinx.coroutines.launch
import java.util.Locale

enum class NexusViewMode {
    CONNECTED_DEVICES,
    SCAN_DEVICE_QR,
    DEVICE_APPROVAL
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceConnectScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()
    val client = remember { StoneNexusClient.getInstance(context) }
    val server = remember { StoneNexusServer.getInstance(context) }
    val supabaseManager = remember { SupabaseDeviceManager.getInstance(context) }

    val isServerRunning by server.isServerRunning.collectAsState()
    val pendingRequests by server.pendingRequestsFlow.collectAsState()
    val cloudPending by supabaseManager.pendingEnrollmentsFlow.collectAsState()
    val cloudDevices by supabaseManager.cloudDevicesFlow.collectAsState()
    val trustedDevices by client.registry.devicesFlow.collectAsState()

    var currentViewMode by remember { mutableStateOf(NexusViewMode.CONNECTED_DEVICES) }
    var activeQrPayload by remember { mutableStateOf<NexusQrPayload?>(null) }
    var showPairingCodeDialog by remember { mutableStateOf(false) }
    var selectedDeviceForDetails by remember { mutableStateOf<Any?>(null) }
    var currentPairingCode by remember { mutableStateOf(server.activeAgentCode) }

    // Resolve device name in system style (e.g. NAVYA's A57 or Build.MODEL)
    val deviceName = remember {
        try {
            Settings.Global.getString(context.contentResolver, "device_name")
                ?.takeIf { it.isNotBlank() }
                ?: "${Build.MANUFACTURER.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }} ${Build.MODEL}"
        } catch (_: Exception) {
            Build.MODEL ?: "Android Device"
        }
    }

    val localIpAddress = remember(isServerRunning) {
        try {
            server.getLocalIpAddress()
        } catch (_: Exception) {
            "127.0.0.1"
        }
    }
    val ipAndPortText = if (isServerRunning) "$localIpAddress:${server.activePort}" else "Unavailable (Off)"

    val screenBg = Color.White
    val cardBg = Color(0xFFF8FAFC)
    val cardBorder = Color(0xFFE2E8F0)
    val textPrimary = Color(0xFF0A0F1D)
    val textSecondary = Color(0xFF334155)
    val accentTeal = Color(0xFF39D3BB)
    val accentBlue = Color(0xFF58A6FF)
    val switchContainerOn = Color(0xFFF1F5F9)
    val switchContainerOff = Color(0xFFF8FAFC)

    LaunchedEffect(Unit) {
        if (!server.isServerRunning.value) {
            server.startServer()
        }
    }

    when (currentViewMode) {
        NexusViewMode.SCAN_DEVICE_QR -> {
            NexusQrScannerScreen(
                onPayloadScanned = { payload ->
                    activeQrPayload = payload
                    currentViewMode = NexusViewMode.DEVICE_APPROVAL
                },
                onBack = { currentViewMode = NexusViewMode.CONNECTED_DEVICES }
            )
        }
        NexusViewMode.DEVICE_APPROVAL -> {
            val payload = activeQrPayload
            if (payload != null) {
                NexusDeviceApprovalScreen(
                    payload = payload,
                    onApproved = {
                        activeQrPayload = null
                        currentViewMode = NexusViewMode.CONNECTED_DEVICES
                        val intent = Intent(context, com.alone.MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                            putExtra("NAVIGATE_TO", "chat")
                        }
                        context.startActivity(intent)
                        (context as? Activity)?.finish()
                    },
                    onRejected = {
                        activeQrPayload = null
                        currentViewMode = NexusViewMode.CONNECTED_DEVICES
                    }
                )
            } else {
                currentViewMode = NexusViewMode.CONNECTED_DEVICES
            }
        }
        NexusViewMode.CONNECTED_DEVICES -> {
            Scaffold(
                containerColor = screenBg,
                topBar = {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(screenBg)
                            .statusBarsPadding()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = textPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Device Auth",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = textPrimary,
                            fontFamily = FontFamily.SansSerif
                        )
                    }
                }
            ) { paddingValues ->
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .background(screenBg)
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // 1. Top On/Off Switch Card
                    item {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = if (isServerRunning) switchContainerOn else switchContainerOff,
                            border = BorderStroke(1.dp, cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (isServerRunning) "On" else "Off",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp,
                                    color = if (isServerRunning) accentBlue else textSecondary
                                )
                                Switch(
                                    checked = isServerRunning,
                                    onCheckedChange = { checked ->
                                        if (checked) {
                                            server.startServer()
                                            Toast.makeText(context, "Device Auth turned on", Toast.LENGTH_SHORT).show()
                                        } else {
                                            server.stopServer()
                                            Toast.makeText(context, "Device Auth turned off", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = accentBlue,
                                        uncheckedThumbColor = Color(0xFF334155),
                                        uncheckedTrackColor = Color(0xFFE2E8F0)
                                    )
                                )
                            }
                        }
                    }

                    // 2. Device info card (Device name & IP address and port)
                    item {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = cardBg,
                            border = BorderStroke(1.dp, cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 18.dp)
                            ) {
                                Text(
                                    text = "Device name",
                                    fontSize = 15.sp,
                                    color = textSecondary,
                                    fontWeight = FontWeight.Normal
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = deviceName,
                                    fontSize = 15.sp,
                                    color = textPrimary,
                                    fontWeight = FontWeight.Normal
                                )

                                Spacer(modifier = Modifier.height(18.dp))

                                Text(
                                    text = "IP address and port",
                                    fontSize = 15.sp,
                                    color = textSecondary,
                                    fontWeight = FontWeight.Normal
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = ipAndPortText,
                                    fontSize = 15.sp,
                                    color = textPrimary,
                                    fontWeight = FontWeight.Normal
                                )
                            }
                        }
                    }

                    // 3. Pairing Options Card (Pair device with QR code / Pair device with pairing code)
                    item {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = cardBg,
                            border = BorderStroke(1.dp, cardBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                // Row 1: Pair device with QR code
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            currentViewMode = NexusViewMode.SCAN_DEVICE_QR
                                        }
                                        .padding(horizontal = 20.dp, vertical = 18.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.QrCodeScanner,
                                        contentDescription = "QR Code",
                                        tint = accentTeal,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(modifier = Modifier.width(16.dp))
                                    Column {
                                        Text(
                                            text = "Pair device with QR code",
                                            fontSize = 16.sp,
                                            color = textPrimary,
                                            fontWeight = FontWeight.Normal
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "Pair new devices using QR code scanner",
                                            fontSize = 13.sp,
                                            color = textSecondary
                                        )
                                    }
                                }

                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 60.dp, end = 20.dp),
                                    color = Color(0xFFF0F0F2),
                                    thickness = 1.dp
                                )

                                // Row 2: Pair device with pairing code
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            currentPairingCode = server.activeAgentCode
                                            showPairingCodeDialog = true
                                        }
                                        .padding(horizontal = 20.dp, vertical = 18.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Custom 3-asterisk with underline icon matching Android system wireless debugging
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Text(
                                            text = "***",
                                            fontWeight = FontWeight.Black,
                                            fontSize = 16.sp,
                                            color = accentTeal,
                                            lineHeight = 12.sp,
                                            letterSpacing = 1.sp
                                        )
                                        Box(
                                            modifier = Modifier
                                                .width(16.dp)
                                                .height(2.dp)
                                                .background(accentTeal, RoundedCornerShape(1.dp))
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(16.dp))
                                    Column {
                                        Text(
                                            text = "Pair device with pairing code",
                                            fontSize = 16.sp,
                                            color = textPrimary,
                                            fontWeight = FontWeight.Normal
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "Pair new devices using six-digit code",
                                            fontSize = 13.sp,
                                            color = textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 4. Pending incoming requests banners (if any)
                    val activePending = pendingRequests.filter { it.status == com.alone.nexus.model.PairingStatus.PENDING_APPROVAL }
                    if (activePending.isNotEmpty() || cloudPending.isNotEmpty()) {
                        item {
                            Text(
                                text = "Authorization requests",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = textSecondary,
                                modifier = Modifier.padding(start = 8.dp, top = 2.dp)
                            )
                        }

                        // Wi-Fi pending requests
                        items(activePending) { pending ->
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = cardBg,
                                border = BorderStroke(1.dp, cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(
                                        text = "${pending.proof.deviceName} (${pending.proof.platform})",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = textPrimary
                                    )
                                    Text(
                                        text = "Pairing Code: ${pending.proof.pairingCode}",
                                        fontSize = 13.sp,
                                        color = textSecondary,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Button(
                                            onClick = {
                                                server.approvePairing(pending.proof.pairingId)
                                                Toast.makeText(context, "${pending.proof.deviceName} Authorized!", Toast.LENGTH_SHORT).show()
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2D7A4F)),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Authorize", color = Color(0xFF0A0F1D), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                server.rejectPairing(pending.proof.pairingId)
                                                Toast.makeText(context, "Pairing declined", Toast.LENGTH_SHORT).show()
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Decline", color = Color(0xFFCF222E), fontSize = 13.sp)
                                        }
                                    }
                                }
                            }
                        }

                        // Cloud pending requests
                        items(cloudPending) { pending ->
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = cardBg,
                                border = BorderStroke(1.dp, cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text(
                                        text = "${pending.requestingDeviceName} (${pending.platform.uppercase()})",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = textPrimary
                                    )
                                    Text(
                                        text = "Device ID: ${pending.requestingDeviceId}",
                                        fontSize = 12.sp,
                                        color = textSecondary,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Button(
                                            onClick = {
                                                coroutineScope.launch {
                                                    val res = supabaseManager.approveDevice(pending.requestingDeviceId)
                                                    res.onSuccess {
                                                        Toast.makeText(context, "${pending.requestingDeviceName} Authorized!", Toast.LENGTH_SHORT).show()
                                                    }.onFailure {
                                                        Toast.makeText(context, "Approval failed: ${it.message}", Toast.LENGTH_LONG).show()
                                                    }
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF166534)),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Authorize", color = Color(0xFF0A0F1D), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                coroutineScope.launch {
                                                    supabaseManager.rejectDevice(pending.requestingDeviceId)
                                                    Toast.makeText(context, "Request declined", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Decline", color = Color(0xFFCF222E), fontSize = 13.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 5. Section Header: Paired devices
                    val nonPrimaryCloudDevices = cloudDevices.filter { it.deviceRole != "primary" }
                    val allPairedCount = trustedDevices.size + nonPrimaryCloudDevices.filter { d -> trustedDevices.none { it.deviceId == d.deviceId } }.size

                    item {
                        Text(
                            text = "Paired devices",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = textSecondary,
                            modifier = Modifier.padding(start = 8.dp, top = 4.dp)
                        )
                    }

                    // 6. Paired devices cards (matching exact style in Image 2)
                    if (allPairedCount == 0) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = cardBg,
                                border = BorderStroke(1.dp, cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 20.dp)
                                ) {
                                    Text(
                                        text = "No paired devices",
                                        fontSize = 16.sp,
                                        color = textPrimary,
                                        fontWeight = FontWeight.Normal
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "Paired devices will appear here",
                                        fontSize = 13.sp,
                                        color = textSecondary
                                    )
                                }
                            }
                        }
                    } else {
                        // Wi-Fi trusted devices
                        items(trustedDevices) { dev ->
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = cardBg,
                                border = BorderStroke(1.dp, cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = dev.deviceName,
                                            fontSize = 16.sp,
                                            color = textPrimary,
                                            fontWeight = FontWeight.Normal,
                                            maxLines = 2
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = if (dev.status == "ACTIVE") "Currently connected" else "Paired",
                                            fontSize = 13.sp,
                                            color = textSecondary
                                        )
                                    }
                                    IconButton(
                                        onClick = { selectedDeviceForDetails = dev }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Settings,
                                            contentDescription = "Device settings",
                                            tint = accentTeal,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Cloud paired devices
                        items(nonPrimaryCloudDevices.filter { d -> trustedDevices.none { it.deviceId == d.deviceId } }) { cloudDev ->
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = cardBg,
                                border = BorderStroke(1.dp, cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = cloudDev.deviceName,
                                            fontSize = 16.sp,
                                            color = textPrimary,
                                            fontWeight = FontWeight.Normal,
                                            maxLines = 2
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = if (cloudDev.authorizationStatus == "authorized") "Currently connected" else "Access revoked",
                                            fontSize = 13.sp,
                                            color = textSecondary
                                        )
                                    }
                                    IconButton(
                                        onClick = { selectedDeviceForDetails = cloudDev }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Settings,
                                            contentDescription = "Device settings",
                                            tint = accentTeal,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(20.dp))
                    }
                }
            }
        }
    }

    // Dialog: Pair device with pairing code (Exact match to Android system wireless debugging dialog)
    if (showPairingCodeDialog) {
        val pairingCode = server.activePairingCode

        AlertDialog(
            onDismissRequest = { showPairingCodeDialog = false },
            shape = RoundedCornerShape(28.dp),
            containerColor = Color(0xFFF8FAFC),
            title = {
                Text(
                    text = "Pair with device",
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = textPrimary
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Wi-Fi pairing code",
                        fontSize = 14.sp,
                        color = textSecondary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = pairingCode,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        color = textPrimary,
                        modifier = Modifier.clickable {
                            clipboardManager.setText(AnnotatedString(pairingCode))
                            Toast.makeText(context, "Pairing code copied: $pairingCode", Toast.LENGTH_SHORT).show()
                        }
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    Text(
                        text = "IP address and port",
                        fontSize = 14.sp,
                        color = textSecondary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "$localIpAddress:${server.activePort}",
                        fontSize = 14.sp,
                        color = textPrimary,
                        modifier = Modifier.clickable {
                            clipboardManager.setText(AnnotatedString("$localIpAddress:${server.activePort}"))
                            Toast.makeText(context, "IP address and port copied", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    onClick = { showPairingCodeDialog = false }
                ) {
                    Text(
                        text = "Cancel",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = textPrimary
                    )
                }
            }
        )
    }

    // Dialog: Device Settings & Actions (gear icon)
    selectedDeviceForDetails?.let { dev ->
        val devName = when (dev) {
            is TrustedDevice -> dev.deviceName
            is CloudAuthorizedDevice -> dev.deviceName
            else -> "Device"
        }
        val devPlatform = when (dev) {
            is TrustedDevice -> dev.platform
            is CloudAuthorizedDevice -> dev.platform.uppercase()
            else -> "UNKNOWN"
        }
        val devId = when (dev) {
            is TrustedDevice -> dev.deviceId
            is CloudAuthorizedDevice -> dev.deviceId
            else -> ""
        }

        AlertDialog(
            onDismissRequest = { selectedDeviceForDetails = null },
            shape = RoundedCornerShape(26.dp),
            containerColor = Color(0xFFF8FAFC),
            title = {
                Text(
                    text = devName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = textPrimary
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Status: Currently connected",
                        fontSize = 14.sp,
                        color = Color(0xFF2D7A4F),
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Platform: $devPlatform",
                        fontSize = 13.sp,
                        color = textSecondary
                    )
                    Text(
                        text = "Device ID: $devId",
                        fontSize = 11.sp,
                        color = textSecondary,
                        fontFamily = FontFamily.Monospace
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    if (dev is TrustedDevice && dev.status == "ACTIVE") {
                        Button(
                            onClick = {
                                coroutineScope.launch {
                                    val res = client.executeRemoteOperation(
                                        deviceId = dev.deviceId,
                                        capability = "mac.notify",
                                        parameters = mapOf(
                                            "title" to "ALONE Brain",
                                            "message" to "Hello from your phone! STONE Nexus 1.0 connected."
                                        )
                                    )
                                    res.onSuccess {
                                        Toast.makeText(context, "Notification sent to $devName!", Toast.LENGTH_SHORT).show()
                                    }.onFailure { err ->
                                        Toast.makeText(context, "Failed: ${err.message}", Toast.LENGTH_LONG).show()
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = accentTeal),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Ping & Notify Device", color = Color(0xFF0A0F1D))
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            coroutineScope.launch {
                                if (dev is TrustedDevice) {
                                    client.revokeDevice(dev.deviceId)
                                    client.registry.removeDevice(dev.deviceId)
                                } else if (dev is CloudAuthorizedDevice) {
                                    supabaseManager.revokeDevice(dev.deviceId)
                                }
                                Toast.makeText(context, "$devName unpaired", Toast.LENGTH_SHORT).show()
                                selectedDeviceForDetails = null
                            }
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFD32F2F)),
                        border = BorderStroke(1.dp, Color(0xFFFFCDD2)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Unpair / Forget Device")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedDeviceForDetails = null }) {
                    Text("Close", color = textPrimary, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}
