package com.alone.settings.ui.screens

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNotificationDetailScreen(
    viewModel: AloneSettingsViewModel,
    packageName: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()

    var appLabel by remember { mutableStateOf(packageName) }
    var appIcon by remember { mutableStateOf<Drawable?>(null) }
    var allPackages by remember { mutableStateOf<Set<String>>(emptySet()) }

    LaunchedEffect(packageName) {
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            try {
                val appInfo = pm.getApplicationInfo(packageName, 0)
                appLabel = pm.getApplicationLabel(appInfo).toString()
                appIcon = pm.getApplicationIcon(appInfo)
            } catch (e: Exception) {
                appLabel = packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
            }

            // Gather all launchable packages for toggle state calculations
            try {
                val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
                    addCategory(Intent.CATEGORY_LAUNCHER)
                }
                val launchableApps = pm.queryIntentActivities(mainIntent, 0)
                allPackages = launchableApps.map { it.activityInfo.packageName }.toSet()
            } catch (e: Exception) {
                allPackages = setOf(packageName)
            }
        }
    }

    val isInformingEnabled = remember(settings.allowAllNotificationApps, settings.selectedNotificationPackages, packageName) {
        if (settings.allowAllNotificationApps) {
            true
        } else {
            settings.selectedNotificationPackages.contains(packageName)
        }
    }

    val isEmergencyOnly = remember(settings.emergencyOnlyNotificationPackages, packageName) {
        settings.emergencyOnlyNotificationPackages.contains(packageName)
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
                    text = "App Notification Settings",
                    fontFamily = AloneFonts.Serif,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = primaryText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )

                Spacer(modifier = Modifier.size(40.dp))
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            // App Header Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFFF8FAFC),
                border = BorderStroke(1.2.dp, cardBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFFF1F5F9))
                            .border(BorderStroke(1.dp, cardBorder), RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (appIcon != null) {
                            AndroidView(
                                factory = { ctx ->
                                    ImageView(ctx).apply {
                                        scaleType = ImageView.ScaleType.FIT_CENTER
                                    }
                                },
                                update = { iv -> iv.setImageDrawable(appIcon) },
                                modifier = Modifier.size(44.dp)
                            )
                        } else {
                            Flaticon(
                                icon = FlaticonIcons.Bell,
                                tint = Color(0xFF0A0F1D),
                                size = 26.dp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(16.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = appLabel,
                            fontFamily = AloneFonts.Serif,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = packageName,
                            fontFamily = AloneFonts.Sans,
                            fontSize = 12.sp,
                            color = secondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        // Status Badge
                        val badgeColor = when {
                            !isInformingEnabled -> Color(0xFFF1F5F9)
                            isEmergencyOnly -> Color(0xFFFEF3C7)
                            else -> Color(0xFFDFF6DD)
                        }
                        val badgeTextColor = when {
                            !isInformingEnabled -> Color(0xFF6B7280)
                            isEmergencyOnly -> Color(0xFFB45309)
                            else -> Color(0xFF1F883D)
                        }
                        val badgeText = when {
                            !isInformingEnabled -> "● Informing Disabled"
                            isEmergencyOnly -> "● Emergency Only Mode"
                            else -> "● All Notifications Active"
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = badgeColor
                        ) {
                            Text(
                                text = badgeText,
                                fontFamily = AloneFonts.Sans,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = badgeTextColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "INCOMING NOTIFICATION CONFIGURATION",
                fontFamily = AloneFonts.Sans,
                color = Color(0xFF8A857C),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp,
                modifier = Modifier.padding(bottom = 10.dp)
            )

            // OPTION 1: Notification Informing
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFFF8FAFC),
                border = BorderStroke(1.2.dp, if (isInformingEnabled) Color(0xFF58A6FF) else cardBorder),
                onClick = {
                    viewModel.setAppNotificationInforming(
                        packageName = packageName,
                        enabled = !isInformingEnabled,
                        allPackages = allPackages
                    )
                }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (isInformingEnabled) Color(0xFF238636) else Color(0xFFF1F5F9))
                            .border(BorderStroke(1.dp, cardBorder), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Flaticon(
                            icon = FlaticonIcons.Bell,
                            tint = Color(0xFF0A0F1D),
                            size = 20.dp
                        )
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Notification Informing",
                            fontFamily = AloneFonts.Serif,
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = primaryText
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "Allow ALONE to detect and announce incoming notifications from this app",
                            fontFamily = AloneFonts.Sans,
                            fontSize = 12.5.sp,
                            color = secondaryText,
                            lineHeight = 16.5.sp
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Switch(
                        checked = isInformingEnabled,
                        onCheckedChange = { checked ->
                            viewModel.setAppNotificationInforming(
                                packageName = packageName,
                                enabled = checked,
                                allPackages = allPackages
                            )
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

            Spacer(modifier = Modifier.height(14.dp))

            // OPTION 2: Emergency Informing
            val emergencyCardBorder = when {
                !isInformingEnabled -> cardBorder
                isEmergencyOnly -> Color(0xFF58A6FF)
                else -> cardBorder
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFFF8FAFC),
                border = BorderStroke(1.2.dp, emergencyCardBorder),
                onClick = {
                    if (isInformingEnabled) {
                        viewModel.setAppEmergencyInforming(
                            packageName = packageName,
                            emergencyOnly = !isEmergencyOnly
                        )
                    }
                }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    !isInformingEnabled -> Color(0xFFF1F5F9)
                                    isEmergencyOnly -> Color(0xFF238636)
                                    else -> Color(0xFFF1F5F9)
                                }
                            )
                            .border(BorderStroke(1.dp, cardBorder), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Flaticon(
                            icon = FlaticonIcons.ShieldCheck,
                            tint = Color(0xFF0A0F1D),
                            size = 20.dp
                        )
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Emergency Informing",
                            fontFamily = AloneFonts.Serif,
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isInformingEnabled) primaryText else Color(0xFF64748B)
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = if (isInformingEnabled) {
                                "Inform ONLY emergency & urgent alerts (SOS, OTPs, safety alerts, critical calls). Routine messages will be silenced."
                            } else {
                                "Enable Notification Informing above first to configure emergency filters."
                            },
                            fontFamily = AloneFonts.Sans,
                            fontSize = 12.5.sp,
                            color = if (isInformingEnabled) secondaryText else Color(0xFF64748B),
                            lineHeight = 16.5.sp
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Switch(
                        checked = isEmergencyOnly,
                        enabled = isInformingEnabled,
                        onCheckedChange = { checked ->
                            viewModel.setAppEmergencyInforming(
                                packageName = packageName,
                                emergencyOnly = checked
                            )
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = Color(0xFF58A6FF),
                            uncheckedThumbColor = Color(0xFF334155),
                            uncheckedTrackColor = Color(0xFFE2E8F0),
                            disabledCheckedThumbColor = Color(0xFF484F58),
                            disabledUncheckedThumbColor = Color(0xFF484F58)
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Informational Guide Card
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFFF8FAFC),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .background(Color(0xFFF1F5F9), CircleShape)
                            .border(BorderStroke(1.dp, Color(0xFFE2E8F0)), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Flaticon(
                            icon = FlaticonIcons.Info,
                            tint = Color(0xFF0A0F1D),
                            size = 16.dp
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "How Emergency Informing Works",
                            fontFamily = AloneFonts.Sans,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF0A0F1D)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "When Emergency Informing is enabled, ALONE scans notification content for high-urgency keywords, OTPs, verification codes, safety alerts, and emergency calls. Normal daily chat messages and promotional alerts will not trigger spoken voice announcements or the top capsule frame.",
                            fontFamily = AloneFonts.Sans,
                            fontSize = 12.5.sp,
                            color = Color(0xFF334155),
                            lineHeight = 17.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(36.dp))
        }
    }
}
