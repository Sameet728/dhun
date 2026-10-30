package com.sangeet.music.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// ── Dhun accents ─────────────────────────────────────────────────────────────
// Rose restores the original red-pink identity and stays the default. Every
// palette carries a readable tint for each theme plus a three-stop gradient.
data class AccentPalette(
    val id: String,
    val label: String,
    val fill: Color,
    val lightAccent: Color,
    val darkAccent: Color,
    val gradient: List<Color>
)

val RoseAccent = AccentPalette(
    id = "rose",
    label = "Rose",
    fill = Color(0xFFD91E4E),
    lightAccent = Color(0xFFC2184A),
    darkAccent = Color(0xFFFF9DB2),
    gradient = listOf(Color(0xFFC2184A), Color(0xFFEC2D5B), Color(0xFFFF8FA6))
)

val OceanAccent = AccentPalette(
    id = "ocean",
    label = "Ocean",
    fill = Color(0xFF2563EB),
    lightAccent = Color(0xFF1D4ED8),
    darkAccent = Color(0xFF93C5FD),
    gradient = listOf(Color(0xFF1D4ED8), Color(0xFF3B82F6), Color(0xFF7DD3FC))
)

val VioletAccent = AccentPalette(
    id = "violet",
    label = "Violet",
    fill = Color(0xFF7C3AED),
    lightAccent = Color(0xFF6D28D9),
    darkAccent = Color(0xFFC4B5FD),
    gradient = listOf(Color(0xFF6D28D9), Color(0xFF8B5CF6), Color(0xFFDDD6FE))
)

val EmeraldAccent = AccentPalette(
    id = "emerald",
    label = "Emerald",
    fill = Color(0xFF059669),
    lightAccent = Color(0xFF047857),
    darkAccent = Color(0xFF6EE7B7),
    gradient = listOf(Color(0xFF047857), Color(0xFF10B981), Color(0xFFA7F3D0))
)

val AmberAccent = AccentPalette(
    id = "amber",
    label = "Amber",
    fill = Color(0xFFB45309),
    lightAccent = Color(0xFFB45309),
    darkAccent = Color(0xFFFCD34D),
    gradient = listOf(Color(0xFFB45309), Color(0xFFD97706), Color(0xFFFCD34D))
)

val AccentPalettes = listOf(RoseAccent, OceanAccent, VioletAccent, EmeraldAccent, AmberAccent)
val DefaultAccentPalette = RoseAccent

fun accentPaletteFor(id: String?): AccentPalette =
    AccentPalettes.firstOrNull { it.id == id } ?: DefaultAccentPalette

// ── Static Fallbacks ─────────────────────────────────────────────────────────
val DarkBackground   = Color(0xFF070A12)
val GlassUltraThin   = Color(0x0AFFFFFF)
val GlassThin        = Color(0x14FFFFFF)
val GlassMedium      = Color(0x40FFFFFF)
val GlassBorderSubtle = Color(0x1AFFFFFF)
val GlassBorderBright = Color(0x50FFFFFF)
val GlassBorderTop   = Color(0x66FFFFFF)

// ── Dynamic Theme Colors (Auto-adapts to Light & Dark Theme) ─────────────────
val AMBackground: Color
    @Composable get() = LocalSangeetColors.current.background

val AMSurface: Color
    @Composable get() = LocalSangeetColors.current.surface

val AMSurface2: Color
    @Composable get() = LocalSangeetColors.current.surfaceVariant

val AMSurface3: Color
    @Composable get() = LocalSangeetColors.current.surfaceElevated

val AMSeparator: Color
    @Composable get() = LocalSangeetColors.current.separator

val AMSeparatorLight: Color
    @Composable get() = LocalSangeetColors.current.separator.copy(alpha = 0.6f)

val TextPrimary: Color
    @Composable get() = LocalSangeetColors.current.textPrimary

val TextSecondary: Color
    @Composable get() = LocalSangeetColors.current.textSecondary

val TextTertiary: Color
    @Composable get() = LocalSangeetColors.current.textTertiary

val TextMuted: Color
    @Composable get() = LocalSangeetColors.current.textTertiary

val AMAccent: Color
    @Composable get() = LocalSangeetColors.current.primaryAccent

val TextAccent: Color
    @Composable get() = AMAccent

// Solid brand fill that carries white glyphs (selected pills, play buttons).
val AMAccentFill: Color
    @Composable get() = LocalSangeetColors.current.accentFill

// Three-stop brand gradient for hero surfaces, scrubbers and controls.
val AMAccentGradient: List<Color>
    @Composable get() = LocalSangeetColors.current.accentGradient

val GlassSurface: Color
    @Composable get() = LocalSangeetColors.current.glassSurface

val GlassSurfaceLight: Color
    @Composable get() = LocalSangeetColors.current.glassSurface.copy(alpha = 0.5f)

val GlassBorder: Color
    @Composable get() = LocalSangeetColors.current.glassBorder
