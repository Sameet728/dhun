package com.sangeet.music.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sangeet.music.data.AppSettingsStore
import com.sangeet.music.ui.theme.AccentPalettes
import com.sangeet.music.ui.theme.AppThemeMode
import com.sangeet.music.ui.theme.LocalSangeetColors
import com.sangeet.music.ui.theme.ThemeManager

@Composable
fun SettingsAppearancePage() {
    val palette = LocalSangeetColors.current
    val context = LocalContext.current
    val themeMode by ThemeManager.themeMode.collectAsState()
    val accent by ThemeManager.accent.collectAsState()
    val glassEffects by AppSettingsStore.glassEffects.collectAsState()
    val reduceMotion by AppSettingsStore.reduceMotion.collectAsState()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp)
    ) {
        item {
            SettingsSectionTitle("THEME")
            SettingsCard {
                Text(
                    text = "Follow the system, or lock Dhun to light or dark.",
                    color = palette.textSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        Triple("System", Icons.Rounded.SettingsBrightness, AppThemeMode.SYSTEM),
                        Triple("Light", Icons.Rounded.LightMode, AppThemeMode.LIGHT),
                        Triple("Dark", Icons.Rounded.DarkMode, AppThemeMode.DARK)
                    ).forEach { (label, icon, mode) ->
                        ThemeChoice(
                            label = label,
                            icon = icon,
                            isSelected = themeMode == mode,
                            modifier = Modifier.weight(1f),
                            onClick = { ThemeManager.setThemeMode(context, mode) }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }

        item {
            SettingsSectionTitle("APP COLOUR")
            SettingsCard {
                Text(
                    text = "Rose is Dhun's original red-pink. Pick a colour and it carries through the whole app.",
                    color = palette.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AccentPalettes.forEach { option ->
                        AccentSwatch(
                            accent = option,
                            isSelected = option.id == accent.id,
                            modifier = Modifier.weight(1f),
                            onClick = { ThemeManager.setAccent(context, option) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Saved on this device. The app icon keeps the original red-pink brand.",
                    color = palette.textTertiary,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
        }

        item {
            SettingsSectionTitle("EFFECTS")
            SettingsCard(contentPadding = PaddingValues(vertical = 2.dp)) {
                SettingsSwitchRow(
                    title = "Liquid glass effects",
                    subtitle = "Translucent surfaces and edge light. Turn off for solid cards and a lighter redraw.",
                    checked = glassEffects,
                    onCheckedChange = { AppSettingsStore.setGlassEffects(it) }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 16.dp),
                    thickness = 0.5.dp,
                    color = palette.separator
                )
                SettingsSwitchRow(
                    title = "Reduce motion",
                    subtitle = "Freezes decorative motion and shortens transitions.",
                    checked = reduceMotion,
                    onCheckedChange = { AppSettingsStore.setReduceMotion(it) }
                )
            }
            Spacer(modifier = Modifier.height(30.dp))
        }
    }
}
