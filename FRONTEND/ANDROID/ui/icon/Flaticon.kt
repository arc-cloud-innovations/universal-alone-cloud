package com.alone.ui.icon

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alone.R

val FlaticonFontFamily = FontFamily(
    Font(R.font.uicons_regular_rounded)
)

val FlaticonSolidFontFamily = FontFamily(
    Font(R.font.uicons_solid_rounded)
)

/**
 * Universal Flaticon Regular & Solid UIcons glyph definitions.
 * Sourced directly from Flaticon UIcons dataset.
 */
object FlaticonIcons {
    // Navigation & Common
    const val ArrowLeft = "\uf197"
    const val AngleLeft = "\uf151"
    const val ArrowRight = "\uf19b"
    const val AngleRight = "\uf152"
    const val ArrowUp = "\uf1b9"
    const val Cross = "\uf4f7"
    const val MenuBurger = "\uf925"
    const val Search = "\ufbba"
    const val Plus = "\ufaac"
    const val Check = "\uf3c8"
    const val CheckCircle = "\uf3c4"
    const val Info = "\uf80b"

    // Settings & Controls
    const val SettingsSliders = "\ufbd1"
    const val Settings = "\ufbd2"
    const val User = "\ufea0"
    const val CircleUser = "\uf423"
    const val CreditCard = "\uf4ee"
    const val Dollar = "\uf57d"
    const val BadgeDollar = "\uf1ec"
    const val PlugConnection = "\ufaa7"
    const val Link = "\uf8b5"
    const val Network = "\uf9a1"
    const val Devices = "\uf537"
    const val ShieldCheck = "\ufbdb"
    const val Shield = "\ufbe8"
    const val Key = "\uf847"
    const val Lock = "\uf8d5"
    const val Moon = "\uf972"
    const val Brightness = "\uf2eb"
    const val Microphone = "\uf944"
    const val MicrophoneAlt = "\uf942"
    const val Volume = "\ufed0"
    const val Mobile = "\uf953"
    const val Smartphone = "\ufc44"
    const val Bell = "\uf239"
    const val BellRing = "\uf235"
    const val Clock = "\uf45a"
    const val TimePast = "\ufdaa"
    const val Share = "\ufbd5"
    const val SignOut = "\ufc0c"
    const val Exit = "\uf5ed"
    const val Globe = "\uf705"
    const val Camera = "\uf348"

    // Content & AI
    const val Cloud = "\uf479"
    const val Terminal = "\ufd78"
    const val Code = "\uf48a"
    const val PaperPlane = "\uf9f7"
    const val Copy = "\uf4dd"
    const val Refresh = "\ufb34"
    const val ArrowsRepeat = "\uf1c4"
    const val ThumbsUp = "\ufd6c"
    const val ThumbsDown = "\ufd6a"
    const val Home = "\uf7b8"
    const val Picture = "\ufa78"
    const val Document = "\uf57a"
    const val File = "\uf675"
    const val Upload = "\ufe75"
    const val Trash = "\ufe17"
    const val Edit = "\ufa24" // pen-square
    const val PenSquare = "\ufa24"
    const val CommentEdit = "\uf49b"
    const val EditAlt = "\uf5c0"
    const val Comment = "\uf4b8"
    const val Bookmark = "\uf28b"
    const val Heart = "\uf7a0"
    const val Play = "\ufa9e"
    const val Sparkles = "\ufc84"
    const val Waveform = "\ufef1"
    const val CircleWaveform = "\uf427"
    const val Stop = "\ufcfa"
    const val Apps = "\uf16c"
    const val Box = "\uf2b6"
    const val Briefcase = "\uf2e9"
    const val FolderOpen = "\uf6b5"
    const val Star = "\ufce9"
    const val Bolt = "\uf2a3"
}

@Composable
fun Flaticon(
    icon: String,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    tint: Color = LocalContentColor.current,
    fontFamily: FontFamily = FlaticonFontFamily
) {
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = icon,
            fontFamily = fontFamily,
            fontSize = (size.value * 0.95f).sp,
            color = tint,
            textAlign = TextAlign.Center,
            lineHeight = (size.value * 0.95f).sp
        )
    }
}

@Composable
fun FlaticonSolid(
    icon: String,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    tint: Color = LocalContentColor.current
) {
    Flaticon(
        icon = icon,
        modifier = modifier,
        size = size,
        tint = tint,
        fontFamily = FlaticonSolidFontFamily
    )
}
