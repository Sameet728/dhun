package com.sangeet.music.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sangeet.music.DhunLinks
import com.sangeet.music.ui.theme.AMAccent
import com.sangeet.music.ui.theme.LocalSangeetColors

@Composable
fun SettingsAboutPage() {
    val palette = LocalSangeetColors.current
    val context = LocalContext.current
    val openLink = rememberLinkOpener()
    val version = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "1.0"
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp)
    ) {
        item {
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(com.sangeet.music.R.drawable.ic_dhun_logo),
                        contentDescription = "Dhun",
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(14.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text(
                            text = "Dhun",
                            color = palette.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Version $version",
                            color = palette.textSecondary,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Your music, in motion",
                            color = AMAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }

        item {
            SettingsSectionTitle("PRIVACY")
            SettingsCard {
                Text(
                    text = "Dhun has no account and no cloud profile. Favorites, albums, downloads, play history and preferences stay on this device. Recommendations are computed on-device from your listening.",
                    color = palette.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "No analytics, advertising or crash-reporting SDKs are bundled.",
                    color = palette.textTertiary,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
        }

        item {
            SettingsSectionTitle("MUSIC & LYRICS")
            SettingsCard {
                Text(
                    text = "Dhun does not host music. Playback depends on audio streams resolved from an upstream source and may change if that source changes. Availability is not guaranteed.",
                    color = palette.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Lyrics are fetched on demand from LRCLIB, with lyrics.ovh as a plain-text fallback, then cached on this device. Synced timestamps come from LRCLIB's community catalogue; tracks without lyrics stay honestly empty.",
                    color = palette.textTertiary,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            }
            Spacer(modifier = Modifier.height(30.dp))
        }

        item {
            SettingsSectionTitle("CREDITS")
            SettingsCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                Text(
                    text = "Made by Sameet Pisal",
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                SettingsRootRow(
                    icon = Icons.Rounded.Language,
                    title = "Website",
                    summary = "sameetpisal.online",
                    onClick = { openLink(DhunLinks.WEBSITE) }
                )
                SettingsRootRow(
                    icon = Icons.Rounded.Code,
                    title = "GitHub",
                    summary = "github.com/Sameet728",
                    onClick = { openLink(DhunLinks.GITHUB) }
                )
            }
            Spacer(modifier = Modifier.height(30.dp))
        }
    }
}

@Composable
private fun rememberLinkOpener(): (String) -> Unit {
    val uriHandler = LocalUriHandler.current
    // A link leaves the app, so the failure that matters is a device with no
    // browser: swallow it rather than crash over a credit.
    return remember(uriHandler) { { url -> runCatching { uriHandler.openUri(url) } } }
}
