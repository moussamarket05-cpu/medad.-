package com.medad.reader.ui.theme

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
import com.medad.reader.data.preferences.ThemeMode

private val MedadLightColors = lightColorScheme(
    primary = Color(0xFF1B4D5C),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD2EAF2),
    onPrimaryContainer = Color(0xFF0A2A34),
    secondary = Color(0xFF8A623C),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF3E2D0),
    onSecondaryContainer = Color(0xFF33200D),
    background = Color(0xFFFAF7F2),
    onBackground = Color(0xFF1D1B18),
    surface = Color(0xFFFFFDF9),
    onSurface = Color(0xFF1D1B18),
    surfaceVariant = Color(0xFFEBE4D8),
    onSurfaceVariant = Color(0xFF4B453C),
    outline = Color(0xFF80786C),
    error = Color(0xFFB3261E)
)

private val MedadDarkColors = darkColorScheme(
    primary = Color(0xFF83C5D8),
    onPrimary = Color(0xFF07313D),
    primaryContainer = Color(0xFF154352),
    onPrimaryContainer = Color(0xFFD2EAF2),
    secondary = Color(0xFFD8B48E),
    onSecondary = Color(0xFF3B2611),
    secondaryContainer = Color(0xFF54391F),
    onSecondaryContainer = Color(0xFFF3E2D0),
    background = Color(0xFF121417),
    onBackground = Color(0xFFE9E4DC),
    surface = Color(0xFF191C20),
    onSurface = Color(0xFFE9E4DC),
    surfaceVariant = Color(0xFF282D33),
    onSurfaceVariant = Color(0xFFC8C1B6),
    outline = Color(0xFF8B857B),
    error = Color(0xFFF2B8B5)
)

val MedadTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 30.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 24.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 25.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun MedadTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    MaterialTheme(
        colorScheme = if (darkTheme) MedadDarkColors else MedadLightColors,
        typography = MedadTypography,
        content = content
    )
}
