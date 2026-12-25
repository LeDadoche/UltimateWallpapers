// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import io.github.ultimatewallpapers.data.model.AppColorPalette
import io.github.ultimatewallpapers.data.model.AppThemeMode

private val CyanNightLightColorScheme = lightColorScheme(
    primary = PrimaryLight,
    onPrimary = OnPrimaryLight,
    primaryContainer = PrimaryContainerLight,
    onPrimaryContainer = OnPrimaryContainerLight,
    secondary = SecondaryLight,
    onSecondary = OnSecondaryLight,
    secondaryContainer = SecondaryContainerLight,
    onSecondaryContainer = OnSecondaryContainerLight,
    tertiary = TertiaryLight,
    onTertiary = OnTertiaryLight,
    tertiaryContainer = TertiaryContainerLight,
    onTertiaryContainer = OnTertiaryContainerLight,
    background = BackgroundLight,
    onBackground = OnBackgroundLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight,
    surfaceContainerLowest = SurfaceContainerLowestLight,
    surfaceContainerLow = SurfaceContainerLowLight,
    surfaceContainer = SurfaceContainerLight,
    surfaceContainerHigh = SurfaceContainerHighLight,
    surfaceContainerHighest = SurfaceContainerHighestLight,
)

private val CyanNightDarkColorScheme = darkColorScheme(
    primary = PrimaryDark,
    onPrimary = OnPrimaryDark,
    primaryContainer = PrimaryContainerDark,
    onPrimaryContainer = OnPrimaryContainerDark,
    secondary = SecondaryDark,
    onSecondary = OnSecondaryDark,
    secondaryContainer = SecondaryContainerDark,
    onSecondaryContainer = OnSecondaryContainerDark,
    tertiary = TertiaryDark,
    onTertiary = OnTertiaryDark,
    tertiaryContainer = TertiaryContainerDark,
    onTertiaryContainer = OnTertiaryContainerDark,
    background = BackgroundDark,
    onBackground = OnBackgroundDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
    surfaceContainerLowest = SurfaceContainerLowestDark,
    surfaceContainerLow = SurfaceContainerLowDark,
    surfaceContainer = SurfaceContainerDark,
    surfaceContainerHigh = SurfaceContainerHighDark,
    surfaceContainerHighest = SurfaceContainerHighestDark,
)

private val CoralPeachLightColorScheme = lightColorScheme(
    primary = CoralPrimaryLight,
    onPrimary = CoralOnPrimaryLight,
    primaryContainer = CoralPrimaryContainerLight,
    onPrimaryContainer = CoralOnPrimaryContainerLight,
    secondary = CoralSecondaryLight,
    onSecondary = CoralOnSecondaryLight,
    secondaryContainer = CoralSecondaryContainerLight,
    onSecondaryContainer = CoralOnSecondaryContainerLight,
    tertiary = CoralTertiaryLight,
    onTertiary = CoralOnTertiaryLight,
    tertiaryContainer = CoralTertiaryContainerLight,
    onTertiaryContainer = CoralOnTertiaryContainerLight,
    background = CoralBackgroundLight,
    onBackground = CoralOnBackgroundLight,
    surface = CoralSurfaceLight,
    onSurface = CoralOnSurfaceLight,
    surfaceVariant = CoralSurfaceVariantLight,
    onSurfaceVariant = CoralOnSurfaceVariantLight,
    outline = CoralOutlineLight,
    outlineVariant = CoralOutlineVariantLight,
    surfaceContainerLowest = CoralSurfaceContainerLowestLight,
    surfaceContainerLow = CoralSurfaceContainerLowLight,
    surfaceContainer = CoralSurfaceContainerLight,
    surfaceContainerHigh = CoralSurfaceContainerHighLight,
    surfaceContainerHighest = CoralSurfaceContainerHighestLight,
)

private val CoralPeachDarkColorScheme = darkColorScheme(
    primary = CoralPrimaryDark,
    onPrimary = CoralOnPrimaryDark,
    primaryContainer = CoralPrimaryContainerDark,
    onPrimaryContainer = CoralOnPrimaryContainerDark,
    secondary = CoralSecondaryDark,
    onSecondary = CoralOnSecondaryDark,
    secondaryContainer = CoralSecondaryContainerDark,
    onSecondaryContainer = CoralOnSecondaryContainerDark,
    tertiary = CoralTertiaryDark,
    onTertiary = CoralOnTertiaryDark,
    tertiaryContainer = CoralTertiaryContainerDark,
    onTertiaryContainer = CoralOnTertiaryContainerDark,
    background = CoralBackgroundDark,
    onBackground = CoralOnBackgroundDark,
    surface = CoralSurfaceDark,
    onSurface = CoralOnSurfaceDark,
    surfaceVariant = CoralSurfaceVariantDark,
    onSurfaceVariant = CoralOnSurfaceVariantDark,
    outline = CoralOutlineDark,
    outlineVariant = CoralOutlineVariantDark,
    surfaceContainerLowest = CoralSurfaceContainerLowestDark,
    surfaceContainerLow = CoralSurfaceContainerLowDark,
    surfaceContainer = CoralSurfaceContainerDark,
    surfaceContainerHigh = CoralSurfaceContainerHighDark,
    surfaceContainerHighest = CoralSurfaceContainerHighestDark,
)

private val EmeraldMintLightColorScheme = lightColorScheme(
    primary = EmeraldPrimaryLight,
    onPrimary = EmeraldOnPrimaryLight,
    primaryContainer = EmeraldPrimaryContainerLight,
    onPrimaryContainer = EmeraldOnPrimaryContainerLight,
    secondary = EmeraldSecondaryLight,
    onSecondary = EmeraldOnSecondaryLight,
    secondaryContainer = EmeraldSecondaryContainerLight,
    onSecondaryContainer = EmeraldOnSecondaryContainerLight,
    tertiary = EmeraldTertiaryLight,
    onTertiary = EmeraldOnTertiaryLight,
    tertiaryContainer = EmeraldTertiaryContainerLight,
    onTertiaryContainer = EmeraldOnTertiaryContainerLight,
    background = EmeraldBackgroundLight,
    onBackground = EmeraldOnBackgroundLight,
    surface = EmeraldSurfaceLight,
    onSurface = EmeraldOnSurfaceLight,
    surfaceVariant = EmeraldSurfaceVariantLight,
    onSurfaceVariant = EmeraldOnSurfaceVariantLight,
    outline = EmeraldOutlineLight,
    outlineVariant = EmeraldOutlineVariantLight,
    surfaceContainerLowest = EmeraldSurfaceContainerLowestLight,
    surfaceContainerLow = EmeraldSurfaceContainerLowLight,
    surfaceContainer = EmeraldSurfaceContainerLight,
    surfaceContainerHigh = EmeraldSurfaceContainerHighLight,
    surfaceContainerHighest = EmeraldSurfaceContainerHighestLight,
)

private val EmeraldMintDarkColorScheme = darkColorScheme(
    primary = EmeraldPrimaryDark,
    onPrimary = EmeraldOnPrimaryDark,
    primaryContainer = EmeraldPrimaryContainerDark,
    onPrimaryContainer = EmeraldOnPrimaryContainerDark,
    secondary = EmeraldSecondaryDark,
    onSecondary = EmeraldOnSecondaryDark,
    secondaryContainer = EmeraldSecondaryContainerDark,
    onSecondaryContainer = EmeraldOnSecondaryContainerDark,
    tertiary = EmeraldTertiaryDark,
    onTertiary = EmeraldOnTertiaryDark,
    tertiaryContainer = EmeraldTertiaryContainerDark,
    onTertiaryContainer = EmeraldOnTertiaryContainerDark,
    background = EmeraldBackgroundDark,
    onBackground = EmeraldOnBackgroundDark,
    surface = EmeraldSurfaceDark,
    onSurface = EmeraldOnSurfaceDark,
    surfaceVariant = EmeraldSurfaceVariantDark,
    onSurfaceVariant = EmeraldOnSurfaceVariantDark,
    outline = EmeraldOutlineDark,
    outlineVariant = EmeraldOutlineVariantDark,
    surfaceContainerLowest = EmeraldSurfaceContainerLowestDark,
    surfaceContainerLow = EmeraldSurfaceContainerLowDark,
    surfaceContainer = EmeraldSurfaceContainerDark,
    surfaceContainerHigh = EmeraldSurfaceContainerHighDark,
    surfaceContainerHighest = EmeraldSurfaceContainerHighestDark,
)

private val IndigoLavenderLightColorScheme = lightColorScheme(
    primary = IndigoPrimaryLight,
    onPrimary = IndigoOnPrimaryLight,
    primaryContainer = IndigoPrimaryContainerLight,
    onPrimaryContainer = IndigoOnPrimaryContainerLight,
    secondary = IndigoSecondaryLight,
    onSecondary = IndigoOnSecondaryLight,
    secondaryContainer = IndigoSecondaryContainerLight,
    onSecondaryContainer = IndigoOnSecondaryContainerLight,
    tertiary = IndigoTertiaryLight,
    onTertiary = IndigoOnTertiaryLight,
    tertiaryContainer = IndigoTertiaryContainerLight,
    onTertiaryContainer = IndigoOnTertiaryContainerLight,
    background = IndigoBackgroundLight,
    onBackground = IndigoOnBackgroundLight,
    surface = IndigoSurfaceLight,
    onSurface = IndigoOnSurfaceLight,
    surfaceVariant = IndigoSurfaceVariantLight,
    onSurfaceVariant = IndigoOnSurfaceVariantLight,
    outline = IndigoOutlineLight,
    outlineVariant = IndigoOutlineVariantLight,
    surfaceContainerLowest = IndigoSurfaceContainerLowestLight,
    surfaceContainerLow = IndigoSurfaceContainerLowLight,
    surfaceContainer = IndigoSurfaceContainerLight,
    surfaceContainerHigh = IndigoSurfaceContainerHighLight,
    surfaceContainerHighest = IndigoSurfaceContainerHighestLight,
)

private val IndigoLavenderDarkColorScheme = darkColorScheme(
    primary = IndigoPrimaryDark,
    onPrimary = IndigoOnPrimaryDark,
    primaryContainer = IndigoPrimaryContainerDark,
    onPrimaryContainer = IndigoOnPrimaryContainerDark,
    secondary = IndigoSecondaryDark,
    onSecondary = IndigoOnSecondaryDark,
    secondaryContainer = IndigoSecondaryContainerDark,
    onSecondaryContainer = IndigoOnSecondaryContainerDark,
    tertiary = IndigoTertiaryDark,
    onTertiary = IndigoOnTertiaryDark,
    tertiaryContainer = IndigoTertiaryContainerDark,
    onTertiaryContainer = IndigoOnTertiaryContainerDark,
    background = IndigoBackgroundDark,
    onBackground = IndigoOnBackgroundDark,
    surface = IndigoSurfaceDark,
    onSurface = IndigoOnSurfaceDark,
    surfaceVariant = IndigoSurfaceVariantDark,
    onSurfaceVariant = IndigoOnSurfaceVariantDark,
    outline = IndigoOutlineDark,
    outlineVariant = IndigoOutlineVariantDark,
    surfaceContainerLowest = IndigoSurfaceContainerLowestDark,
    surfaceContainerLow = IndigoSurfaceContainerLowDark,
    surfaceContainer = IndigoSurfaceContainerDark,
    surfaceContainerHigh = IndigoSurfaceContainerHighDark,
    surfaceContainerHighest = IndigoSurfaceContainerHighestDark,
)

private val AmberSlateLightColorScheme = lightColorScheme(
    primary = AmberPrimaryLight,
    onPrimary = AmberOnPrimaryLight,
    primaryContainer = AmberPrimaryContainerLight,
    onPrimaryContainer = AmberOnPrimaryContainerLight,
    secondary = AmberSecondaryLight,
    onSecondary = AmberOnSecondaryLight,
    secondaryContainer = AmberSecondaryContainerLight,
    onSecondaryContainer = AmberOnSecondaryContainerLight,
    tertiary = AmberTertiaryLight,
    onTertiary = AmberOnTertiaryLight,
    tertiaryContainer = AmberTertiaryContainerLight,
    onTertiaryContainer = AmberOnTertiaryContainerLight,
    background = AmberBackgroundLight,
    onBackground = AmberOnBackgroundLight,
    surface = AmberSurfaceLight,
    onSurface = AmberOnSurfaceLight,
    surfaceVariant = AmberSurfaceVariantLight,
    onSurfaceVariant = AmberOnSurfaceVariantLight,
    outline = AmberOutlineLight,
    outlineVariant = AmberOutlineVariantLight,
    surfaceContainerLowest = AmberSurfaceContainerLowestLight,
    surfaceContainerLow = AmberSurfaceContainerLowLight,
    surfaceContainer = AmberSurfaceContainerLight,
    surfaceContainerHigh = AmberSurfaceContainerHighLight,
    surfaceContainerHighest = AmberSurfaceContainerHighestLight,
)

private val AmberSlateDarkColorScheme = darkColorScheme(
    primary = AmberPrimaryDark,
    onPrimary = AmberOnPrimaryDark,
    primaryContainer = AmberPrimaryContainerDark,
    onPrimaryContainer = AmberOnPrimaryContainerDark,
    secondary = AmberSecondaryDark,
    onSecondary = AmberOnSecondaryDark,
    secondaryContainer = AmberSecondaryContainerDark,
    onSecondaryContainer = AmberOnSecondaryContainerDark,
    tertiary = AmberTertiaryDark,
    onTertiary = AmberOnTertiaryDark,
    tertiaryContainer = AmberTertiaryContainerDark,
    onTertiaryContainer = AmberOnTertiaryContainerDark,
    background = AmberBackgroundDark,
    onBackground = AmberOnBackgroundDark,
    surface = AmberSurfaceDark,
    onSurface = AmberOnSurfaceDark,
    surfaceVariant = AmberSurfaceVariantDark,
    onSurfaceVariant = AmberOnSurfaceVariantDark,
    outline = AmberOutlineDark,
    outlineVariant = AmberOutlineVariantDark,
    surfaceContainerLowest = AmberSurfaceContainerLowestDark,
    surfaceContainerLow = AmberSurfaceContainerLowDark,
    surfaceContainer = AmberSurfaceContainerDark,
    surfaceContainerHigh = AmberSurfaceContainerHighDark,
    surfaceContainerHighest = AmberSurfaceContainerHighestDark,
)

private fun lightSchemeFor(palette: AppColorPalette): ColorScheme = when (palette) {
    AppColorPalette.CYAN_NIGHT -> CyanNightLightColorScheme
    AppColorPalette.CORAL_PEACH -> CoralPeachLightColorScheme
    AppColorPalette.EMERALD_MINT -> EmeraldMintLightColorScheme
    AppColorPalette.INDIGO_LAVENDER -> IndigoLavenderLightColorScheme
    AppColorPalette.AMBER_SLATE -> AmberSlateLightColorScheme
}

private fun darkSchemeFor(palette: AppColorPalette): ColorScheme = when (palette) {
    AppColorPalette.CYAN_NIGHT -> CyanNightDarkColorScheme
    AppColorPalette.CORAL_PEACH -> CoralPeachDarkColorScheme
    AppColorPalette.EMERALD_MINT -> EmeraldMintDarkColorScheme
    AppColorPalette.INDIGO_LAVENDER -> IndigoLavenderDarkColorScheme
    AppColorPalette.AMBER_SLATE -> AmberSlateDarkColorScheme
}

private fun ColorScheme.toAmoledSurfaces(
    surfaceVariant: androidx.compose.ui.graphics.Color = this.surfaceVariant,
): ColorScheme = copy(
    background = BackgroundAmoled,
    surface = SurfaceAmoled,
    surfaceVariant = surfaceVariant,
    surfaceContainerLowest = SurfaceContainerLowestAmoled,
    surfaceContainerLow = SurfaceContainerLowAmoled,
    surfaceContainer = SurfaceContainerAmoled,
    surfaceContainerHigh = SurfaceContainerHighAmoled,
    surfaceContainerHighest = SurfaceContainerHighestAmoled,
    outlineVariant = OutlineVariantAmoled,
)

@Composable
fun UltimateWallpapersTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    useDynamicColor: Boolean = false,
    colorPalette: AppColorPalette = AppColorPalette.CYAN_NIGHT,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()

    val colorScheme = when (themeMode) {
        AppThemeMode.LIGHT -> {
            if (useDynamicColor) dynamicLightColorScheme(context) else lightSchemeFor(colorPalette)
        }

        AppThemeMode.DARK -> {
            if (useDynamicColor) dynamicDarkColorScheme(context) else darkSchemeFor(colorPalette)
        }

        AppThemeMode.AMOLED -> {
            if (useDynamicColor) {
                dynamicDarkColorScheme(context).toAmoledSurfaces()
            } else {
                darkSchemeFor(colorPalette).toAmoledSurfaces(surfaceVariant = SurfaceVariantAmoled)
            }
        }

        AppThemeMode.SYSTEM -> when {
            useDynamicColor && systemDark -> dynamicDarkColorScheme(context)
            useDynamicColor -> dynamicLightColorScheme(context)
            systemDark -> darkSchemeFor(colorPalette)
            else -> lightSchemeFor(colorPalette)
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content,
    )
}
