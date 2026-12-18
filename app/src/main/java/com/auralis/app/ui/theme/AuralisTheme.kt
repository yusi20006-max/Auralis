package com.auralis.app.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection

enum class AuralisThemeMode { SYSTEM, LIGHT, DARK }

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

private val AuralisLightColorScheme = lightColorScheme(
    primary = Color(0xFF2459B8),
    onPrimary = Color.White,
    secondary = Color(0xFF6740A5),
    onSecondary = Color.White,
    tertiary = Color(0xFF007F8B),
    onTertiary = Color.White,
    background = Color(0xFFF6F8FC),
    onBackground = Color(0xFF172033),
    surface = Color.White,
    onSurface = Color(0xFF172033),
    surfaceVariant = Color(0xFFEAF0F8),
    onSurfaceVariant = Color(0xFF526079),
    error = Color(0xFFB3261E),
    onError = Color.White,
    outline = Color(0xFFD8E0EB),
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

/** Keeps the existing Dark Azurite brand palette and adds accessible light/system variants. */
@Composable
fun AuralisTheme(
    themeMode: AuralisThemeMode = AuralisThemeMode.SYSTEM,
    dynamicColorEnabled: Boolean = false,
    content: @Composable () -> Unit,
) {
    val language = LocalConfiguration.current.locales[0]?.language
    val isRtl = language != "en"
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        AuralisThemeMode.SYSTEM -> systemDark
        AuralisThemeMode.LIGHT -> false
        AuralisThemeMode.DARK -> true
    }
    SideEffect { AuralisColors.isLight = !useDark }
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColorEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && useDark ->
            dynamicDarkColorScheme(context)
        dynamicColorEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            dynamicLightColorScheme(context)
        useDark -> AuralisDarkColorScheme
        else -> AuralisLightColorScheme
    }
    CompositionLocalProvider(
        LocalLayoutDirection provides if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = if (isRtl) AuralisTypography else AuralisLatinTypography,
            shapes = AuralisShapes,
            content = content,
        )
    }
}
