package com.alone.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.alone.R

/**
 * Typography font families for the ALONE application:
 * 1. PT Serif (Bold 700 Italic): Main headings and prominent title text.
 * 2. Bodoni Moda (Medium 500): Subtext, secondary copy, body text, and labels.
 * 3. JetBrains Mono: Technical code blocks and model metrics.
 */
object AloneFonts {
    /**
     * 1. PT Serif - Bold 700 Italic (Main Text / Headings)
     */
    val PTSerif = FontFamily(
        Font(R.font.pt_serif_bold_italic, FontWeight.Normal, FontStyle.Normal),
        Font(R.font.pt_serif_bold_italic, FontWeight.Normal, FontStyle.Italic),
        Font(R.font.pt_serif_bold_italic, FontWeight.Medium, FontStyle.Normal),
        Font(R.font.pt_serif_bold_italic, FontWeight.Medium, FontStyle.Italic),
        Font(R.font.pt_serif_bold_italic, FontWeight.SemiBold, FontStyle.Normal),
        Font(R.font.pt_serif_bold_italic, FontWeight.SemiBold, FontStyle.Italic),
        Font(R.font.pt_serif_bold_italic, FontWeight.Bold, FontStyle.Normal),
        Font(R.font.pt_serif_bold_italic, FontWeight.Bold, FontStyle.Italic)
    )
    val MainHeading = PTSerif

    /**
     * 2. Bodoni Moda - Medium 500 (Subtext / Body / Secondary Text)
     */
    val BodoniModa = FontFamily(
        Font(R.font.bodoni_moda_medium, FontWeight.Normal, FontStyle.Normal),
        Font(R.font.bodoni_moda_medium, FontWeight.Normal, FontStyle.Italic),
        Font(R.font.bodoni_moda_medium, FontWeight.Medium, FontStyle.Normal),
        Font(R.font.bodoni_moda_medium, FontWeight.Medium, FontStyle.Italic),
        Font(R.font.bodoni_moda_medium, FontWeight.SemiBold, FontStyle.Normal),
        Font(R.font.bodoni_moda_medium, FontWeight.SemiBold, FontStyle.Italic),
        Font(R.font.bodoni_moda_medium, FontWeight.Bold, FontStyle.Normal),
        Font(R.font.bodoni_moda_medium, FontWeight.Bold, FontStyle.Italic)
    )
    val Subtext = BodoniModa

    /**
     * Editorial Serif mapped to PT Serif Bold 700 Italic
     */
    val Serif = PTSerif

    /**
     * UI & Clean text mapped to Bodoni Moda Medium 500
     */
    val Sans = BodoniModa

    /**
     * Stylistic display font mapped to PT Serif Bold 700 Italic
     */
    val Alkatra = PTSerif

    /**
     * Elegant serif display font mapped to Bodoni Moda Medium 500
     */
    val Bentham = BodoniModa

    /**
     * JetBrains Mono - Precision Monospace for Code & System
     */
    val Mono = FontFamily(
        Font(R.font.jetbrains_mono, FontWeight.Normal),
        Font(R.font.jetbrains_mono, FontWeight.Medium),
        Font(R.font.jetbrains_mono, FontWeight.Bold)
    )
}
