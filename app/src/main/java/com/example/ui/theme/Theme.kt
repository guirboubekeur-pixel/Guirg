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

private val LightColorScheme = lightColorScheme(
    primary = OasisTealPrimary,
    onPrimary = OasisTealOnPrimary,
    primaryContainer = OasisTealContainer,
    onPrimaryContainer = OasisTealOnContainer,
    secondary = DesertOchreSecondary,
    onSecondary = DesertOchreOnSecondary,
    secondaryContainer = DesertOchreContainer,
    onSecondaryContainer = DesertOchreOnContainer,
    tertiary = ExcelEmeraldTertiary,
    onTertiary = ExcelEmeraldOnTertiary,
    tertiaryContainer = ExcelEmeraldContainer,
    onTertiaryContainer = ExcelEmeraldOnContainer,
    background = LimestoneBackground,
    onBackground = InkOnSurface,
    surface = LimestoneSurface,
    onSurface = InkOnSurface,
    surfaceVariant = LimestoneSurfaceVariant,
    onSurfaceVariant = InkOnSurfaceVariant,
    surfaceContainerLowest = LimestoneSurface,
    surfaceContainerLow = LimestoneSurfaceContainerLow,
    surfaceContainer = LimestoneSurfaceContainerLow,
    surfaceContainerHigh = LimestoneSurfaceContainerHigh,
    surfaceContainerHighest = LimestoneSurfaceVariant,
    outline = OutlineSubtle,
    outlineVariant = OutlineVariantSubtle,
    error = ErrorRed,
    errorContainer = ErrorContainerLight,
    onErrorContainer = OnErrorContainerLight
)

private val DarkColorScheme = darkColorScheme(
    primary = OasisTealDarkPrimary,
    onPrimary = OasisTealDarkOnPrimary,
    primaryContainer = OasisTealDarkContainer,
    onPrimaryContainer = OasisTealDarkOnContainer,
    secondary = DesertOchreDarkSecondary,
    onSecondary = DesertOchreDarkOnSecondary,
    secondaryContainer = DesertOchreDarkContainer,
    onSecondaryContainer = DesertOchreDarkOnContainer,
    tertiary = ExcelEmeraldDarkTertiary,
    onTertiary = ExcelEmeraldDarkOnTertiary,
    tertiaryContainer = ExcelEmeraldDarkContainer,
    onTertiaryContainer = ExcelEmeraldDarkOnContainer,
    background = HydroSlateDarkBackground,
    onBackground = HydroLightOnSurface,
    surface = HydroSlateDarkSurface,
    onSurface = HydroLightOnSurface,
    surfaceVariant = HydroSlateDarkSurfaceVariant,
    onSurfaceVariant = HydroMutedOnSurface,
    surfaceContainerLowest = HydroSlateDarkBackground,
    surfaceContainerLow = HydroSlateDarkSurfaceLow,
    surfaceContainer = HydroSlateDarkSurface,
    surfaceContainerHigh = HydroSlateDarkSurfaceHigh,
    surfaceContainerHighest = HydroSlateDarkSurfaceVariant,
    outline = HydroDarkOutline,
    outlineVariant = HydroDarkOutlineVariant
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ManaqebTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
