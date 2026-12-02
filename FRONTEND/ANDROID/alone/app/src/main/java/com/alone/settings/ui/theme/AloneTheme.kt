package com.alone.settings.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.alone.ui.theme.AloneFonts

// ── ALONE Gradient Palette ──────────────────────────────────────────────────
// Top-to-bottom: light blue-white → deep ALONE purple (same style as reference)
val GradientTop      = Color(0xFFF0F4FF)   // very light blue-white
val GradientUpperMid = Color(0xFFD6E4FF)   // soft sky blue
val GradientCenter   = Color(0xFFB8CEFF)   // cornflower blue
val GradientLowerMid = Color(0xFF9B7FE8)   // lavender-purple
val GradientBottom   = Color(0xFF7B5FD4)   // deep ALONE purple

// App gradient brush — single source of truth used by all screens
val AloneScreenGradient: Brush = Brush.verticalGradient(
    colors = listOf(
        GradientTop,
        GradientUpperMid,
        GradientCenter,
        GradientLowerMid,
        GradientBottom
    )
)

// Legacy solid color tokens (kept for card/button/icon backgrounds)
val DarkBackground  = Color.Transparent
val DarkSurface     = Color(0xCCFFFFFF)   // frosted white card bg
val DarkCard        = Color(0xBBFFFFFF)   // slightly more opaque card
val DarkCardBorder  = Color(0x60FFFFFF)   // translucent white border
val CyberBlue       = Color(0xFF2563EB)
val AccentViolet    = Color(0xFF7C3AED)
val EmeraldGreen    = Color(0xFF059669)
val NeonEmerald     = Color(0xFF10B981)
val AmberWarning    = Color(0xFFD97706)
val CrimsonError    = Color(0xFFDC2626)
val TextPrimary     = Color(0xFF0A0F1D)
val TextSecondary   = Color(0xFF1E293B)
val TextTertiary    = Color(0xFF475569)

private val AloneColorScheme = lightColorScheme(
    primary           = CyberBlue,
    onPrimary         = Color.White,
    secondary         = AccentViolet,
    onSecondary       = Color.White,
    tertiary          = EmeraldGreen,
    background        = Color.Transparent,
    onBackground      = TextPrimary,
    surface           = DarkSurface,
    onSurface         = TextPrimary,
    surfaceVariant    = DarkCard,
    onSurfaceVariant  = TextSecondary,
    outline           = DarkCardBorder,
    error             = CrimsonError,
    onError           = Color.White
)

val AloneTypography = Typography(
    displayLarge  = TextStyle(fontFamily = AloneFonts.MainHeading, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic),
    displayMedium = TextStyle(fontFamily = AloneFonts.MainHeading, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic),
    displaySmall  = TextStyle(fontFamily = AloneFonts.MainHeading, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic),
    headlineLarge  = TextStyle(fontFamily = AloneFonts.MainHeading, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic),
    headlineMedium = TextStyle(fontFamily = AloneFonts.MainHeading, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic),
    headlineSmall  = TextStyle(fontFamily = AloneFonts.MainHeading, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic),
    titleLarge    = TextStyle(fontFamily = AloneFonts.MainHeading, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic),
    titleMedium   = TextStyle(fontFamily = AloneFonts.MainHeading, fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic),
    titleSmall    = TextStyle(fontFamily = AloneFonts.Subtext, fontWeight = FontWeight.Medium),
    bodyLarge     = TextStyle(fontFamily = AloneFonts.Subtext, fontWeight = FontWeight.Medium),
    bodyMedium    = TextStyle(fontFamily = AloneFonts.Subtext, fontWeight = FontWeight.Medium),
    bodySmall     = TextStyle(fontFamily = AloneFonts.Subtext, fontWeight = FontWeight.Medium),
    labelLarge    = TextStyle(fontFamily = AloneFonts.Subtext, fontWeight = FontWeight.Medium),
    labelMedium   = TextStyle(fontFamily = AloneFonts.Subtext, fontWeight = FontWeight.Medium),
    labelSmall    = TextStyle(fontFamily = AloneFonts.Subtext, fontWeight = FontWeight.Medium),
)

@Composable
fun AloneTheme(
    useScreenGradient: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AloneColorScheme,
        typography  = AloneTypography,
        content     = {
            if (useScreenGradient) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(AloneScreenGradient)
                ) {
                    content()
                }
            } else {
                content()
            }
        }
    )
}
