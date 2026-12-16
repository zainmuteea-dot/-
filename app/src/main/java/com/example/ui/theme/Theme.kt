package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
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
    primary = EmeraldDarkPrimary,
    onPrimary = EmeraldDarkOnPrimary,
    primaryContainer = EmeraldDarkPrimaryContainer,
    onPrimaryContainer = EmeraldDarkOnPrimaryContainer,
    secondary = EmeraldDarkPrimary,
    onSecondary = EmeraldDarkOnPrimary,
    secondaryContainer = DarkSurfaceVariant,
    onSecondaryContainer = DarkOnSurface,
    tertiary = EmeraldVibrant,
    onTertiary = EmeraldOnPrimary,
    tertiaryContainer = DarkSurfaceVariant,
    onTertiaryContainer = EmeraldDarkOnPrimaryContainer,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurface,
    outline = DarkOutline,
    error = AlertError,
    onError = AlertOnError,
    errorContainer = AlertErrorContainer,
    onErrorContainer = AlertOnErrorContainer
)

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = EmeraldOnPrimary,
    primaryContainer = EmeraldPrimaryContainer,
    onPrimaryContainer = EmeraldOnPrimaryContainer,
    secondary = JadeSecondary,
    onSecondary = JadeOnSecondary,
    secondaryContainer = JadeSecondaryContainer,
    onSecondaryContainer = JadeOnSecondaryContainer,
    tertiary = LeafTertiary,
    onTertiary = LeafOnTertiary,
    tertiaryContainer = LeafTertiaryContainer,
    onTertiaryContainer = LeafOnTertiaryContainer,
    background = MintBackground,
    onBackground = InkOnSurface,
    surface = PureSurface,
    onSurface = InkOnSurface,
    surfaceVariant = MintSurfaceVariant,
    onSurfaceVariant = MutedOnSurface,
    outline = HairlineOutline,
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
    darkTheme: Boolean = isSystemInDarkTheme(),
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
