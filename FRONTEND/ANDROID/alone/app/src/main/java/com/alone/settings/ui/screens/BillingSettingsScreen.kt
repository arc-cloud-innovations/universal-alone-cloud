package com.alone.settings.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alone.settings.AloneSettingsViewModel
import com.alone.ui.icon.Flaticon
import com.alone.ui.icon.FlaticonIcons
import com.alone.ui.theme.AloneFonts

private val ScreenBg = Color.Transparent
private val CardBg = Color(0xFFF8FAFC)
private val CardBorderColor = Color(0xFFE2E8F0)
private val PrimaryText = Color(0xFF0A0F1D)
private val SecondaryText = Color(0xFF334155)
private val EmeraldGreen = Color(0xFF3FB950)

@Composable
fun BillingSettingsScreen(
    viewModel: AloneSettingsViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val userProfile by viewModel.userProfile.collectAsState()
    val scrollState = rememberScrollState()
    var isProSubscribed by remember { mutableStateOf(userProfile.subscriptionTier.contains("Pro", ignoreCase = true)) }

    Scaffold(
        containerColor = ScreenBg,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Back Button (Circle with border)
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFF1F5F9))
                        .border(BorderStroke(1.dp, CardBorderColor), CircleShape)
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Flaticon(
                        icon = FlaticonIcons.ArrowLeft,
                        tint = PrimaryText,
                        size = 18.dp
                    )
                }

                // Centered "Billing" in Newsreader Serif font
                Text(
                    text = "Billing",
                    fontFamily = AloneFonts.Serif,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Medium,
                    color = PrimaryText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )

                // Info / Empty placeholder for symmetry
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(Color(0xFFF1F5F9), CircleShape)
                        .border(BorderStroke(1.dp, CardBorderColor), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(
                        onClick = {
                            Toast.makeText(context, "Billing managed securely", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.size(42.dp)
                    ) {
                        Flaticon(
                            icon = FlaticonIcons.Info,
                            tint = PrimaryText,
                            size = 18.dp
                        )
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            // --- SECTION 1: CURRENT SUBSCRIPTION PLAN ---
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "CURRENT PLAN",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = SecondaryText,
                    letterSpacing = 0.5.sp
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = CardBg,
                border = BorderStroke(1.dp, CardBorderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = if (isProSubscribed) "ALONE Pro" else "Free Plan",
                                fontFamily = AloneFonts.Serif,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = PrimaryText
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (isProSubscribed) "Full Autonomous Agent Access" else "Standard Model Quota",
                                fontFamily = AloneFonts.Sans,
                                fontSize = 13.sp,
                                color = SecondaryText
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isProSubscribed) Color(0xFFDFF6DD) else Color(0xFFF1F5F9),
                            border = BorderStroke(1.dp, if (isProSubscribed) Color(0xFF1F883D) else Color(0xFFE2E8F0))
                        ) {
                            Text(
                                text = if (isProSubscribed) "Active" else "Free",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isProSubscribed) EmeraldGreen else PrimaryText,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = CardBorderColor, thickness = 0.8.dp)
                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Billing Cycle",
                            fontFamily = AloneFonts.Sans,
                            fontSize = 13.5.sp,
                            color = SecondaryText
                        )
                        Text(
                            text = if (isProSubscribed) "Monthly ($20/mo)" else "Never Expires",
                            fontFamily = AloneFonts.Sans,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = PrimaryText
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Sync Provider",
                            fontFamily = AloneFonts.Sans,
                            fontSize = 13.5.sp,
                            color = SecondaryText
                        )
                        Text(
                            text = "Cloud Auth",
                            fontFamily = AloneFonts.Sans,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = PrimaryText
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // --- SECTION 2: UPGRADE PLAN CARD ---
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "AVAILABLE TIERS",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = SecondaryText,
                    letterSpacing = 0.5.sp
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = CardBg,
                border = BorderStroke(1.dp, CardBorderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "Upgrade to ALONE Pro",
                        fontFamily = AloneFonts.Serif,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = PrimaryText
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Supercharge your assistant with 5x higher limits, deep on-screen intelligence, and autonomous task execution.",
                        fontFamily = AloneFonts.Sans,
                        fontSize = 13.5.sp,
                        color = SecondaryText,
                        lineHeight = 18.sp
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    val features = listOf(
                        "Unlimited Autonomous Agent executions",
                        "Real-time screen comprehension & automation",
                        "Continuous vector memory with cloud sync",
                        "Whisper voice recognition & natural TTS engine"
                    )

                    features.forEach { feature ->
                        Row(
                            modifier = Modifier.padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFF1F5F9)),
                                contentAlignment = Alignment.Center
                            ) {
                                Flaticon(
                                    icon = FlaticonIcons.Check,
                                    tint = EmeraldGreen,
                                    size = 11.dp
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = feature,
                                fontFamily = AloneFonts.Sans,
                                fontSize = 13.sp,
                                color = PrimaryText
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = Color(0xFF238636),
                        border = BorderStroke(1.dp, Color(0xFF2EA043)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .clickable {
                                isProSubscribed = !isProSubscribed
                                val msg = if (isProSubscribed) "Upgraded to ALONE Pro!" else "Switched to Free Tier"
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                    ) {
                        Text(
                            text = if (isProSubscribed) "Active Subscription" else "Upgrade for $20 / month",
                            color = Color(0xFF0A0F1D),
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 13.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // --- SECTION 3: PAYMENT & METHODS ---
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "PAYMENT METHODS",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = SecondaryText,
                    letterSpacing = 0.5.sp
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = CardBg,
                border = BorderStroke(1.dp, CardBorderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                Toast.makeText(context, "Google Play In-App Billing ready", Toast.LENGTH_SHORT).show()
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .background(Color(0xFFF1F5F9), CircleShape)
                                .border(BorderStroke(1.dp, Color(0xFFE2E8F0)), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Flaticon(
                                icon = FlaticonIcons.CreditCard,
                                tint = Color(0xFF0A0F1D),
                                size = 18.dp
                            )
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Google Play Store",
                                fontFamily = AloneFonts.Serif,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = PrimaryText
                            )
                            Spacer(modifier = Modifier.height(1.dp))
                            Text(
                                text = "Default in-app purchase provider",
                                fontFamily = AloneFonts.Sans,
                                fontSize = 12.sp,
                                color = SecondaryText
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFF1F5F9),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                        ) {
                            Text(
                                text = "Manage",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = PrimaryText,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(30.dp))
        }
    }
}
