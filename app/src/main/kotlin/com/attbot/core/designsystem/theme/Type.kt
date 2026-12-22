package com.attbot.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.attbot.R

/**
 * Hand-drawn heading face: Kalam Bold (OFL, bundled in res/font, licence in assets/licenses).
 * Deliberately NOT Comic Sans.
 */
val KalamFamily: FontFamily = FontFamily(
    Font(R.font.kalam_bold, weight = FontWeight.Bold),
)

/**
 * Body face: Nunito variable font (OFL, bundled in res/font). We pin one [Font] per weight
 * with [FontVariation.Settings] (supported from API 26, our minSdk) so text styles can pick
 * any weight without shipping six static files.
 */
@OptIn(ExperimentalTextApi::class)
val NunitoFamily: FontFamily = FontFamily(
    Font(
        R.font.nunito_variable,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400)),
    ),
    Font(
        R.font.nunito_variable,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500)),
    ),
    Font(
        R.font.nunito_variable,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600)),
    ),
    Font(
        R.font.nunito_variable,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700)),
    ),
    Font(
        R.font.nunito_variable,
        weight = FontWeight.ExtraBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(800)),
    ),
)

/**
 * AttBot type scale. Colours are intentionally left unspecified so text picks up
 * `LocalContentColor` (ink by default).
 */
@Immutable
data class AttBotTypography(
    /** The big percentage in the gauge. */
    val gaugeValue: TextStyle = TextStyle(
        fontFamily = KalamFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 38.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.5).sp,
    ),
    val displayLarge: TextStyle = TextStyle(
        fontFamily = KalamFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 40.sp,
        lineHeight = 46.sp,
    ),
    val headlineLarge: TextStyle = TextStyle(
        fontFamily = KalamFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
    ),
    val headlineMedium: TextStyle = TextStyle(
        fontFamily = KalamFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
    ),
    val titleLarge: TextStyle = TextStyle(
        fontFamily = KalamFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    val titleMedium: TextStyle = TextStyle(
        fontFamily = NunitoFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    val bodyLarge: TextStyle = TextStyle(
        fontFamily = NunitoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    val bodyMedium: TextStyle = TextStyle(
        fontFamily = NunitoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    val bodySmall: TextStyle = TextStyle(
        fontFamily = NunitoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    val labelLarge: TextStyle = TextStyle(
        fontFamily = NunitoFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.2.sp,
    ),
    val labelMedium: TextStyle = TextStyle(
        fontFamily = NunitoFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp,
    ),
    val labelSmall: TextStyle = TextStyle(
        fontFamily = NunitoFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.6.sp,
    ),
    /** Bold numeric stat values. */
    val statValue: TextStyle = TextStyle(
        fontFamily = NunitoFamily,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 20.sp,
        lineHeight = 24.sp,
    ),
    /** Small handwritten annotations ("today!", "nice work", doodle captions). */
    val handNote: TextStyle = TextStyle(
        fontFamily = KalamFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 20.sp,
    ),
)

val LocalAttBotTypography = androidx.compose.runtime.staticCompositionLocalOf { AttBotTypography() }

/** Material 3 typography mapped onto our fonts so any M3 component stays on-brand. */
internal fun materialTypographyFrom(t: AttBotTypography): Typography = Typography(
    displayLarge = t.displayLarge,
    displayMedium = t.headlineLarge,
    displaySmall = t.headlineMedium,
    headlineLarge = t.headlineLarge,
    headlineMedium = t.headlineMedium,
    headlineSmall = t.titleLarge,
    titleLarge = t.titleLarge,
    titleMedium = t.titleMedium,
    titleSmall = t.labelLarge,
    bodyLarge = t.bodyLarge,
    bodyMedium = t.bodyMedium,
    bodySmall = t.bodySmall,
    labelLarge = t.labelLarge,
    labelMedium = t.labelMedium,
    labelSmall = t.labelSmall,
)
