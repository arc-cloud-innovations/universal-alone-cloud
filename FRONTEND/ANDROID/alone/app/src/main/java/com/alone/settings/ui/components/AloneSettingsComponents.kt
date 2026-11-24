package com.alone.settings.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import com.alone.ui.icon.Flaticon
import com.alone.ui.icon.FlaticonIcons
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alone.settings.ui.theme.*

@Composable
fun AloneCard(
    modifier: Modifier = Modifier,
    backgroundColor: Color = Color(0xCCFFFFFF),
    borderColor: Color = Color(0x60FFFFFF),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clickable(onClick = onClick)
                else Modifier
            ),
        shape = RoundedCornerShape(24.dp),
        color = backgroundColor,
        border = BorderStroke(1.5.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            content = content
        )
    }
}

@Composable
fun StatusPill(
    text: String,
    isActive: Boolean,
    modifier: Modifier = Modifier,
    isWarning: Boolean = false
) {
    val color = when {
        isActive -> Color(0xFF059669)
        isWarning -> Color(0xFF2563EB)
        else -> Color(0xFF475569)
    }
    val bg = when {
        isActive -> Color(0xFF059669).copy(alpha = 0.12f)
        isWarning -> Color(0xFF2563EB).copy(alpha = 0.12f)
        else -> Color(0x33FFFFFF)
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .border(BorderStroke(1.dp, Color(0xFFEEF0F2)), RoundedCornerShape(20.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp
        )
    }
}

@Composable
fun SettingsCategoryCard(
    title: String,
    description: String,
    icon: String,
    statusText: String? = null,
    isStatusActive: Boolean = true,
    onClick: () -> Unit
) {
    AloneCard(
        modifier = Modifier.padding(vertical = 6.dp),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = icon,
                fontSize = 24.sp,
                modifier = Modifier.padding(end = 16.dp)
            )

            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = title,
                    color = Color(0xFF0A0F1D),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = description,
                    color = Color(0xFF334155),
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }

            if (statusText != null) {
                Spacer(modifier = Modifier.width(8.dp))
                StatusPill(text = statusText, isActive = isStatusActive)
            } else {
                Flaticon(
                    icon = FlaticonIcons.AngleRight,
                    tint = Color(0xFF0A0F1D),
                    size = 14.dp
                )
            }
        }
    }
}

@Composable
fun SettingsToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = Color(0xFF0A0F1D),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                color = Color(0xFF334155),
                fontSize = 12.sp
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = Color(0xFF2563EB),
                uncheckedThumbColor = Color(0xFFCBD5E1),
                uncheckedTrackColor = Color(0xFFF3F4F6)
            )
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AloneTopBar(
    title: String,
    onBack: () -> Unit
) {
    CenterAlignedTopAppBar(
        title = {
            Text(
                text = title,
                color = Color(0xFF0A0F1D),
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = com.alone.ui.theme.AloneFonts.Serif
            )
        },
        navigationIcon = {
            Box(
                modifier = Modifier
                    .padding(start = 12.dp)
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFF8F9FA))
                    .border(BorderStroke(1.5.dp, Color(0xFFDDE1E7)), CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Flaticon(
                    icon = FlaticonIcons.ArrowLeft,
                    tint = Color(0xFF0A0F1D),
                    size = 18.dp
                )
            }
        },
        actions = {
            Spacer(modifier = Modifier.padding(end = 12.dp).size(42.dp))
        },
        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
            containerColor = Color.Transparent
        )
    )
}
