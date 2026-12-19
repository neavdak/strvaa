package com.example.strvaa.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.strvaa.model.PaceZone

object StrvaaColors {
    val Blaze = Color(0xFFFF5A1F)
    val BlazeSoft = Color(0xFFFF8A4C)
    val BlazeGlow = Color(0xFFFF3D00)
    val StartMint = Color(0xFF00D68F)
    val FinishCoral = Color(0xFFFF3366)

    val ZoneEasy = Color(0xFF00D68F)
    val ZoneSteady = Color(0xFFFFC107)
    val ZoneBrisk = Color(0xFFFF6D2E)
    val ZoneFast = Color(0xFFFF2E63)

    val DarkBg = Color(0xFF0B0F14)
    val DarkSurface = Color(0xFF131922)
    val DarkSurfaceHigh = Color(0xFF1C2430)
    val DarkOutline = Color(0xFF283241)

    val LightBg = Color(0xFFF5F6F8)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceHigh = Color(0xFFEBEEF2)
    val LightOutline = Color(0xFFD7DDE5)

    fun forZone(zone: PaceZone): Color = when (zone) {
        PaceZone.EASY -> ZoneEasy
        PaceZone.STEADY -> ZoneSteady
        PaceZone.BRISK -> ZoneBrisk
        PaceZone.FAST -> ZoneFast
    }
}

private val DarkColors = darkColorScheme(
    primary = StrvaaColors.Blaze,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF471807),
    onPrimaryContainer = Color(0xFFFFDBCF),
    secondary = StrvaaColors.StartMint,
    onSecondary = Color(0xFF002114),
    secondaryContainer = Color(0xFF003824),
    onSecondaryContainer = Color(0xFF8EF8CE),
    tertiary = Color(0xFF38BDF8),
    background = StrvaaColors.DarkBg,
    onBackground = Color(0xFFF1F5F9),
    surface = StrvaaColors.DarkSurface,
    onSurface = Color(0xFFF1F5F9),
    surfaceVariant = StrvaaColors.DarkSurfaceHigh,
    onSurfaceVariant = Color(0xFF94A3B8),
    surfaceContainer = StrvaaColors.DarkSurface,
    surfaceContainerHigh = StrvaaColors.DarkSurfaceHigh,
    surfaceContainerLowest = StrvaaColors.DarkBg,
    outline = StrvaaColors.DarkOutline,
    outlineVariant = Color(0xFF1E2633),
    error = Color(0xFFFF5C77),
    onError = Color.White,
)

private val LightColors = lightColorScheme(
    primary = StrvaaColors.Blaze,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE4DA),
    onPrimaryContainer = Color(0xFF3D1000),
    secondary = Color(0xFF008F5F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD1FAE5),
    onSecondaryContainer = Color(0xFF002114),
    tertiary = Color(0xFF0284C7),
    background = StrvaaColors.LightBg,
    onBackground = Color(0xFF0F172A),
    surface = StrvaaColors.LightSurface,
    onSurface = Color(0xFF0F172A),
    surfaceVariant = StrvaaColors.LightSurfaceHigh,
    onSurfaceVariant = Color(0xFF526071),
    surfaceContainer = StrvaaColors.LightSurface,
    surfaceContainerHigh = StrvaaColors.LightSurfaceHigh,
    surfaceContainerLowest = Color.White,
    outline = StrvaaColors.LightOutline,
    outlineVariant = Color(0xFFE5E9F0),
    error = Color(0xFFDC2646),
    onError = Color.White,
)

private val StrvaaTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Black,
        fontSize = 44.sp,
        lineHeight = 48.sp,
        letterSpacing = (-1.2).sp,
        fontFeatureSettings = "tnum",
    ),
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 30.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.6).sp,
        fontFeatureSettings = "tnum",
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 24.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.2.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        lineHeight = 12.sp,
        letterSpacing = 0.6.sp,
    ),
)

@Composable
fun StrvaaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = StrvaaTypography,
        content = content,
    )
}
