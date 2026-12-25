// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.ultimatewallpapers.ui.theme

import androidx.compose.ui.graphics.Color
import io.github.ultimatewallpapers.data.model.AppColorPalette

data class PalettePreviewColors(
    val primary: Color,
    val secondary: Color,
)

fun previewColorsFor(palette: AppColorPalette): PalettePreviewColors = when (palette) {
    AppColorPalette.CYAN_NIGHT -> PalettePreviewColors(
        primary = PrimaryLight,
        secondary = PrimaryDark,
    )

    AppColorPalette.CORAL_PEACH -> PalettePreviewColors(
        primary = CoralPrimaryLight,
        secondary = CoralPrimaryDark,
    )

    AppColorPalette.EMERALD_MINT -> PalettePreviewColors(
        primary = EmeraldPrimaryLight,
        secondary = EmeraldPrimaryDark,
    )

    AppColorPalette.INDIGO_LAVENDER -> PalettePreviewColors(
        primary = IndigoPrimaryLight,
        secondary = IndigoTertiaryDark,
    )

    AppColorPalette.AMBER_SLATE -> PalettePreviewColors(
        primary = AmberPrimaryLight,
        secondary = AmberSecondaryLight,
    )
}

// =============================================================================
// 1. CYAN_NIGHT (default — strictly preserved)
// =============================================================================

// Light palette (cyan / slate)
val PrimaryLight = Color(0xFF005A78)
val OnPrimaryLight = Color(0xFFFFFFFF)
val PrimaryContainerLight = Color(0xFFC5E7FF)
val OnPrimaryContainerLight = Color(0xFF001E2B)

val SecondaryLight = Color(0xFF4D616C)
val OnSecondaryLight = Color(0xFFFFFFFF)
val SecondaryContainerLight = Color(0xFFD0E6F3)
val OnSecondaryContainerLight = Color(0xFF091E28)

val TertiaryLight = Color(0xFF5D5B7D)
val OnTertiaryLight = Color(0xFFFFFFFF)
val TertiaryContainerLight = Color(0xFFE3DFFF)
val OnTertiaryContainerLight = Color(0xFF191836)

val BackgroundLight = Color(0xFFF6FAFE)
val OnBackgroundLight = Color(0xFF171C20)
val SurfaceLight = Color(0xFFF6FAFE)
val OnSurfaceLight = Color(0xFF171C20)
val SurfaceVariantLight = Color(0xFFDCE4EA)
val OnSurfaceVariantLight = Color(0xFF40484D)
val OutlineLight = Color(0xFF70787E)
val OutlineVariantLight = Color(0xFFC0C8CE)

val SurfaceContainerLowestLight = Color(0xFFFFFFFF)
val SurfaceContainerLowLight = Color(0xFFF0F4F8)
val SurfaceContainerLight = Color(0xFFEAEFF3)
val SurfaceContainerHighLight = Color(0xFFE4E9ED)
val SurfaceContainerHighestLight = Color(0xFFDFE3E7)

// Dark palette (cyan / slate)
val PrimaryDark = Color(0xFF82D1F7)
val OnPrimaryDark = Color(0xFF003547)
val PrimaryContainerDark = Color(0xFF004D66)
val OnPrimaryContainerDark = Color(0xFFC5E7FF)

val SecondaryDark = Color(0xFFB5CAD6)
val OnSecondaryDark = Color(0xFF1F333D)
val SecondaryContainerDark = Color(0xFF364954)
val OnSecondaryContainerDark = Color(0xFFD0E6F3)

val TertiaryDark = Color(0xFFC6C2EA)
val OnTertiaryDark = Color(0xFF2E2D4C)
val TertiaryContainerDark = Color(0xFF454364)
val OnTertiaryContainerDark = Color(0xFFE3DFFF)

val BackgroundDark = Color(0xFF0F1417)
val OnBackgroundDark = Color(0xFFDFE3E7)
val SurfaceDark = Color(0xFF0F1417)
val OnSurfaceDark = Color(0xFFDFE3E7)
val SurfaceVariantDark = Color(0xFF40484D)
val OnSurfaceVariantDark = Color(0xFFC0C8CE)
val OutlineDark = Color(0xFF8A9298)
val OutlineVariantDark = Color(0xFF40484D)

val SurfaceContainerLowestDark = Color(0xFF0A0F12)
val SurfaceContainerLowDark = Color(0xFF171C20)
val SurfaceContainerDark = Color(0xFF1B2024)
val SurfaceContainerHighDark = Color(0xFF262B2F)
val SurfaceContainerHighestDark = Color(0xFF30353A)

// =============================================================================
// 2. CORAL_PEACH (Corail & Pêche)
// =============================================================================

val CoralPrimaryLight = Color(0xFF9C4133)
val CoralOnPrimaryLight = Color(0xFFFFFFFF)
val CoralPrimaryContainerLight = Color(0xFFFFDAD4)
val CoralOnPrimaryContainerLight = Color(0xFF410E07)

val CoralSecondaryLight = Color(0xFF775751)
val CoralOnSecondaryLight = Color(0xFFFFFFFF)
val CoralSecondaryContainerLight = Color(0xFFFFE0D2)
val CoralOnSecondaryContainerLight = Color(0xFF2C1511)

val CoralTertiaryLight = Color(0xFF725B2E)
val CoralOnTertiaryLight = Color(0xFFFFFFFF)
val CoralTertiaryContainerLight = Color(0xFFFEDFA6)
val CoralOnTertiaryContainerLight = Color(0xFF261900)

val CoralBackgroundLight = Color(0xFFFFF8F6)
val CoralOnBackgroundLight = Color(0xFF231918)
val CoralSurfaceLight = Color(0xFFFFF8F6)
val CoralOnSurfaceLight = Color(0xFF231918)
val CoralSurfaceVariantLight = Color(0xFFF5DDD9)
val CoralOnSurfaceVariantLight = Color(0xFF534341)
val CoralOutlineLight = Color(0xFF857370)
val CoralOutlineVariantLight = Color(0xFFD8C2BE)

val CoralSurfaceContainerLowestLight = Color(0xFFFFFFFF)
val CoralSurfaceContainerLowLight = Color(0xFFFFF0EE)
val CoralSurfaceContainerLight = Color(0xFFFCEAE6)
val CoralSurfaceContainerHighLight = Color(0xFFF6E4E0)
val CoralSurfaceContainerHighestLight = Color(0xFFF0DEDB)

val CoralPrimaryDark = Color(0xFFFFB4A7)
val CoralOnPrimaryDark = Color(0xFF5F150B)
val CoralPrimaryContainerDark = Color(0xFF7D2A1E)
val CoralOnPrimaryContainerDark = Color(0xFFFFDAD4)

val CoralSecondaryDark = Color(0xFFE7BDB5)
val CoralOnSecondaryDark = Color(0xFF442925)
val CoralSecondaryContainerDark = Color(0xFF5D3F3A)
val CoralOnSecondaryContainerDark = Color(0xFFFFE0D2)

val CoralTertiaryDark = Color(0xFFE0C38C)
val CoralOnTertiaryDark = Color(0xFF3F2D04)
val CoralTertiaryContainerDark = Color(0xFF584419)
val CoralOnTertiaryContainerDark = Color(0xFFFEDFA6)

val CoralBackgroundDark = Color(0xFF1A1110)
val CoralOnBackgroundDark = Color(0xFFF0DEDB)
val CoralSurfaceDark = Color(0xFF1A1110)
val CoralOnSurfaceDark = Color(0xFFF0DEDB)
val CoralSurfaceVariantDark = Color(0xFF534341)
val CoralOnSurfaceVariantDark = Color(0xFFD8C2BE)
val CoralOutlineDark = Color(0xFFA08C89)
val CoralOutlineVariantDark = Color(0xFF534341)

val CoralSurfaceContainerLowestDark = Color(0xFF140C0B)
val CoralSurfaceContainerLowDark = Color(0xFF231918)
val CoralSurfaceContainerDark = Color(0xFF271D1C)
val CoralSurfaceContainerHighDark = Color(0xFF322826)
val CoralSurfaceContainerHighestDark = Color(0xFF3D3230)

// =============================================================================
// 3. EMERALD_MINT (Émeraude & Menthe)
// =============================================================================

val EmeraldPrimaryLight = Color(0xFF006B58)
val EmeraldOnPrimaryLight = Color(0xFFFFFFFF)
val EmeraldPrimaryContainerLight = Color(0xFF9BF2DC)
val EmeraldOnPrimaryContainerLight = Color(0xFF002019)

val EmeraldSecondaryLight = Color(0xFF4A635C)
val EmeraldOnSecondaryLight = Color(0xFFFFFFFF)
val EmeraldSecondaryContainerLight = Color(0xFFCDE8DF)
val EmeraldOnSecondaryContainerLight = Color(0xFF07201A)

val EmeraldTertiaryLight = Color(0xFF416277)
val EmeraldOnTertiaryLight = Color(0xFFFFFFFF)
val EmeraldTertiaryContainerLight = Color(0xFFC5E7FF)
val EmeraldOnTertiaryContainerLight = Color(0xFF001E2D)

val EmeraldBackgroundLight = Color(0xFFF5FBF7)
val EmeraldOnBackgroundLight = Color(0xFF171D1B)
val EmeraldSurfaceLight = Color(0xFFF5FBF7)
val EmeraldOnSurfaceLight = Color(0xFF171D1B)
val EmeraldSurfaceVariantLight = Color(0xFFDBE5E0)
val EmeraldOnSurfaceVariantLight = Color(0xFF3F4945)
val EmeraldOutlineLight = Color(0xFF6F7975)
val EmeraldOutlineVariantLight = Color(0xFFBFC9C4)

val EmeraldSurfaceContainerLowestLight = Color(0xFFFFFFFF)
val EmeraldSurfaceContainerLowLight = Color(0xFFEFF5F1)
val EmeraldSurfaceContainerLight = Color(0xFFE9EFEA)
val EmeraldSurfaceContainerHighLight = Color(0xFFE3EAE5)
val EmeraldSurfaceContainerHighestLight = Color(0xFFDEE4E0)

val EmeraldPrimaryDark = Color(0xFF7FD5C0)
val EmeraldOnPrimaryDark = Color(0xFF00382D)
val EmeraldPrimaryContainerDark = Color(0xFF005142)
val EmeraldOnPrimaryContainerDark = Color(0xFF9BF2DC)

val EmeraldSecondaryDark = Color(0xFFB1CCC3)
val EmeraldOnSecondaryDark = Color(0xFF1D352E)
val EmeraldSecondaryContainerDark = Color(0xFF334B44)
val EmeraldOnSecondaryContainerDark = Color(0xFFCDE8DF)

val EmeraldTertiaryDark = Color(0xFFA9CBE3)
val EmeraldOnTertiaryDark = Color(0xFF0E3447)
val EmeraldTertiaryContainerDark = Color(0xFF294A5E)
val EmeraldOnTertiaryContainerDark = Color(0xFFC5E7FF)

val EmeraldBackgroundDark = Color(0xFF0E1513)
val EmeraldOnBackgroundDark = Color(0xFFDEE4E0)
val EmeraldSurfaceDark = Color(0xFF0E1513)
val EmeraldOnSurfaceDark = Color(0xFFDEE4E0)
val EmeraldSurfaceVariantDark = Color(0xFF3F4945)
val EmeraldOnSurfaceVariantDark = Color(0xFFBFC9C4)
val EmeraldOutlineDark = Color(0xFF89938F)
val EmeraldOutlineVariantDark = Color(0xFF3F4945)

val EmeraldSurfaceContainerLowestDark = Color(0xFF090F0E)
val EmeraldSurfaceContainerLowDark = Color(0xFF171D1B)
val EmeraldSurfaceContainerDark = Color(0xFF1B211F)
val EmeraldSurfaceContainerHighDark = Color(0xFF252B29)
val EmeraldSurfaceContainerHighestDark = Color(0xFF303634)

// =============================================================================
// 4. INDIGO_LAVENDER (Indigo & Lavande)
// =============================================================================

val IndigoPrimaryLight = Color(0xFF4557B6)
val IndigoOnPrimaryLight = Color(0xFFFFFFFF)
val IndigoPrimaryContainerLight = Color(0xFFDFE1FF)
val IndigoOnPrimaryContainerLight = Color(0xFF00105C)

val IndigoSecondaryLight = Color(0xFF5B5D72)
val IndigoOnSecondaryLight = Color(0xFFFFFFFF)
val IndigoSecondaryContainerLight = Color(0xFFE0E0F9)
val IndigoOnSecondaryContainerLight = Color(0xFF181A2C)

val IndigoTertiaryLight = Color(0xFF765470)
val IndigoOnTertiaryLight = Color(0xFFFFFFFF)
val IndigoTertiaryContainerLight = Color(0xFFFFD7F6)
val IndigoOnTertiaryContainerLight = Color(0xFF2D122A)

val IndigoBackgroundLight = Color(0xFFFBF8FF)
val IndigoOnBackgroundLight = Color(0xFF1B1B21)
val IndigoSurfaceLight = Color(0xFFFBF8FF)
val IndigoOnSurfaceLight = Color(0xFF1B1B21)
val IndigoSurfaceVariantLight = Color(0xFFE3E1EC)
val IndigoOnSurfaceVariantLight = Color(0xFF46464F)
val IndigoOutlineLight = Color(0xFF777680)
val IndigoOutlineVariantLight = Color(0xFFC7C5D0)

val IndigoSurfaceContainerLowestLight = Color(0xFFFFFFFF)
val IndigoSurfaceContainerLowLight = Color(0xFFF4F2FA)
val IndigoSurfaceContainerLight = Color(0xFFEFEDF5)
val IndigoSurfaceContainerHighLight = Color(0xFFE9E7EF)
val IndigoSurfaceContainerHighestLight = Color(0xFFE3E1E9)

val IndigoPrimaryDark = Color(0xFFBCC3FF)
val IndigoOnPrimaryDark = Color(0xFF112485)
val IndigoPrimaryContainerDark = Color(0xFF2C3E9C)
val IndigoOnPrimaryContainerDark = Color(0xFFDFE1FF)

val IndigoSecondaryDark = Color(0xFFC4C5DD)
val IndigoOnSecondaryDark = Color(0xFF2D2F42)
val IndigoSecondaryContainerDark = Color(0xFF434559)
val IndigoOnSecondaryContainerDark = Color(0xFFE0E0F9)

val IndigoTertiaryDark = Color(0xFFE5BADB)
val IndigoOnTertiaryDark = Color(0xFF442640)
val IndigoTertiaryContainerDark = Color(0xFF5D3C57)
val IndigoOnTertiaryContainerDark = Color(0xFFFFD7F6)

val IndigoBackgroundDark = Color(0xFF121318)
val IndigoOnBackgroundDark = Color(0xFFE3E1E9)
val IndigoSurfaceDark = Color(0xFF121318)
val IndigoOnSurfaceDark = Color(0xFFE3E1E9)
val IndigoSurfaceVariantDark = Color(0xFF46464F)
val IndigoOnSurfaceVariantDark = Color(0xFFC7C5D0)
val IndigoOutlineDark = Color(0xFF91909A)
val IndigoOutlineVariantDark = Color(0xFF46464F)

val IndigoSurfaceContainerLowestDark = Color(0xFF0D0E13)
val IndigoSurfaceContainerLowDark = Color(0xFF1B1B21)
val IndigoSurfaceContainerDark = Color(0xFF1F1F25)
val IndigoSurfaceContainerHighDark = Color(0xFF292930)
val IndigoSurfaceContainerHighestDark = Color(0xFF34343B)

// =============================================================================
// 5. AMBER_SLATE (Ambre & Ardoise)
// =============================================================================

val AmberPrimaryLight = Color(0xFF825500)
val AmberOnPrimaryLight = Color(0xFFFFFFFF)
val AmberPrimaryContainerLight = Color(0xFFFFDDB3)
val AmberOnPrimaryContainerLight = Color(0xFF291800)

val AmberSecondaryLight = Color(0xFF526070)
val AmberOnSecondaryLight = Color(0xFFFFFFFF)
val AmberSecondaryContainerLight = Color(0xFFD5E4F7)
val AmberOnSecondaryContainerLight = Color(0xFF0F1D2A)

val AmberTertiaryLight = Color(0xFF546348)
val AmberOnTertiaryLight = Color(0xFFFFFFFF)
val AmberTertiaryContainerLight = Color(0xFFD7E8C6)
val AmberOnTertiaryContainerLight = Color(0xFF121F0A)

val AmberBackgroundLight = Color(0xFFFFF8F2)
val AmberOnBackgroundLight = Color(0xFF1F1B16)
val AmberSurfaceLight = Color(0xFFFFF8F2)
val AmberOnSurfaceLight = Color(0xFF1F1B16)
val AmberSurfaceVariantLight = Color(0xFFECE1D4)
val AmberOnSurfaceVariantLight = Color(0xFF4D463D)
val AmberOutlineLight = Color(0xFF7E766C)
val AmberOutlineVariantLight = Color(0xFFD0C5B9)

val AmberSurfaceContainerLowestLight = Color(0xFFFFFFFF)
val AmberSurfaceContainerLowLight = Color(0xFFFAF2EA)
val AmberSurfaceContainerLight = Color(0xFFF4ECE4)
val AmberSurfaceContainerHighLight = Color(0xFFEEE6DE)
val AmberSurfaceContainerHighestLight = Color(0xFFE8E1D9)

val AmberPrimaryDark = Color(0xFFF8BC5C)
val AmberOnPrimaryDark = Color(0xFF452B00)
val AmberPrimaryContainerDark = Color(0xFF633F00)
val AmberOnPrimaryContainerDark = Color(0xFFFFDDB3)

val AmberSecondaryDark = Color(0xFFB9C8DA)
val AmberOnSecondaryDark = Color(0xFF243240)
val AmberSecondaryContainerDark = Color(0xFF3A4857)
val AmberOnSecondaryContainerDark = Color(0xFFD5E4F7)

val AmberTertiaryDark = Color(0xFFBBCCAB)
val AmberOnTertiaryDark = Color(0xFF27351D)
val AmberTertiaryContainerDark = Color(0xFF3D4B32)
val AmberOnTertiaryContainerDark = Color(0xFFD7E8C6)

val AmberBackgroundDark = Color(0xFF16130E)
val AmberOnBackgroundDark = Color(0xFFE8E1D9)
val AmberSurfaceDark = Color(0xFF16130E)
val AmberOnSurfaceDark = Color(0xFFE8E1D9)
val AmberSurfaceVariantDark = Color(0xFF4D463D)
val AmberOnSurfaceVariantDark = Color(0xFFD0C5B9)
val AmberOutlineDark = Color(0xFF999085)
val AmberOutlineVariantDark = Color(0xFF4D463D)

val AmberSurfaceContainerLowestDark = Color(0xFF110E0A)
val AmberSurfaceContainerLowDark = Color(0xFF1F1B16)
val AmberSurfaceContainerDark = Color(0xFF231F1A)
val AmberSurfaceContainerHighDark = Color(0xFF2D2924)
val AmberSurfaceContainerHighestDark = Color(0xFF38342E)

// =============================================================================
// Pure OLED AMOLED surface hierarchy (shared across palettes)
// =============================================================================

val BackgroundAmoled = Color.Black
val SurfaceAmoled = Color.Black
val SurfaceVariantAmoled = Color(0xFF1C212B)
val SurfaceContainerLowestAmoled = Color.Black
val SurfaceContainerLowAmoled = Color(0xFF0E1116)
val SurfaceContainerAmoled = Color(0xFF141820)
val SurfaceContainerHighAmoled = Color(0xFF1C212B)
val SurfaceContainerHighestAmoled = Color(0xFF242A36)
val OutlineVariantAmoled = Color(0xFF2B313D)
