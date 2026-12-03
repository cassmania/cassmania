package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class MacPalette(
    val isDark: Boolean,
    val windowBackground: Color,
    val windowSurface: Color,
    val sidebarSurface: Color,
    val elevatedSurface: Color,
    val border: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val accent: Color,
    val bullColor: Color,
    val bearColor: Color,
    val ma7Color: Color,
    val ma25Color: Color,
    val amber: Color
)

private val LightMacPalette = MacPalette(
    isDark = false,
    windowBackground = MacLightBackground,
    windowSurface = MacLightWindowSurface,
    sidebarSurface = MacLightSidebarSurface,
    elevatedSurface = MacLightElevatedSurface,
    border = MacLightBorder,
    divider = MacLightDivider,
    textPrimary = MacLightTextPrimary,
    textSecondary = MacLightTextSecondary,
    textTertiary = MacLightTextTertiary,
    accent = AppleBlueLight,
    bullColor = AppleGreenLight,
    bearColor = AppleRedLight,
    ma7Color = AppleAmberLight,
    ma25Color = ApplePurpleLight,
    amber = AppleAmberLight
)

private val DarkMacPalette = MacPalette(
    isDark = true,
    windowBackground = MacDarkBackground,
    windowSurface = MacDarkWindowSurface,
    sidebarSurface = MacDarkSidebarSurface,
    elevatedSurface = MacDarkElevatedSurface,
    border = MacDarkBorder,
    divider = MacDarkDivider,
    textPrimary = MacDarkTextPrimary,
    textSecondary = MacDarkTextSecondary,
    textTertiary = MacDarkTextTertiary,
    accent = AppleBlueDark,
    bullColor = AppleGreenDark,
    bearColor = AppleRedDark,
    ma7Color = AppleAmberDark,
    ma25Color = ApplePurpleDark,
    amber = AppleAmberDark
)

val LocalMacPalette = staticCompositionLocalOf { DarkMacPalette }

private val MacDarkColorScheme = darkColorScheme(
    primary = AppleBlueDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF0A3264),
    onPrimaryContainer = Color(0xFFD6E4FF),
    secondary = AppleAmberDark,
    onSecondary = Color.Black,
    background = MacDarkBackground,
    onBackground = MacDarkTextPrimary,
    surface = MacDarkWindowSurface,
    onSurface = MacDarkTextPrimary,
    surfaceVariant = MacDarkElevatedSurface,
    onSurfaceVariant = MacDarkTextSecondary,
    outline = MacDarkBorder,
    outlineVariant = MacDarkDivider,
    error = AppleRedDark
)

private val MacLightColorScheme = lightColorScheme(
    primary = AppleBlueLight,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE3F0FF),
    onPrimaryContainer = Color(0xFF00326B),
    secondary = AppleAmberLight,
    onSecondary = Color.White,
    background = MacLightBackground,
    onBackground = MacLightTextPrimary,
    surface = MacLightWindowSurface,
    onSurface = MacLightTextPrimary,
    surfaceVariant = MacLightElevatedSurface,
    onSurfaceVariant = MacLightTextSecondary,
    outline = MacLightBorder,
    outlineVariant = MacLightDivider,
    error = AppleRedLight
)

val MacShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun CoinChartTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    koreaColorStyle: Boolean = false,
    content: @Composable () -> Unit
) {
    val basePalette = if (darkTheme) DarkMacPalette else LightMacPalette
    val macPalette = if (koreaColorStyle) {
        basePalette.copy(
            bullColor = if (darkTheme) KoreaUpDark else KoreaUpLight,
            bearColor = if (darkTheme) KoreaDownDark else KoreaDownLight
        )
    } else {
        basePalette
    }
    val colorScheme = if (darkTheme) MacDarkColorScheme else MacLightColorScheme

    CompositionLocalProvider(LocalMacPalette provides macPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = MacShapes,
            content = content
        )
    }
}
