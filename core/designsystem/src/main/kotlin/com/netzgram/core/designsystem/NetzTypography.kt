package com.netzgram.core.designsystem

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalTextApi::class)
val NetzSansFontFamily: FontFamily = FontFamily(
    Font(
        resId = R.font.plus_jakarta_sans_regular,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400)),
    ),
    Font(
        resId = R.font.plus_jakarta_sans_regular,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500)),
    ),
    Font(
        resId = R.font.plus_jakarta_sans_regular,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600)),
    ),
    Font(
        resId = R.font.plus_jakarta_sans_regular,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700)),
    ),
)

@OptIn(ExperimentalTextApi::class)
val NetzMonoFontFamily: FontFamily = FontFamily(
    Font(
        resId = R.font.jetbrains_mono_regular,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400)),
    ),
    Font(
        resId = R.font.jetbrains_mono_regular,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500)),
    ),
    Font(
        resId = R.font.jetbrains_mono_regular,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600)),
    ),
    Font(
        resId = R.font.jetbrains_mono_regular,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700)),
    ),
)

fun createNetzTypography(fontScale: Float = 1.0f): Typography {
    val scale = fontScale.coerceIn(0.8f, 1.4f)
    return Typography(
        displayLarge = TextStyle(
            fontFamily = NetzSansFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = (32f * scale).sp,
            lineHeight = (40f * scale).sp,
            letterSpacing = (-0.5f).sp,
        ),
        headlineMedium = TextStyle(
            fontFamily = NetzSansFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (24f * scale).sp,
            lineHeight = (30f * scale).sp,
            letterSpacing = (-0.25f).sp,
        ),
        headlineSmall = TextStyle(
            fontFamily = NetzSansFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (20f * scale).sp,
            lineHeight = (26f * scale).sp,
        ),
        titleLarge = TextStyle(
            fontFamily = NetzSansFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (18f * scale).sp,
            lineHeight = (24f * scale).sp,
        ),
        titleMedium = TextStyle(
            fontFamily = NetzSansFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (16f * scale).sp,
            lineHeight = (22f * scale).sp,
            letterSpacing = 0.1.sp,
        ),
        titleSmall = TextStyle(
            fontFamily = NetzSansFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = (14f * scale).sp,
            lineHeight = (20f * scale).sp,
            letterSpacing = 0.1.sp,
        ),
        bodyLarge = TextStyle(
            fontFamily = NetzSansFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (15.5f * scale).sp,
            lineHeight = (22f * scale).sp,
        ),
        bodyMedium = TextStyle(
            fontFamily = NetzSansFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (14f * scale).sp,
            lineHeight = (20f * scale).sp,
        ),
        bodySmall = TextStyle(
            fontFamily = NetzSansFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = (12.5f * scale).sp,
            lineHeight = (17f * scale).sp,
        ),
        labelLarge = TextStyle(
            fontFamily = NetzSansFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (14f * scale).sp,
            lineHeight = (18f * scale).sp,
            letterSpacing = 0.15.sp,
        ),
        labelMedium = TextStyle(
            fontFamily = NetzSansFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = (12f * scale).sp,
            lineHeight = (16f * scale).sp,
            letterSpacing = 0.25.sp,
        ),
        labelSmall = TextStyle(
            fontFamily = NetzMonoFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = (11f * scale).sp,
            lineHeight = (14f * scale).sp,
            letterSpacing = 0.3.sp,
        ),
    )
}
