package com.alone.settings.ui.screens

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.alone.settings.AloneSettingsViewModel
import com.alone.ui.icon.Flaticon
import com.alone.ui.icon.FlaticonIcons
import com.alone.ui.theme.AloneFonts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val icon: Drawable?
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNotificationAccessScreen(
    viewModel: AloneSettingsViewModel,
    onBack: () -> Unit,
    onOpenAppDetail: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val isSystemAccessGranted = viewModel.isNotificationAccessGranted()

    var searchQuery by remember { mutableStateOf("") }
    var appsList by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    // Load installed applications asynchronously
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val launchableApps = pm.queryIntentActivities(mainIntent, 0)
            val loaded = launchableApps.mapNotNull { resolveInfo ->
                try {
                    val appInfo = resolveInfo.activityInfo.applicationInfo
                    val label = pm.getApplicationLabel(appInfo).toString()
                    val icon = pm.getApplicationIcon(appInfo)
                    InstalledAppInfo(
                        packageName = appInfo.packageName,
                        appName = label,
                        icon = icon
                    )
                } catch (e: Exception) {
                    null
                }
            }.distinctBy { it.packageName }
                .sortedBy { it.appName.lowercase() }

            appsList = loaded
            isLoading = false
        }
    }

    val allPackageNames = remember(appsList) {
        appsList.map { it.packageName }.toSet()
    }

    val filteredApps = remember(appsList, searchQuery) {
        if (searchQuery.isBlank()) {
            appsList
        } else {
            appsList.filter {
                it.appName.contains(searchQuery, ignoreCase = true) ||
                    it.packageName.contains(searchQuery, ignoreCase = true)
            }
        }
    }

    val isAllSelected = remember(settings.allowAllNotificationApps, settings.selectedNotificationPackages, allPackageNames) {
        if (settings.allowAllNotificationApps) {
            true
        } else {
            allPackageNames.isNotEmpty() && settings.selectedNotificationPackages.containsAll(allPackageNames)
        }
    }

    val selectedCount = remember(settings.allowAllNotificationApps, settings.selectedNotificationPackages, allPackageNames) {
        if (settings.allowAllNotificationApps) {
            allPackageNames.size
        } else {
            settings.selectedNotificationPackages.count { allPackageNames.contains(it) }
        }
    }

    val bgColor = Color.Transparent
    val primaryText = Color(0xFF0A0F1D)
    val secondaryText = Color(0xFF334155)
    val cardBorder = Color(0xFFE2E8F0)

    Scaffold(
        containerColor = bgColor,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Back Button
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(Color(0xFFF1F5F9), CircleShape)
                        .border(BorderStroke(1.dp, cardBorder), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Flaticon(
                            icon = FlaticonIcons.ArrowLeft,
                            tint = primaryText,
                            size = 18.dp
                        )
                    }
                }

                Text(
                    text = "App Access",
                    fontFamily = AloneFonts.Serif,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = primaryText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )

                // Selection Counter Badge
                Box(
                    modifier = Modifier
                        .background(Color(0xFFF1F5F9), RoundedCornerShape(14.dp))
                        .border(BorderStroke(1.dp, cardBorder), RoundedCornerShape(14.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "$selectedCount / ${allPackageNames.size}",
                        fontFamily = AloneFonts.Sans,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryText
                    )
                }
            }
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header Description
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Choose which apps ALONE can announce notifications for. Tap any app to configure Notification Informing and Emergency Informing.",
                    fontFamily = AloneFonts.Sans,
                    fontSize = 13.5.sp,
                    color = secondaryText,
                    lineHeight = 18.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
            }

            // System Permission Banner if not granted
            if (!isSystemAccessGranted) {
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFFEF3C7),
                        border = BorderStroke(1.dp, Color(0xFFFDE68A))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(Color(0xFFFDE68A), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Flaticon(
                                    icon = FlaticonIcons.Bell,
                                    tint = Color(0xFFB45309),
                                    size = 18.dp
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "System Access Required",
                                    fontFamily = AloneFonts.Sans,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF92400E)
                                )
                                Text(
                                    text = "Enable Notification Access in Android Settings to let ALONE detect notifications.",
                                    fontFamily = AloneFonts.Sans,
                                    fontSize = 12.sp,
                                    color = Color(0xFFB45309),
                                    lineHeight = 16.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = { viewModel.openNotificationAccessSettings() },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFB45309),
                                    contentColor = Color(0xFF0A0F1D)
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "Enable",
                                    fontFamily = AloneFonts.Sans,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            // SELECT ALL CARD (Prominently displayed at top)
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.2.dp, if (isAllSelected) Color(0xFF58A6FF) else cardBorder),
                    onClick = {
                        viewModel.setAllNotificationApps(!isAllSelected, allPackageNames)
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(if (isAllSelected) Color(0xFF238636) else Color(0xFFF1F5F9))
                                .border(BorderStroke(1.dp, cardBorder), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Flaticon(
                                icon = if (isAllSelected) FlaticonIcons.CheckCircle else FlaticonIcons.BellRing,
                                tint = Color(0xFF0A0F1D),
                                size = 20.dp
                            )
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Select All",
                                fontFamily = AloneFonts.Serif,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = primaryText
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (isAllSelected) {
                                    "Notifications active for all applications"
                                } else {
                                    "Toggle notifications for all installed apps"
                                },
                                fontFamily = AloneFonts.Sans,
                                fontSize = 12.5.sp,
                                color = secondaryText
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Switch(
                            checked = isAllSelected,
                            onCheckedChange = { checked ->
                                viewModel.setAllNotificationApps(checked, allPackageNames)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = Color(0xFF58A6FF),
                                uncheckedThumbColor = Color(0xFF334155),
                                uncheckedTrackColor = Color(0xFFE2E8F0)
                            )
                        )
                    }
                }
            }

            // Search Bar
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    placeholder = {
                        Text(
                            text = "Search installed apps...",
                            fontFamily = AloneFonts.Sans,
                            fontSize = 14.sp,
                            color = Color(0xFF9E9E9E)
                        )
                    },
                    leadingIcon = {
                        Flaticon(
                            icon = FlaticonIcons.Search,
                            tint = Color(0xFF64748B),
                            size = 18.dp
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Flaticon(
                                    icon = FlaticonIcons.Cross,
                                    tint = Color(0xFF64748B),
                                    size = 16.dp
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color(0xFFF8FAFC),
                        unfocusedContainerColor = Color(0xFFF8FAFC),
                        focusedBorderColor = Color(0xFF58A6FF),
                        unfocusedBorderColor = cardBorder,
                        focusedTextColor = Color(0xFF0A0F1D),
                        unfocusedTextColor = Color(0xFF0A0F1D)
                    )
                )
            }

            // Loading state
            if (isLoading) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = primaryText,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            } else if (filteredApps.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No applications match \"$searchQuery\"",
                            fontFamily = AloneFonts.Sans,
                            fontSize = 14.sp,
                            color = secondaryText
                        )
                    }
                }
            } else {
                // List of Installed Applications
                items(
                    items = filteredApps,
                    key = { it.packageName }
                ) { appItem ->
                    val isAppSelected = if (settings.allowAllNotificationApps) {
                        true
                    } else {
                        settings.selectedNotificationPackages.contains(appItem.packageName)
                    }
                    val isEmergencyOnly = settings.emergencyOnlyNotificationPackages.contains(appItem.packageName)

                    AppNotificationRow(
                        appInfo = appItem,
                        isSelected = isAppSelected,
                        isEmergencyOnly = isEmergencyOnly,
                        cardBorder = cardBorder,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                        onClick = {
                            onOpenAppDetail(appItem.packageName)
                        },
                        onToggle = {
                            viewModel.toggleNotificationApp(
                                packageName = appItem.packageName,
                                allPackages = allPackageNames
                            )
                        }
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(30.dp))
            }
        }
    }
}

@Composable
private fun AppNotificationRow(
    appInfo: InstalledAppInfo,
    isSelected: Boolean,
    isEmergencyOnly: Boolean,
    cardBorder: Color,
    primaryText: Color,
    secondaryText: Color,
    onClick: () -> Unit,
    onToggle: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFFF8FAFC),
        border = BorderStroke(1.dp, cardBorder),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // App Icon
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFF1F5F9))
                    .border(BorderStroke(1.dp, cardBorder), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (appInfo.icon != null) {
                    AndroidView(
                        factory = { ctx ->
                            ImageView(ctx).apply {
                                scaleType = ImageView.ScaleType.FIT_CENTER
                            }
                        },
                        update = { imageView ->
                            imageView.setImageDrawable(appInfo.icon)
                        },
                        modifier = Modifier.size(34.dp)
                    )
                } else {
                    Flaticon(
                        icon = FlaticonIcons.Bell,
                        tint = Color(0xFF0A0F1D),
                        size = 20.dp
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // App Name & Status Details
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = appInfo.appName,
                    fontFamily = AloneFonts.Sans,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val statusText = when {
                        !isSelected -> "Disabled"
                        isEmergencyOnly -> "Emergency Only"
                        else -> "All Notifications"
                    }
                    val statusColor = when {
                        !isSelected -> Color(0xFF9CA3AF)
                        isEmergencyOnly -> Color(0xFFB45309)
                        else -> Color(0xFF1F883D)
                    }

                    Text(
                        text = statusText,
                        fontFamily = AloneFonts.Sans,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = statusColor
                    )
                    Text(
                        text = " • ${appInfo.packageName}",
                        fontFamily = AloneFonts.Sans,
                        fontSize = 11.sp,
                        color = secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Chevron Arrow to indicate opening detail screen
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFF8FAFC)),
                contentAlignment = Alignment.Center
            ) {
                Flaticon(
                    icon = FlaticonIcons.AngleRight,
                    tint = secondaryText,
                    size = 14.dp
                )
            }
        }
    }
}
