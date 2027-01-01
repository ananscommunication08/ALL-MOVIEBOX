package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Brand, subject, and Claymorphism pastel/coral palette tokens mirroring Flutter's ClayPalette.
 */
object ClayPalette {
    val MovieBoxRed = Color(0xFFE50914)
    val MovieBoxRedLight = Color(0xFFFF4D58)
    val MovieBoxRedDark = Color(0xFF9E040D)

    val Gold = Color(0xFFF59E0B)
    val Purple = Color(0xFF7C3AED)
    val Cyan = Color(0xFF06B6D4)
    val Emerald = Color(0xFF10B981)
    val Blue = Color(0xFF3B82F6)
    val Amber = Color(0xFFF59E0B)
    val Rose = Color(0xFFFF4757)

    // Brand Obsidian + Emerald Mint Theme Tokens (matching redesigned MovieBox UI)
    val BrandEmerald = Color(0xFF20E0A0)
    val BrandEmeraldLight = Color(0xFF5AF0BE)
    val BrandEmeraldDark = Color(0xFF0E9F72)
    val BrandCyan = Color(0xFF22C3E8)
    val BrandCardFooter = Color(0xFF1E1F23)
    val BrandChipActive = Color(0xFF282C35)

    // Claymorphism Player Coral Pink & Pastel Lavender Tokens
    val CoralPinkLight = Color(0xFFFFB4C6)
    val CoralPink = Color(0xFFFF88A7)
    val CoralPinkDark = Color(0xFFE86086)
    val PlayerPlum = Color(0xFF2B2152)
    val PlayerLavender = Color(0xFFEDE9FC)
    val PlayerLavenderDeep = Color(0xFFDDD7F6)
    val PlayerTileWhite = Color(0xFFF8F7FE)

    // Authentic Pastel Clay Pill Tokens
    val PastelPink = Color(0xFFFF9FB6)
    val PastelBlue = Color(0xFF96C8FF)
    val PastelYellow = Color(0xFFFEDB7F)
    val PastelMint = Color(0xFF90E8C0)
}

@Immutable
data class ClayColors(
    val isDark: Boolean,
    val canvas: Color,
    val canvasDeep: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val surfaceBright: Color,
    val highlightShadow: Color,
    val deepShadow: Color,
    val specularBorder: Color,
    val insetBorder: Color,
    val insetHighlight: Color,
    val insetShadow: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val badgeFill: Color,
    val badgeText: Color
) {
    companion object {
        val Light = ClayColors(
            isDark = false,
            canvas = Color(0xFFEFEAFF),
            canvasDeep = Color(0xFFE2DAF8),
            surface = Color(0xFFF6F3FF),
            surfaceElevated = Color(0xFFFAF8FF),
            surfaceBright = Color(0xFFFFFFFF),
            highlightShadow = Color(0xF5FFFFFF),
            deepShadow = Color(0x479B8CC2),
            specularBorder = Color(0xD9FFFFFF),
            insetBorder = Color(0x2E9B8CC2),
            insetHighlight = Color(0xE0FFFFFF),
            insetShadow = Color(0x3D9B8CC2),
            textPrimary = Color(0xFF2B2152),
            textSecondary = Color(0xFF564B7A),
            textMuted = Color(0xFF887EAC),
            badgeFill = Color(0xF0FFFFFF),
            badgeText = Color(0xFF2B2152)
        )

        val Dark = ClayColors(
            isDark = true,
            canvas = Color(0xFF0C0E12),
            canvasDeep = Color(0xFF07080B),
            surface = Color(0xFF15181E),
            surfaceElevated = Color(0xFF1C1F26),
            surfaceBright = Color(0xFF282C35),
            highlightShadow = Color(0x33353A47),
            deepShadow = Color(0xE6040507),
            specularBorder = Color(0x18FFFFFF),
            insetBorder = Color(0x14FFFFFF),
            insetHighlight = Color(0x1F353A47),
            insetShadow = Color(0x99000000),
            textPrimary = Color(0xFFFFFFFF),
            textSecondary = Color(0xFFB0B5BE),
            textMuted = Color(0xFF737882),
            badgeFill = Color(0xB3000000),
            badgeText = Color(0xFFFFFFFF)
        )
    }
}

// Legacy semantic aliases retained for compatibility across player/dialog helpers
val MovieBoxRed = ClayPalette.MovieBoxRed
val MovieBoxRedGlow = Color(0x66E50914)
val MovieBoxGold = ClayPalette.Gold
val MovieBoxPurple = ClayPalette.Purple
val MovieBoxCyan = ClayPalette.Cyan

val DarkBackground = ClayColors.Dark.canvas
val DarkSurface = ClayColors.Dark.surface
val DarkSurfaceVariant = ClayColors.Dark.surfaceElevated
val DarkSurfaceBorder = ClayColors.Dark.specularBorder

val TextPrimary = ClayColors.Dark.textPrimary
val TextSecondary = ClayColors.Dark.textSecondary
val TextMuted = ClayColors.Dark.textMuted

val RatingStarColor = Color(0xFFFFC107)
val BadgeBackground = Color(0x33E50914)
val BadgeBorder = Color(0x66E50914)
val GlassSurface = Color(0xCC212336)
