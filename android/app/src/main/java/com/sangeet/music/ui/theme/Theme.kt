package com.sangeet.music.ui.theme

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppThemeMode { SYSTEM, LIGHT, DARK }

object ThemeManager {
    private const val PREFS_NAME = "sangeet_theme"
    private const val KEY_THEME_MODE = "app_theme_mode"
    private const val KEY_ACCENT = "app_accent_palette"

    private val _themeMode = MutableStateFlow(AppThemeMode.SYSTEM)
    val themeMode = _themeMode.asStateFlow()

    private val _accent = MutableStateFlow(DefaultAccentPalette)
    val accent = _accent.asStateFlow()

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val modeStr = prefs.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.name)
        _themeMode.value = try {
            AppThemeMode.valueOf(modeStr ?: AppThemeMode.SYSTEM.name)
        } catch (_: Exception) {
            AppThemeMode.SYSTEM
        }
        _accent.value = accentPaletteFor(prefs.getString(KEY_ACCENT, DefaultAccentPalette.id))
    }

    fun setThemeMode(context: Context, mode: AppThemeMode) {
        _themeMode.value = mode
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    fun setAccent(context: Context, palette: AccentPalette) {
        _accent.value = palette
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_ACCENT, palette.id).apply()
    }

    fun resolveIsDark(context: Context): Boolean {
        return when (_themeMode.value) {
            AppThemeMode.DARK -> true
            AppThemeMode.LIGHT -> false
            AppThemeMode.SYSTEM -> (context.resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
        }
    }
}

data class SangeetColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val surfaceElevated: Color,
    val separator: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val glassSurface: Color,
    val glassBorder: Color,
    val navBarBackground: Color,
    val primaryAccent: Color,
    val accentFill: Color,
    val accentGradient: List<Color>
)

val DarkSangeetColors = SangeetColors(
    isDark = true,
    background = Color(0xFF070A12),
    surface = Color(0xFF101623),
    surfaceVariant = Color(0xFF18202F),
    surfaceElevated = Color(0xFF222B3D),
    separator = Color(0xFF242D3E),
    textPrimary = Color(0xFFF4F6FB),
    textSecondary = Color(0xFF9CA7BD),
    textTertiary = Color(0xFF6B768E),
    glassSurface = Color(0xD9101623),
    glassBorder = Color(0x2EFFFFFF),
    navBarBackground = Color(0xE6121826),
    primaryAccent = RoseAccent.darkAccent,
    accentFill = RoseAccent.fill,
    accentGradient = RoseAccent.gradient
)

val LightSangeetColors = SangeetColors(
    isDark = false,
    background = Color(0xFFF4F6FB),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFEBF0F8),
    surfaceElevated = Color(0xFFDFE6F2),
    separator = Color(0xFFE0E6F0),
    textPrimary = Color(0xFF0B1220),
    textSecondary = Color(0xFF4C566B),
    textTertiary = Color(0xFF7D8799),
    glassSurface = Color(0xD9FFFFFF),
    glassBorder = Color(0x1F0B1830),
    navBarBackground = Color(0xE6FFFFFF),
    primaryAccent = RoseAccent.lightAccent,
    accentFill = RoseAccent.fill,
    accentGradient = RoseAccent.gradient
)

val LocalSangeetColors = staticCompositionLocalOf { DarkSangeetColors }

private val SangeetDarkColorScheme = darkColorScheme(
    primary = RoseAccent.darkAccent,
    onPrimary = Color(0xFF180A10),
    primaryContainer = Color(0xFF3A1020),
    onPrimaryContainer = Color(0xFFFFD9E2),
    secondary = Color(0xFFFFB3C6),
    onSecondary = Color(0xFF2A0712),
    background = Color(0xFF070A12),
    onBackground = Color(0xFFF4F6FB),
    surface = Color(0xFF101623),
    onSurface = Color(0xFFF4F6FB),
    surfaceVariant = Color(0xFF18202F),
    onSurfaceVariant = Color(0xFF9CA7BD),
    outline = Color(0xFF2A3448),
    error = Color(0xFFFF6B6B)
)

private val SangeetLightColorScheme = lightColorScheme(
    primary = RoseAccent.lightAccent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDCE5),
    onPrimaryContainer = Color(0xFF4A0A1E),
    secondary = Color(0xFFBE123C),
    onSecondary = Color.White,
    background = Color(0xFFF4F6FB),
    onBackground = Color(0xFF0B1220),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0B1220),
    surfaceVariant = Color(0xFFEBF0F8),
    onSurfaceVariant = Color(0xFF4C566B),
    outline = Color(0xFFE0E6F0),
    error = Color(0xFFD93B3B)
)

@Composable
fun SangeetTheme(content: @Composable () -> Unit) {
    val themeMode by ThemeManager.themeMode.collectAsState()
    val accent by ThemeManager.accent.collectAsState()
    val isSystemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemDark
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    val base = if (isDark) DarkSangeetColors else LightSangeetColors
    val colors = base.copy(
        primaryAccent = if (isDark) accent.darkAccent else accent.lightAccent,
        accentFill = accent.fill,
        accentGradient = accent.gradient
    )

    val materialScheme = remember(isDark, accent) {
        val template = if (isDark) SangeetDarkColorScheme else SangeetLightColorScheme
        template.copy(
            primary = colors.primaryAccent,
            onPrimary = if (isDark) colors.background else Color.White,
            primaryContainer = lerp(colors.surface, accent.fill, if (isDark) 0.34f else 0.16f),
            onPrimaryContainer = if (isDark) accent.gradient.last() else accent.lightAccent,
            secondary = if (isDark) accent.gradient.last() else accent.fill,
            onSecondary = if (isDark) colors.background else Color.White
        )
    }

    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !isDark
            isAppearanceLightNavigationBars = !isDark
        }
    }

    CompositionLocalProvider(LocalSangeetColors provides colors) {
        MaterialTheme(
            colorScheme = materialScheme,
            content = content
        )
    }
}
