package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Primary Emerald Ledger Palette
val EmeraldPrimaryLight = Color(0xFF0B5D45)
val EmeraldOnPrimaryLight = Color(0xFFFFFFFF)
val EmeraldPrimaryContainerLight = Color(0xFFD2F4E6)
val EmeraldOnPrimaryContainerLight = Color(0xFF042C20)

val SlateSecondaryLight = Color(0xFF2D4059)
val SlateOnSecondaryLight = Color(0xFFFFFFFF)
val SlateSecondaryContainerLight = Color(0xFFDCE7F5)
val SlateOnSecondaryContainerLight = Color(0xFF132236)

val AmberTertiaryLight = Color(0xFFB45309)
val AmberOnTertiaryLight = Color(0xFFFFFFFF)
val AmberTertiaryContainerLight = Color(0xFFFEF3C7)
val AmberOnTertiaryContainerLight = Color(0xFF451A03)

val ErrorLight = Color(0xFFBA1A1A)
val OnErrorLight = Color(0xFFFFFFFF)
val ErrorContainerLight = Color(0xFFFFDAD6)
val OnErrorContainerLight = Color(0xFF410002)

val IvoryBackgroundLight = Color(0xFFF6F7F4)
val IvorySurfaceLight = Color(0xFFF6F7F4)
val IvoryOnSurfaceLight = Color(0xFF121A16)
val IvorySurfaceVariantLight = Color(0xFFE7ECE8)
val IvoryOnSurfaceVariantLight = Color(0xFF4C5B54)
val IvoryOutlineLight = Color(0xFFCDD6D1)
val IvoryOutlineVariantLight = Color(0xFFE1E6E2)
val IvorySurfaceContainerLowestLight = Color(0xFFFFFFFF)
val IvorySurfaceContainerLowLight = Color(0xFFF0F3EE)
val IvorySurfaceContainerLight = Color(0xFFE9EEEA)
val IvorySurfaceContainerHighLight = Color(0xFFE2E8E3)

// Dark Obsidian Emerald Palette
val EmeraldPrimaryDark = Color(0xFF4FD1A5)
val EmeraldOnPrimaryDark = Color(0xFF003828)
val EmeraldPrimaryContainerDark = Color(0xFF094B37)
val EmeraldOnPrimaryContainerDark = Color(0xFFB6F3DC)

val SlateSecondaryDark = Color(0xFFAEC6E8)
val SlateOnSecondaryDark = Color(0xFF172C46)
val SlateSecondaryContainerDark = Color(0xFF283E58)
val SlateOnSecondaryContainerDark = Color(0xFFDCE7F5)

val AmberTertiaryDark = Color(0xFFFBBF24)
val AmberOnTertiaryDark = Color(0xFF451A03)
val AmberTertiaryContainerDark = Color(0xFF5C2D09)
val AmberOnTertiaryContainerDark = Color(0xFFFEF3C7)

val ErrorDark = Color(0xFFFFB4AB)
val OnErrorDark = Color(0xFF690005)
val ErrorContainerDark = Color(0xFF93000A)
val OnErrorContainerDark = Color(0xFFFFDAD6)

val ObsidianBackgroundDark = Color(0xFF0E1411)
val ObsidianSurfaceDark = Color(0xFF0E1411)
val ObsidianOnSurfaceDark = Color(0xFFE6ECE8)
val ObsidianSurfaceVariantDark = Color(0xFF232E29)
val ObsidianOnSurfaceVariantDark = Color(0xFFA7B7B0)
val ObsidianOutlineDark = Color(0xFF3A4942)
val ObsidianOutlineVariantDark = Color(0xFF27332E)
val ObsidianSurfaceContainerLowestDark = Color(0xFF141C18)
val ObsidianSurfaceContainerLowDark = Color(0xFF17201C)
val ObsidianSurfaceContainerDark = Color(0xFF1C2621)
val ObsidianSurfaceContainerHighDark = Color(0xFF232F29)

/**
 * Semantic financial tokens supplementing Material 3 ColorScheme so UI components
 * never hardcode hex values.
 */
@Immutable
data class LedgerExtendedColors(
    val heroGradientStart: Color,
    val heroGradientMid: Color,
    val heroGradientEnd: Color,
    val heroOnSurface: Color,
    val heroOnSurfaceMuted: Color,
    val heroChipBackground: Color,
    val heroGoldAccent: Color,
    val heroPaidAccent: Color,
    val heroActiveAccent: Color,
    val pendingBadgeBg: Color,
    val pendingBadgeFg: Color,
    val paidBadgeBg: Color,
    val paidBadgeFg: Color,
    val completedBadgeBg: Color,
    val completedBadgeFg: Color,
    val progressTrack: Color,
    val cardBorder: Color
)

val LightLedgerExtendedColors = LedgerExtendedColors(
    heroGradientStart = Color(0xFF073E2E),
    heroGradientMid = Color(0xFF0B5D45),
    heroGradientEnd = Color(0xFF126E51),
    heroOnSurface = Color(0xFFFFFFFF),
    heroOnSurfaceMuted = Color(0xFFC9E7DA),
    heroChipBackground = Color(0x26FFFFFF),
    heroGoldAccent = Color(0xFFF4C95D),
    heroPaidAccent = Color(0xFF6EE7B7),
    heroActiveAccent = Color(0xFFBFDBFE),
    pendingBadgeBg = Color(0xFFFEF3C7),
    pendingBadgeFg = Color(0xFF9A3412),
    paidBadgeBg = Color(0xFFD1FAE5),
    paidBadgeFg = Color(0xFF065F46),
    completedBadgeBg = Color(0xFFE0E7FF),
    completedBadgeFg = Color(0xFF1E3A8A),
    progressTrack = Color(0xFFE6ECE8),
    cardBorder = Color(0xFFE1E6E2)
)

val DarkLedgerExtendedColors = LedgerExtendedColors(
    heroGradientStart = Color(0xFF062C21),
    heroGradientMid = Color(0xFF0A4735),
    heroGradientEnd = Color(0xFF105B43),
    heroOnSurface = Color(0xFFF3FAF7),
    heroOnSurfaceMuted = Color(0xFFB3DBCB),
    heroChipBackground = Color(0x26FFFFFF),
    heroGoldAccent = Color(0xFFF4C95D),
    heroPaidAccent = Color(0xFF6EE7B7),
    heroActiveAccent = Color(0xFFBFDBFE),
    pendingBadgeBg = Color(0xFF452408),
    pendingBadgeFg = Color(0xFFFCD34D),
    paidBadgeBg = Color(0xFF063B2B),
    paidBadgeFg = Color(0xFF6EE7B7),
    completedBadgeBg = Color(0xFF1B2B4B),
    completedBadgeFg = Color(0xFFBFDBFE),
    progressTrack = Color(0xFF283630),
    cardBorder = Color(0xFF28352F)
)

val LocalLedgerColors = staticCompositionLocalOf { LightLedgerExtendedColors }
