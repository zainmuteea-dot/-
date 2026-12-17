package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = BrandBlue,
    onPrimary = EmeraldOnPrimary,
    primaryContainer = BrandNavy,
    onPrimaryContainer = BrandBlueTint,
    secondary = BrandOrange,
    onSecondary = EmeraldOnPrimary,
    secondaryContainer = DarkSurfaceVariant,
    onSecondaryContainer = DarkOnSurface,
    tertiary = BrandOrange,
    onTertiary = EmeraldOnPrimary,
    tertiaryContainer = DarkSurfaceVariant,
    onTertiaryContainer = DarkOnSurface,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = BrandBlueTint,
    outline = DarkOutline,
    error = AlertError,
    onError = AlertOnError,
    errorContainer = AlertErrorContainer,
    onErrorContainer = AlertOnErrorContainer
)

private val LightColorScheme = lightColorScheme(
    primary = BrandBlue,
    onPrimary = EmeraldOnPrimary,
    primaryContainer = BrandBlueTint,
    onPrimaryContainer = BrandNavy,
    secondary = BrandNavy,
    onSecondary = EmeraldOnPrimary,
    secondaryContainer = BrandBlueTint,
    onSecondaryContainer = BrandNavy,
    tertiary = BrandOrange,
    onTertiary = EmeraldOnPrimary,
    tertiaryContainer = BrandOrangeTint,
    onTertiaryContainer = BrandNavy,
    background = BrandBackground,
    onBackground = BrandNavy,
    surface = BrandSurface,
    onSurface = BrandNavy,
    surfaceVariant = BrandBlueTint,
    onSurfaceVariant = BrandMutedText,
    outline = BrandOutline,
    error = AlertError,
    onError = AlertOnError,
    errorContainer = AlertErrorContainer,
    onErrorContainer = AlertOnErrorContainer
)

val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun AlmasnaaStoreTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = AppShapes,
            content = content
        )
    }
}
