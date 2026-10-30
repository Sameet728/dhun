package com.sangeet.music.ui.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sangeet.music.data.AppSettingsStore
import com.sangeet.music.data.AudioQuality
import com.sangeet.music.player.PlayerManager
import com.sangeet.music.recommendation.RecommendationEngine
import com.sangeet.music.ui.components.GlassFilterChip
import com.sangeet.music.ui.theme.AMAccent
import com.sangeet.music.ui.theme.LocalSangeetColors

@Composable
fun SettingsMusicPage() {
    val palette = LocalSangeetColors.current
    val selectedLangs by RecommendationEngine.selectedLanguages.collectAsState()
    val languagePreferences by RecommendationEngine.languagePreferences.collectAsState()
    val activeMood by RecommendationEngine.activeMood.collectAsState()
    val sleepTimerMinutes by PlayerManager.sleepTimerMinutes.collectAsState()
    val sleepAtTrackEnd by AppSettingsStore.sleepTimerEndsAtTrack.collectAsState()
    val quality by AppSettingsStore.audioQuality.collectAsState()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp)
    ) {
        item {
            SettingsSectionTitle("MUSIC LANGUAGES")
            SettingsCard {
                Text(
                    text = "Languages Dhun puts first. Tap a chip to add or drop it, then order them.",
                    color = palette.textSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RecommendationEngine.AVAILABLE_LANGUAGES.forEach { lang ->
                        val isSelected = selectedLangs.contains(lang)
                        GlassFilterChip(
                            text = lang,
                            selected = isSelected,
                            onClick = {
                                val newSet = selectedLangs.toMutableSet()
                                if (isSelected) {
                                    if (newSet.size > 1) newSet.remove(lang)
                                } else {
                                    newSet.add(lang)
                                }
                                RecommendationEngine.setLanguages(newSet)
                            }
                        )
                    }
                }
                val order = languagePreferences.prioritized
                if (order.size > 1) {
                    HorizontalDivider(
                        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                        thickness = 0.5.dp,
                        color = palette.separator
                    )
                    order.forEachIndexed { index, lang ->
                        LanguagePriorityRow(
                            rank = index + 1,
                            language = lang,
                            canMoveUp = index > 0,
                            canMoveDown = index < order.lastIndex,
                            onMove = { delta -> RecommendationEngine.moveLanguage(lang, delta) }
                        )
                    }
                }
                HorizontalDivider(
                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                    thickness = 0.5.dp,
                    color = palette.separator
                )
                SettingsSwitchRow(
                    title = "Strict language mode",
                    subtitle = if (languagePreferences.strict) {
                        "On — a track has to show its language, upstream or in its script, before Dhun offers it."
                    } else {
                        "Off — any track can be offered, with your languages ranked first."
                    },
                    checked = languagePreferences.strict,
                    onCheckedChange = { RecommendationEngine.setStrictLanguageMode(it) }
                )
                Text(
                    text = "ROOM TO EXPLORE",
                    color = palette.textTertiary,
                    fontSize = 12.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(top = 12.dp, bottom = 2.dp)
                )
                listOf(
                    0 to "Your languages fill the run first",
                    10 to "One track in ten from outside them",
                    20 to "One track in five from outside them",
                    30 to "Nearly a third from outside them"
                ).forEach { (percent, label) ->
                    SettingsOptionRow(
                        title = "$percent%",
                        subtitle = label,
                        selected = languagePreferences.explorationPercent == percent,
                        onClick = { RecommendationEngine.setExplorationPercent(percent) }
                    )
                }
                Text(
                    text = "A track's language comes from what the source states about it, or from the writing system its title uses. Dhun never assumes an unlabelled track is one of yours. With strict mode off, tracks outside your languages only fill the space your languages could not.",
                    color = palette.textTertiary,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
        }

        item {
            SettingsSectionTitle("HOME FEED MOOD")
            SettingsCard {
                Text(
                    text = "Now: ${RecommendationEngine.getCurrentContextMood()}",
                    color = AMAccent,
                    fontSize = 13.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RecommendationEngine.MOODS.forEach { mood ->
                        GlassFilterChip(
                            text = mood,
                            selected = activeMood == mood,
                            onClick = { RecommendationEngine.setMood(mood) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Every recommended row follows this mood. Where the source labels a track's mood, one that clashes is left out; where it labels nothing, the track is judged on the evidence it does have. Your history and favorites are shown as-is.",
                    color = palette.textTertiary,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
        }

        item {
            SettingsSectionTitle("AUDIO QUALITY")
            SettingsCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                AudioQuality.values().forEach { option ->
                    SettingsOptionRow(
                        title = option.label,
                        subtitle = option.description,
                        selected = quality == option,
                        onClick = { AppSettingsStore.setAudioQuality(option) }
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Chooses among the audio streams the source returns. It cannot add a bitrate the source does not offer, and it never transcodes.",
                    color = palette.textTertiary,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
        }

        item {
            SettingsSectionTitle("SLEEP TIMER")
            SettingsCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                listOf(
                    0 to "Off",
                    15 to "15 minutes",
                    30 to "30 minutes",
                    45 to "45 minutes",
                    60 to "1 hour"
                ).forEach { (minutes, label) ->
                    SettingsOptionRow(
                        title = label,
                        subtitle = null,
                        selected = sleepTimerMinutes == minutes,
                        onClick = { PlayerManager.setSleepTimer(minutes) }
                    )
                }
                HorizontalDivider(
                    modifier = Modifier.padding(start = 16.dp),
                    thickness = 0.5.dp,
                    color = palette.separator
                )
                SettingsSwitchRow(
                    title = "Finish current song",
                    subtitle = "When the timer expires, let the current song end before pausing.",
                    checked = sleepAtTrackEnd,
                    onCheckedChange = { AppSettingsStore.setSleepTimerEndsAtTrack(it) }
                )
                Text(
                    text = "The timer pauses playback. It is not saved across app restarts.",
                    color = palette.textTertiary,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                Spacer(modifier = Modifier.height(4.dp))
            }
            Spacer(modifier = Modifier.height(30.dp))
        }
    }
}

@Composable
private fun LanguagePriorityRow(
    rank: Int,
    language: String,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMove: (Int) -> Unit
) {
    val palette = LocalSangeetColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$rank",
            color = palette.textTertiary,
            fontSize = 12.sp,
            modifier = Modifier.width(22.dp)
        )
        Text(
            text = language,
            color = palette.textPrimary,
            fontSize = 15.sp,
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = { onMove(-1) },
            enabled = canMoveUp,
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ArrowUpward,
                contentDescription = "Move $language up",
                tint = if (canMoveUp) AMAccent else palette.textTertiary.copy(alpha = 0.4f),
                modifier = Modifier.size(18.dp)
            )
        }
        IconButton(
            onClick = { onMove(1) },
            enabled = canMoveDown,
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ArrowDownward,
                contentDescription = "Move $language down",
                tint = if (canMoveDown) AMAccent else palette.textTertiary.copy(alpha = 0.4f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
