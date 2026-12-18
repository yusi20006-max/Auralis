package com.auralis.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection

private val AuralisDarkColorScheme = darkColorScheme(
    primary = AuralisColors.PrimaryBlue,
    onPrimary = AuralisColors.TextPrimary,
    secondary = AuralisColors.PrimaryViolet,
    onSecondary = AuralisColors.TextPrimary,
    tertiary = AuralisColors.AccentCyan,
    onTertiary = AuralisColors.BackgroundDeep,
    background = AuralisColors.BackgroundDeep,
    onBackground = AuralisColors.TextPrimary,
    surface = AuralisColors.Surface,
    onSurface = AuralisColors.TextPrimary,
    surfaceVariant = AuralisColors.SurfaceElevated,
    onSurfaceVariant = AuralisColors.TextSecondary,
    error = AuralisColors.Error,
    onError = AuralisColors.BackgroundDeep,
    outline = AuralisColors.BorderSubtle,
)

private val AuralisTypography = Typography(
    displayLarge = TextStyle(fontFamily = AuralisFontFamily, fontSize = AuralisTypeScale.HeroMax, fontWeight = FontWeight.Bold, lineHeight = AuralisLineHeight.Hero),
    headlineLarge = TextStyle(fontFamily = AuralisFontFamily, fontSize = AuralisTypeScale.TitleLargeMax, fontWeight = FontWeight.SemiBold, lineHeight = AuralisLineHeight.TitleLarge),
    titleLarge = TextStyle(fontFamily = AuralisFontFamily, fontSize = AuralisTypeScale.TitleMediumMax, fontWeight = FontWeight.SemiBold, lineHeight = AuralisLineHeight.TitleMedium),
    titleMedium = TextStyle(fontFamily = AuralisFontFamily, fontSize = AuralisTypeScale.BodyLarge, fontWeight = FontWeight.SemiBold, lineHeight = AuralisLineHeight.BodyLarge),
    bodyLarge = TextStyle(fontFamily = AuralisFontFamily, fontSize = AuralisTypeScale.BodyLarge, fontWeight = FontWeight.Normal, lineHeight = AuralisLineHeight.BodyLarge),
    bodyMedium = TextStyle(fontFamily = AuralisFontFamily, fontSize = AuralisTypeScale.BodyMedium, fontWeight = FontWeight.Normal, lineHeight = AuralisLineHeight.BodyMedium),
    labelSmall = TextStyle(fontFamily = AuralisFontFamily, fontSize = AuralisTypeScale.Caption, fontWeight = FontWeight.Normal, lineHeight = AuralisLineHeight.Caption),
)

private val AuralisLatinTypography = AuralisTypography.copy(
    displayLarge = AuralisTypography.displayLarge.copy(fontFamily = FontFamily.Default),
    headlineLarge = AuralisTypography.headlineLarge.copy(fontFamily = FontFamily.Default),
    titleLarge = AuralisTypography.titleLarge.copy(fontFamily = FontFamily.Default),
    titleMedium = AuralisTypography.titleMedium.copy(fontFamily = FontFamily.Default),
    bodyLarge = AuralisTypography.bodyLarge.copy(fontFamily = FontFamily.Default),
    bodyMedium = AuralisTypography.bodyMedium.copy(fontFamily = FontFamily.Default),
    labelSmall = AuralisTypography.labelSmall.copy(fontFamily = FontFamily.Default),
)

/** Keeps the dark brand palette while adapting layout direction and typography to the locale. */
@Composable
fun AuralisTheme(content: @Composable () -> Unit) {
    val language = LocalConfiguration.current.locales[0]?.language
    val isRtl = language == "fa" || language == "ar"
    CompositionLocalProvider(
        LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
    ) {
        MaterialTheme(
            colorScheme = AuralisDarkColorScheme,
            typography = if (isRtl) AuralisTypography else AuralisLatinTypography,
            shapes = AuralisShapes,
            content = content,
        )
    }
}
