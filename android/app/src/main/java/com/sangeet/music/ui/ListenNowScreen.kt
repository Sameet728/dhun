package com.sangeet.music.ui

import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.sangeet.music.download.DownloadManager
import com.sangeet.music.download.NetworkMonitor
import com.sangeet.music.model.Song
import com.sangeet.music.model.evidenceTag
import com.sangeet.music.model.recordingKey
import com.sangeet.music.player.PlayerManager
import com.sangeet.music.player.QueueOrigin
import com.sangeet.music.recommendation.ArtistShelf
import com.sangeet.music.recommendation.HomeFeed
import com.sangeet.music.recommendation.RecommendationEngine
import com.sangeet.music.ui.components.AMFeaturedCard
import com.sangeet.music.ui.components.AMSectionHeader
import com.sangeet.music.ui.components.AlbumCoverArtwork
import com.sangeet.music.ui.components.AMSongRow
import com.sangeet.music.ui.components.AMTopBar
import com.sangeet.music.ui.components.GlassBox
import com.sangeet.music.ui.components.GlassFilterChip
import com.sangeet.music.ui.components.GlassTone
import com.sangeet.music.ui.components.NavScrollState
import com.sangeet.music.ui.components.appGlass
import com.sangeet.music.ui.components.liquidGlassOverlay
import kotlinx.coroutines.launch
import com.sangeet.music.ui.components.rememberGlassPressScale
import com.sangeet.music.ui.components.rememberNavScrollConnection
import com.sangeet.music.ui.theme.AMAccent
import com.sangeet.music.ui.theme.AMSurface
import com.sangeet.music.ui.theme.AMSurface2
import com.sangeet.music.ui.theme.LocalSangeetColors
import com.sangeet.music.ui.theme.TextPrimary
import com.sangeet.music.ui.theme.TextSecondary
import com.sangeet.music.ui.theme.TextTertiary

/**
 * What Home last loaded. Only lives as long as the process, and only ever holds
 * data the screen has already shown, so a return to the tab is instant instead
 * of paying the retrieval pass and a full relayout again.
 */
private object HomeCache {
    var feed: HomeFeed? = null
    var heroArtworks: List<Any> = emptyList()
}

@Composable
fun ListenNowScreen(
    onMenuClick: () -> Unit,
    onHomeClick: () -> Unit,
    onSearchClick: () -> Unit,
    onExpandPlayer: () -> Unit,
    onSearchArtist: ((String) -> Unit)? = null,
    onOptionsClick: ((Song) -> Unit)? = null,
    navScrollState: NavScrollState
) {
    val scope = rememberCoroutineScope()
    val currentSong by PlayerManager.currentSong.collectAsState()
    val isPlaying by PlayerManager.isPlaying.collectAsState()
    val favoriteIds by PlayerManager.favoriteSongIds.collectAsState()
    val favorites by PlayerManager.favoriteSongs.collectAsState()
    val downloadedIds by DownloadManager.downloadedIds.collectAsState()
    val selectedLanguages by RecommendationEngine.selectedLanguages.collectAsState()
    val languageFocus by RecommendationEngine.languageFocus.collectAsState()
    val activeMood by RecommendationEngine.activeMood.collectAsState()
    val context = LocalContext.current

    val listState = rememberLazyListState()
    val navConnection = rememberNavScrollConnection(navScrollState) {
        listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
    }

    // Leaving the tab throws this whole composition away, so the last feed is
    // held outside it: coming back shows the real page at once instead of a
    // 320dp spinner that then re-lays every row mid-animation.
    var feed by remember { mutableStateOf(HomeCache.feed) }
    var moreLike by remember { mutableStateOf<List<Song>>(emptyList()) }
    var isLoading by remember { mutableStateOf(HomeCache.feed == null) }
    var failed by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(selectedLanguages, activeMood, refreshTick, favorites.size) {
        isLoading = true
        val outcome = runCatching {
            RecommendationEngine.loadHomeFeed(favorites, currentSong)
        }
        // The card below blames the connection; without this line a real bug in
        // the engine is indistinguishable from a dead network.
        outcome.exceptionOrNull()?.let { Log.w("DhunFeed", "Home feed failed", it) }
        val result = outcome.getOrNull()
        feed = result
        failed = result == null || result.isEmpty()
        if (result != null && !result.isEmpty()) HomeCache.feed = result
        isLoading = false
    }

    // The hero's queue is only generated when it is tapped, so the honest
    // artwork is a sample from that same generator rather than the feed's rows.
    // Retrieval caches each query, so this rarely costs a second search.
    var heroArtworks by remember { mutableStateOf(HomeCache.heroArtworks) }
    LaunchedEffect(selectedLanguages, activeMood, refreshTick) {
        val sample = runCatching {
            RecommendationEngine.todaysMix(count = HERO_ARTWORK_COUNT).songs
        }.getOrDefault(emptyList())
        val models = sample.take(HERO_ARTWORK_COUNT).map { DownloadManager.artworkModel(it) }
        heroArtworks = models
        if (models.isNotEmpty()) HomeCache.heroArtworks = models
    }

    // Seeded by the track that is actually playing, independent of the mood.
    LaunchedEffect(currentSong?.id) {
        val song = currentSong
        moreLike = emptyList()
        if (song != null) {
            moreLike = runCatching { RecommendationEngine.moreLike(song).songs }
                .getOrDefault(emptyList())
        }
    }

    val feedIds = remember(feed) { feed?.allSongs()?.map { it.id }?.toSet().orEmpty() }
    val feedRecordingKeys = remember(feed) {
        feed?.allSongs()?.map { recordingKey(it) }?.toSet().orEmpty()
    }
    val moreLikeVisible = remember(moreLike, feedIds, feedRecordingKeys, currentSong?.id) {
        moreLike.filter {
            it.id !in feedIds && recordingKey(it) !in feedRecordingKeys
        }
    }

    // Browse's lanes moved onto this page, so the lane list is one of the feed's
    // own items. It fetches only once the chips have actually scrolled into
    // view — a lane nobody reached for should not spend a search on every open.
    var activeLane by rememberSaveable { mutableStateOf(RecommendationEngine.browseLanes.first()) }
    var laneSongs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var laneLoading by remember { mutableStateOf(false) }
    var laneNote by remember { mutableStateOf<String?>(null) }
    var laneLoadedKey by remember { mutableStateOf<String?>(null) }
    val laneVisible by remember {
        derivedStateOf { listState.layoutInfo.visibleItemsInfo.any { it.key == "laneChips" } }
    }

    LaunchedEffect(activeLane, selectedLanguages, laneVisible) {
        if (!laneVisible) return@LaunchedEffect
        val key = "$activeLane|${selectedLanguages.joinToString(",")}"
        if (laneLoadedKey == key) return@LaunchedEffect
        if (!NetworkMonitor.isOnlineNow()) {
            laneNote = "Offline — this lane fills in when you reconnect."
            return@LaunchedEffect
        }
        laneLoading = true
        val outcome = runCatching { RecommendationEngine.browse(activeLane, count = 20) }
        outcome.exceptionOrNull()?.let { Log.w("DhunFeed", "Lane '$activeLane' failed", it) }
        val songs = outcome.getOrNull()?.songs.orEmpty()
        laneSongs = songs
        laneNote = when {
            outcome.isFailure -> "Something went wrong loading this lane. Try another filter."
            songs.isEmpty() -> outcome.getOrNull()?.notes?.firstOrNull()
                ?: "No songs came back for $activeLane. Check your connection or try another filter."
            else -> null
        }
        laneLoadedKey = key
        laneLoading = false
    }

    var startingMix by remember { mutableStateOf<String?>(null) }

    fun play(song: Song, list: List<Song>, origin: QueueOrigin = QueueOrigin.MIX) {
        PlayerManager.playSong(song, list, origin)
        onExpandPlayer()
    }

    fun startMix(key: String, tile: MixTile?) {
        if (startingMix != null) return
        startingMix = key
        scope.launch {
            if (tile?.mood != null) RecommendationEngine.setMood(tile.mood)
            val outcome = runCatching {
                if (tile == null) RecommendationEngine.todaysMix(count = 20)
                else RecommendationEngine.mix(tile.query, count = 20)
            }
            outcome.exceptionOrNull()?.let { Log.w("DhunFeed", "Mix '$key' failed", it) }
            val mix = outcome.getOrNull()
            if (mix != null && mix.songs.isNotEmpty()) {
                play(mix.songs.first(), mix.songs)
            } else {
                val note = mix?.notes?.firstOrNull()
                    ?: "Couldn't start this mix. Check your connection."
                Toast.makeText(context, note, Toast.LENGTH_SHORT).show()
            }
            startingMix = null
        }
    }

    fun downloadAll(songs: List<Song>) {
        val added = DownloadManager.enqueueAll(songs)
        val message = when {
            added > 0 && NetworkMonitor.isOnlineNow() ->
                "Downloading $added song${if (added == 1) "" else "s"}"
            added > 0 -> "Queued $added song${if (added == 1) "" else "s"} · downloads when online"
            songs.all { DownloadManager.isDownloaded(it.id) } -> "All songs are downloaded"
            else -> "Downloads already in progress"
        }
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    // The feed mixes chrome, headers, rails and track rows. Declaring the shape
    // of each item lets the list recycle a slot into the same kind of content;
    // without it every card that scrolls in rebuilds its subtree from scratch,
    // which is what made scrolling miss the 120Hz frame deadline.
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(navConnection),
        contentPadding = PaddingValues(bottom = 190.dp)
    ) {
        item(key = "topbar", contentType = CT_CHROME) {
            AMTopBar(
                title = "Dhun",
                onMenuClick = onMenuClick,
                onHomeClick = onHomeClick,
                onSearchClick = onSearchClick,
                onTitleClick = { scope.launch { listState.animateScrollToItem(0) } }
            )
        }

        item(key = "greeting", contentType = CT_GREETING) {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text(
                    text = RecommendationEngine.getGreeting(),
                    color = TextPrimary,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.7).sp
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (feed?.isPersonalized == true) {
                        "Tuned to ${RecommendationEngine.getCurrentContextMood()} · built from your listening"
                    } else {
                        "Tuned to ${RecommendationEngine.getCurrentContextMood()} · discover music and make it yours"
                    },
                    color = TextSecondary,
                    fontSize = 13.sp
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
        }

        // Discover's featured mix now lives here: one tap, one fresh queue, no
        // second destination to visit for it. The old mood slider is gone — the
        // blocks below carry it, each retuning Home when it plays.
        item(key = "featuredMix", contentType = CT_MIX_HERO) {
            TodayMixHero(
                artworks = heroArtworks,
                isStarting = startingMix == "featured",
                subtitle = if (languageFocus) {
                    "Songs in ${selectedLanguages.joinToString(", ")} · tuned to ${RecommendationEngine.getCurrentContextMood()}"
                } else {
                    "Mostly ${selectedLanguages.joinToString(", ")}, with room to explore · tuned to ${RecommendationEngine.getCurrentContextMood()}"
                },
                onClick = { startMix("featured", null) }
            )
            Spacer(modifier = Modifier.height(20.dp))
        }

        item(key = "momentMixes", contentType = CT_MIX_ROW) {
            AMSectionHeader(title = "Made for this moment")
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Each cover is built from the songs that mix's own search returns. Playing one retunes the rest of Home to its mood.",
                color = TextTertiary,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(MixCatalog.momentMixes, key = { it.name }, contentType = { CT_MIX }) { tile ->
                    MixTileCard(
                        tile = tile,
                        isStarting = startingMix == tile.name,
                        onClick = { startMix(tile.name, tile) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(22.dp))
        }

        val nowPlaying = currentSong
        if (nowPlaying != null && moreLikeVisible.isNotEmpty()) {
            item(key = "moreLikeHeader", contentType = CT_HEADER) {
                AMSectionHeader(
                    title = "More like ${nowPlaying.title}",
                    action = "Play all",
                    onActionClick = { play(moreLikeVisible.first(), moreLikeVisible, QueueOrigin.RADIO) }
                )
            }
            item(key = "moreLikeRow", contentType = CT_CARD_ROW) {
                SongCardRow(
                    songs = moreLikeVisible,
                    onPlay = { play(it, moreLikeVisible, QueueOrigin.RADIO) }
                )
                Spacer(modifier = Modifier.height(22.dp))
            }
        }

        if (isLoading && feed != null) {
            item(key = "refreshProgress", contentType = CT_PROGRESS) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.5.dp)
                        .padding(horizontal = 20.dp),
                    color = AMAccent,
                    trackColor = AMSurface2
                )
                Spacer(modifier = Modifier.height(10.dp))
            }
        }

        if (feed == null) {
            item(key = "initialLoading", contentType = CT_STATUS) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (isLoading) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = AMAccent, strokeWidth = 2.5.dp)
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Finding music for you…",
                                color = TextSecondary,
                                fontSize = 13.sp
                            )
                        }
                    } else {
                        FeedError(onRetry = {
                            RecommendationEngine.invalidateFeed()
                            refreshTick++
                        })
                    }
                }
            }
        } else {
            val homeFeed = feed!!
            val personalized = homeFeed.isPersonalized

            if (failed) {
                item(key = "refreshFailed", contentType = CT_STATUS) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Couldn't refresh right now — showing what loaded.",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = {
                            RecommendationEngine.invalidateFeed()
                            refreshTick++
                        }) {
                            Text("Retry", color = AMAccent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            if (!personalized) {
                item(key = "coldStartHint", contentType = CT_STATUS) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .appGlass(
                                shape = RoundedCornerShape(18.dp),
                                isDark = LocalSangeetColors.current.isDark,
                                tone = GlassTone.Thin,
                                tint = AMAccent.copy(alpha = 0.06f),
                                elevation = 0.dp
                            )
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = AMAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Recommendations become personal as you listen, like songs and skip tracks you don't want.",
                            color = TextSecondary,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                }
            }

            // Recently played, from real local history.
            if (homeFeed.continueListening.isNotEmpty()) {
                item(key = "recentHeader", contentType = CT_HEADER) {
                    AMSectionHeader(
                        title = "Recently played",
                        action = "Play all",
                        onDownloadClick = { downloadAll(homeFeed.continueListening) },
                        onActionClick = {
                            play(homeFeed.continueListening.first(), homeFeed.continueListening, QueueOrigin.HISTORY)
                        }
                    )
                }
                item(key = "recentRow", contentType = CT_CARD_ROW) {
                    SongCardRow(
                        songs = homeFeed.continueListening,
                        onPlay = { play(it, homeFeed.continueListening, QueueOrigin.HISTORY) }
                    )
                    Spacer(modifier = Modifier.height(22.dp))
                }
            }

            // Made For You: real search results seeded by top artist, mood and languages.
            if (homeFeed.madeForYou.isNotEmpty()) {
                item(key = "madeHeader", contentType = CT_HEADER) {
                    AMSectionHeader(
                        title = if (personalized) "Made for You" else "Popular in your languages",
                        action = "Play all",
                        onDownloadClick = { downloadAll(homeFeed.madeForYou) },
                        onActionClick = { play(homeFeed.madeForYou.first(), homeFeed.madeForYou) }
                    )
                }
                item(key = "madeRow", contentType = CT_FEATURED_ROW) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(homeFeed.madeForYou, key = { it.id }, contentType = { CT_FEATURED }) { song ->
                            AMFeaturedCard(
                                tag = song.evidenceTag(),
                                title = song.title,
                                subtitle = song.artist,
                                thumbnailUrl = DownloadManager.highResArtworkModel(song),
                                onClick = { play(song, homeFeed.madeForYou) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }

            // Because you listened to a real top artist from history.
            homeFeed.becauseYouListened?.let { (artist, songs) ->
                if (songs.isNotEmpty()) {
                    item(key = "becauseHeader", contentType = CT_HEADER) {
                        AMSectionHeader(
                            title = "Because you listened to $artist",
                            action = "Play all",
                            onActionClick = { play(songs.first(), songs) }
                        )
                    }
                    itemsIndexed(songs, key = { _, song -> "because_${song.id}" }, contentType = { _, _ -> CT_SONG_ROW }) { _, song ->
                        AMSongRow(
                            song = song,
                            isCurrentSong = currentSong?.id == song.id,
                            isPlaying = isPlaying,
                            isFavorite = favoriteIds.contains(song.id),
                            onPlay = { play(song, songs) },
                            onFavoriteToggle = { PlayerManager.toggleFavorite(song) },
                            onOptionsClick = { onOptionsClick?.invoke(song) }
                        )
                    }
                    item(key = "becauseSpacer", contentType = CT_SPACER) { Spacer(modifier = Modifier.height(22.dp)) }
                }
            }

            // Top artists derived from play counts, not fabricated followers.
            if (homeFeed.topArtists.isNotEmpty()) {
                item(key = "artistsHeader", contentType = CT_HEADER) {
                    AMSectionHeader(title = "Your artists")
                }
                item(key = "artistsRow", contentType = CT_ARTIST_ROW) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        items(homeFeed.topArtists, key = { it.name }, contentType = { CT_ARTIST }) { artist ->
                            ArtistCircle(
                                artist = artist,
                                onClick = { onSearchArtist?.invoke(artist.name) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }

            if (homeFeed.heavyRotation.isNotEmpty()) {
                item(key = "heavyHeader", contentType = CT_HEADER) {
                    AMSectionHeader(
                        title = "Heavy rotation",
                        action = "Play all",
                        onActionClick = {
                            play(homeFeed.heavyRotation.first(), homeFeed.heavyRotation, QueueOrigin.HISTORY)
                        }
                    )
                }
                item(key = "heavyRow", contentType = CT_CARD_ROW) {
                    SongCardRow(
                        songs = homeFeed.heavyRotation,
                        onPlay = { play(it, homeFeed.heavyRotation, QueueOrigin.HISTORY) }
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }

            if (homeFeed.topPicks.isNotEmpty()) {
                item(key = "picksHeader", contentType = CT_HEADER) {
                    AMSectionHeader(
                        title = "Top picks",
                        action = "Play all",
                        onDownloadClick = { downloadAll(homeFeed.topPicks) },
                        onActionClick = { play(homeFeed.topPicks.first(), homeFeed.topPicks) }
                    )
                }
                item(key = "picksRow", contentType = CT_CARD_ROW) {
                    SongCardRow(
                        songs = homeFeed.topPicks,
                        onPlay = { play(it, homeFeed.topPicks) }
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }

            if (homeFeed.freshFinds.isNotEmpty()) {
                item(key = "freshHeader", contentType = CT_HEADER) {
                    AMSectionHeader(
                        title = "Fresh finds",
                        action = "Play all",
                        onActionClick = { play(homeFeed.freshFinds.first(), homeFeed.freshFinds) }
                    )
                }
                item(key = "freshRow", contentType = CT_CARD_ROW) {
                    SongCardRow(
                        songs = homeFeed.freshFinds,
                        onPlay = { play(it, homeFeed.freshFinds) }
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }

            if (homeFeed.trending.isNotEmpty()) {
                item(key = "trendingHeader", contentType = CT_HEADER) {
                    AMSectionHeader(
                        title = "Trending now",
                        action = "Play all",
                        onDownloadClick = { downloadAll(homeFeed.trending) },
                        onActionClick = { play(homeFeed.trending.first(), homeFeed.trending) }
                    )
                }
                itemsIndexed(homeFeed.trending, key = { _, song -> "trending_${song.id}" }, contentType = { _, _ -> CT_SONG_ROW }) { _, song ->
                    AMSongRow(
                        song = song,
                        isCurrentSong = currentSong?.id == song.id,
                        isPlaying = isPlaying,
                        isFavorite = favoriteIds.contains(song.id),
                        isDownloaded = downloadedIds.contains(song.id),
                        onPlay = { play(song, homeFeed.trending) },
                        onFavoriteToggle = { PlayerManager.toggleFavorite(song) },
                        onOptionsClick = { onOptionsClick?.invoke(song) }
                    )
                }
                item(key = "trendingSpacer", contentType = CT_SPACER) { Spacer(modifier = Modifier.height(22.dp)) }
            }

            if (homeFeed.forgottenFavorites.isNotEmpty()) {
                item(key = "favoritesHeader", contentType = CT_HEADER) {
                    AMSectionHeader(
                        title = "Your favorites",
                        action = "Play all",
                        onActionClick = {
                            play(homeFeed.forgottenFavorites.first(), homeFeed.forgottenFavorites, QueueOrigin.LIBRARY)
                        }
                    )
                }
                item(key = "favoritesRow", contentType = CT_CARD_ROW) {
                    SongCardRow(
                        songs = homeFeed.forgottenFavorites,
                        onPlay = { play(it, homeFeed.forgottenFavorites, QueueOrigin.LIBRARY) }
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }

            if (!failed && homeFeed.isEmptySections()) {
                item(key = "nothingYet", contentType = CT_STATUS) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .padding(horizontal = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Search for a song or start a mix to begin.\nYour home feed fills in as you listen.",
                            color = TextTertiary,
                            fontSize = 14.sp,
                            lineHeight = 21.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        // Browse's lanes, at the bottom of one long page. Independent of the
        // feed above, so a lane still loads when recommendations fail.
        item(key = "laneHeader", contentType = CT_HEADER) {
            Spacer(modifier = Modifier.height(4.dp))
            AMSectionHeader(
                title = "Browse $activeLane",
                action = if (laneSongs.isNotEmpty()) "Play all" else null,
                onDownloadClick = if (laneSongs.isNotEmpty()) {
                    { downloadAll(laneSongs) }
                } else {
                    null
                },
                onActionClick = {
                    if (laneSongs.isNotEmpty()) play(laneSongs.first(), laneSongs)
                }
            )
            Spacer(modifier = Modifier.height(6.dp))
        }

        item(key = "laneChips", contentType = CT_CHIPS) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                RecommendationEngine.browseLanes.forEach { lane ->
                    GlassFilterChip(
                        text = lane,
                        selected = lane == activeLane,
                        onClick = { activeLane = lane }
                    )
                }
            }
            if (laneLoading) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.5.dp)
                        .padding(horizontal = 20.dp)
                        .padding(top = 12.dp),
                    color = AMAccent,
                    trackColor = AMSurface2
                )
            } else if (laneSongs.isEmpty() && laneNote != null) {
                Text(
                    text = laneNote.orEmpty(),
                    color = TextTertiary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
                )
            }
        }

        itemsIndexed(
            laneSongs,
            key = { _, song -> "lane_${song.id}" },
            contentType = { _, _ -> CT_SONG_ROW }
        ) { idx, song ->
            AMSongRow(
                song = song,
                isCurrentSong = currentSong?.id == song.id,
                isPlaying = isPlaying,
                isFavorite = favoriteIds.contains(song.id),
                isDownloaded = downloadedIds.contains(song.id),
                index = idx + 1,
                onPlay = { play(song, laneSongs) },
                onFavoriteToggle = { PlayerManager.toggleFavorite(song) },
                onOptionsClick = { onOptionsClick?.invoke(song) }
            )
        }
        if (laneSongs.isNotEmpty()) {
            item(key = "laneSpacer", contentType = CT_SPACER) { Spacer(modifier = Modifier.height(10.dp)) }
        }
    }
}

/**
 * Discover's featured mix, kept as the one large card on the page. It claims
 * nothing about track counts — the queue is whatever the engine returns when
 * it is tapped.
 */
@Composable
private fun TodayMixHero(
    artworks: List<Any>,
    subtitle: String,
    isStarting: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.98f)
    val shape = RoundedCornerShape(24.dp)

    Column(modifier = Modifier.padding(horizontal = 20.dp)) {
        Text(
            text = "FEATURED MIX",
            color = AMAccent,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp
        )
        Spacer(modifier = Modifier.height(5.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(158.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .shadow(18.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.28f))
                .clip(shape)
                .background(palette.surfaceVariant)
                .liquidGlassOverlay(shape, palette.isDark, gloss = 0.6f)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = !isStarting,
                    onClick = onClick
                )
        ) {
            // The mix's own first songs, not a colour standing in for them.
            AlbumCoverArtwork(
                artworks = artworks,
                isLiked = false,
                modifier = Modifier.matchParentSize(),
                cornerRadius = 24.dp
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.44f),
                            0.30f to Color.Black.copy(alpha = 0.10f),
                            0.62f to Color.Black.copy(alpha = 0.24f),
                            1f to Color.Black.copy(alpha = 0.66f)
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(18.dp)
            ) {
                Text(
                    text = "Today's Mix",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.86f),
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 76.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "A fresh queue every time you start it",
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 14.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .shadow(8.dp, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (isStarting) {
                    CircularProgressIndicator(
                        color = AMAccent,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Start Today's Mix",
                        tint = AMAccent,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }
}

/**
 * Item shapes for the feed. Two items may only share a type when either could
 * stand in for the other, so recycling never has to rebuild a subtree.
 */
private const val CT_CHROME = "chrome"
private const val CT_GREETING = "greeting"
private const val CT_CHIPS = "chips"
private const val CT_HEADER = "header"
private const val CT_MIX_HERO = "mixHero"
private const val CT_MIX_ROW = "mixRow"
private const val CT_MIX = "mix"

/** Covers the featured-mix hero wears — a sample of what its own generator picks. */
private const val HERO_ARTWORK_COUNT = 4
private const val CT_CARD_ROW = "cardRow"
private const val CT_CARD = "card"
private const val CT_FEATURED_ROW = "featuredRow"
private const val CT_FEATURED = "featured"
private const val CT_ARTIST_ROW = "artistRow"
private const val CT_ARTIST = "artist"
private const val CT_SONG_ROW = "songRow"
private const val CT_SPACER = "spacer"
private const val CT_PROGRESS = "progress"
private const val CT_STATUS = "status"

private fun HomeFeed.isEmpty(): Boolean =
    continueListening.isEmpty() && madeForYou.isEmpty() && topPicks.isEmpty() &&
        (becauseYouListened?.second?.isEmpty() ?: true) && freshFinds.isEmpty() &&
        trending.isEmpty() && heavyRotation.isEmpty()

private fun HomeFeed.isEmptySections(): Boolean =
    continueListening.isEmpty() && madeForYou.isEmpty() && topPicks.isEmpty() &&
        (becauseYouListened?.second?.isEmpty() ?: true) && freshFinds.isEmpty() &&
        trending.isEmpty() && heavyRotation.isEmpty() && forgottenFavorites.isEmpty()

private fun HomeFeed.allSongs(): List<Song> = buildList {
    addAll(continueListening)
    addAll(madeForYou)
    addAll(topPicks)
    becauseYouListened?.second?.let { addAll(it) }
    addAll(freshFinds)
    addAll(trending)
    addAll(heavyRotation)
    addAll(forgottenFavorites)
}

@Composable
private fun SongCardRow(
    songs: List<Song>,
    onPlay: (Song) -> Unit
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        items(songs, key = { it.id }, contentType = { CT_CARD }) { song ->
            SongCard(song = song, onClick = { onPlay(song) })
        }
    }
}

@Composable
private fun SongCard(song: Song, onClick: () -> Unit) {
    val palette = LocalSangeetColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.96f)
    val artShape = RoundedCornerShape(15.dp)

    Column(
        modifier = Modifier
            .width(142.dp)
            .padding(bottom = 2.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .shadow(9.dp, artShape, clip = false)
                .clip(artShape)
                .background(AMSurface2)
                .liquidGlassOverlay(artShape, palette.isDark, gloss = 0.6f)
        ) {
            AsyncImage(
                model = DownloadManager.artworkModel(song),
                contentDescription = song.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = song.title,
            color = palette.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = song.artist,
            color = palette.textSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ArtistCircle(artist: ArtistShelf, onClick: () -> Unit) {
    val palette = LocalSangeetColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.94f)

    Column(
        modifier = Modifier
            .width(84.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .shadow(9.dp, CircleShape, clip = false)
                .clip(CircleShape)
                .background(AMSurface2)
                .liquidGlassOverlay(CircleShape, palette.isDark, gloss = 0.65f, borderWidth = 1.5.dp)
        ) {
            AsyncImage(
                model = artist.artworkUrl,
                contentDescription = artist.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = artist.name,
            color = palette.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = "${artist.playCount} play${if (artist.playCount == 1) "" else "s"}",
            color = TextTertiary,
            fontSize = 10.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun FeedError(onRetry: () -> Unit) {
    val palette = LocalSangeetColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .padding(horizontal = 20.dp)
            .appGlass(
                shape = RoundedCornerShape(24.dp),
                isDark = palette.isDark,
                tone = GlassTone.Thin,
                tint = AMAccent.copy(alpha = 0.05f),
                elevation = 0.dp
            )
            .padding(horizontal = 28.dp, vertical = 28.dp)
    ) {
        Text(
            text = "Couldn't load recommendations",
            color = TextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Check your connection and try again. Your favorites and history stay on this device.",
            color = TextSecondary,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(12.dp))
        TextButton(onClick = onRetry) {
            Text("Try again", color = AMAccent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}
