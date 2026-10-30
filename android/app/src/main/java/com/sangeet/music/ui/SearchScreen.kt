package com.sangeet.music.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.sangeet.music.api.AlbumHit
import com.sangeet.music.api.InnerTubeClient
import com.sangeet.music.api.SearchSlices
import com.sangeet.music.collection.ChartCollection
import com.sangeet.music.collection.ChartCollections
import com.sangeet.music.collection.CollectionEngine
import com.sangeet.music.collection.CollectionGroup
import com.sangeet.music.data.SearchHistoryStore
import com.sangeet.music.download.DownloadManager
import com.sangeet.music.download.NetworkMonitor
import com.sangeet.music.model.Song
import com.sangeet.music.player.PlayerManager
import com.sangeet.music.player.QueueOrigin
import com.sangeet.music.ui.components.AMSectionHeader
import com.sangeet.music.ui.components.AMTopBar
import com.sangeet.music.ui.components.AlbumCoverArtwork
import com.sangeet.music.ui.components.EqualizerWaveBars
import com.sangeet.music.ui.components.GlassBox
import com.sangeet.music.ui.components.GlassTone
import com.sangeet.music.ui.components.LikeButton
import com.sangeet.music.ui.components.NavScrollState
import com.sangeet.music.ui.components.appGlass
import com.sangeet.music.ui.components.formatPlaybackTime
import com.sangeet.music.ui.components.rememberGlassPressScale
import com.sangeet.music.ui.components.rememberNavScrollConnection
import com.sangeet.music.ui.components.rememberReducedMotion
import com.sangeet.music.ui.theme.AMAccent
import com.sangeet.music.ui.theme.AMAccentFill
import com.sangeet.music.ui.theme.LocalSangeetColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A Browse-all tile. [collectionId] names the real collection whose covers the
 * tile wears — an editorial one when the catalogue already holds it, otherwise a
 * preview built from the tile's own search.
 */
data class CategoryItem(
    val title: String,
    val query: String,
    val colors: List<Color>,
    val collectionId: String
)

/** Rows asked from each slice. The source never returns more than it has. */
private const val SLICE_LIMIT = 30

/** Album pages the source's own Albums filter offers for one query. */
private const val LIVE_ALBUM_LIMIT = 12

private data class SearchRequest(
    val display: String,
    val lookup: String,
    val immediate: Boolean
)

/** Only the facets the returned rows actually support are ever offered. */
private enum class SearchTab(val label: String) {
    ALL("All"),
    SONGS("Songs"),
    ARTISTS("Artists"),
    ALBUMS("Albums")
}

private data class ArtistGroup(val name: String, val songs: List<Song>)

/**
 * An album offered in search results. [songs] are the tracks of it already in
 * this result set, which a live album usually has none of; [thumbnailUrl],
 * [kind] and [year] then come from the source's own album row instead.
 */
private data class AlbumGroup(
    val name: String,
    val albumId: String,
    val artist: String,
    val songs: List<Song>,
    val thumbnailUrl: String = "",
    val kind: String = "",
    val year: Int = 0
)

@Composable
fun SearchScreen(
    onMenuClick: () -> Unit,
    onHomeClick: () -> Unit,
    onExpandPlayer: () -> Unit,
    initialQuery: String = "",
    onOptionsClick: ((Song) -> Unit)? = null,
    onOpenAlbum: (String) -> Unit = {},
    navScrollState: NavScrollState
) {
    val scope = rememberCoroutineScope()
    val palette = LocalSangeetColors.current
    val context = LocalContext.current
    val reducedMotion = rememberReducedMotion()
    val currentSong by PlayerManager.currentSong.collectAsState()
    val isPlaying by PlayerManager.isPlaying.collectAsState()
    val favoriteIds by PlayerManager.favoriteSongIds.collectAsState()
    val downloadedIds by DownloadManager.downloadedIds.collectAsState()
    val downloadedSongs by DownloadManager.downloads.collectAsState()
    val isOnline by NetworkMonitor.isOnline.collectAsState()
    val focusManager = LocalFocusManager.current

    val listState = rememberLazyListState()
    val navConnection = rememberNavScrollConnection(navScrollState) {
        listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
    }

    var searchQuery by rememberSaveable { mutableStateOf(initialQuery) }
    var searchRequest by remember {
        mutableStateOf(SearchRequest(initialQuery, initialQuery, immediate = initialQuery.isNotBlank()))
    }
    var searchResults by remember { mutableStateOf<List<Song>>(emptyList()) }
    var liveAlbums by remember { mutableStateOf<List<AlbumHit>>(emptyList()) }
    var searchedLabel by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var resultsAreOffline by remember { mutableStateOf(false) }
    var isFieldFocused by remember { mutableStateOf(false) }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var recentQueries by remember { mutableStateOf(SearchHistoryStore.recentQueries()) }
    var activeTab by rememberSaveable { mutableStateOf(SearchTab.ALL) }

    // [searchResults] is the pool every fetched slice contributed to; only the
    // first [visibleCount] of them are on screen. A "view more" tap widens the
    // window by a page, fetching the next filter slice first when the pool
    // cannot supply a full one.
    var visibleCount by remember { mutableStateOf(SearchSlices.PAGE_SIZE) }
    var pendingSlices by remember { mutableStateOf(SearchSlices.afterFirstPage) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var moreFailed by remember { mutableStateOf(false) }

    val localPool = remember(downloadedSongs) { downloadedSongs.map { it.song } }

    fun commitSearch(display: String, lookup: String = display) {
        val cleanDisplay = display.trim()
        if (cleanDisplay.isEmpty()) return
        searchQuery = cleanDisplay
        searchRequest = SearchRequest(cleanDisplay, lookup.ifBlank { cleanDisplay }, immediate = true)
        activeTab = SearchTab.ALL
        recentQueries = SearchHistoryStore.record(cleanDisplay)
        suggestions = emptyList()
        isFieldFocused = false
        focusManager.clearFocus()
        scope.launch { listState.animateScrollToItem(0) }
    }

    fun clearQuery() {
        searchQuery = ""
        searchRequest = SearchRequest("", "", immediate = true)
        searchResults = emptyList()
        liveAlbums = emptyList()
        searchedLabel = ""
        suggestions = emptyList()
        resultsAreOffline = false
        visibleCount = SearchSlices.PAGE_SIZE
        pendingSlices = SearchSlices.afterFirstPage
        moreFailed = false
    }

    // Artist taps from other screens arrive as a committed query.
    LaunchedEffect(initialQuery) {
        if (initialQuery.isBlank()) return@LaunchedEffect
        commitSearch(initialQuery)
    }

    LaunchedEffect(searchRequest, isOnline) {
        val request = searchRequest
        val lookup = request.lookup.trim()
        if (lookup.isEmpty()) {
            searchResults = emptyList()
            searchedLabel = ""
            isSearching = false
            resultsAreOffline = false
            visibleCount = SearchSlices.PAGE_SIZE
            pendingSlices = SearchSlices.afterFirstPage
            moreFailed = false
            return@LaunchedEffect
        }
        if (!request.immediate) delay(260)
        if (searchRequest != request) return@LaunchedEffect
        if (!isOnline) {
            resultsAreOffline = true
            searchResults = localMatches(lookup, localPool)
            searchedLabel = request.display
            isSearching = false
            visibleCount = SearchSlices.PAGE_SIZE
            // Local matches have no deeper slices to walk.
            pendingSlices = emptyList()
            moreFailed = false
            return@LaunchedEffect
        }
        isSearching = true
        resultsAreOffline = false
        visibleCount = SearchSlices.PAGE_SIZE
        pendingSlices = SearchSlices.afterFirstPage
        moreFailed = false
        val results = InnerTubeClient.search(lookup, limit = SLICE_LIMIT)
            .distinctBy { it.id }
            .filter { it.title.isNotBlank() }
        if (searchRequest != request) return@LaunchedEffect
        searchResults = results
        searchedLabel = request.display
        isSearching = false
    }

    // A category word ("party", "lofi", "workout") is mostly compilations in the
    // catalogue, and the mixed page shows almost none of them, so the source's
    // own Albums filter is asked alongside the songs instead of guessing at
    // albums from whatever singles came back.
    LaunchedEffect(searchRequest, isOnline) {
        val request = searchRequest
        val lookup = request.lookup.trim()
        if (lookup.isEmpty() || !request.immediate || !isOnline) {
            liveAlbums = emptyList()
            return@LaunchedEffect
        }
        val albums = InnerTubeClient.searchAlbums(lookup, limit = LIVE_ALBUM_LIMIT)
        if (searchRequest != request) return@LaunchedEffect
        liveAlbums = albums
    }

    /**
     * Reveals the next page. Anything still unrevealed in the pool shows
     * straight away; a full page that the pool cannot supply costs one slice
     * request per tap until the filter chips are used up.
     */
    fun fetchMore() {
        if (isLoadingMore) return
        val request = searchRequest
        val lookup = request.lookup.trim()
        if (lookup.isEmpty()) return
        val target = visibleCount + SearchSlices.PAGE_SIZE
        if (searchResults.size >= target || pendingSlices.isEmpty() || !isOnline) {
            visibleCount = minOf(target, searchResults.size).coerceAtLeast(visibleCount)
            return
        }
        scope.launch {
            isLoadingMore = true
            moreFailed = false
            var pool = searchResults
            var slices = pendingSlices
            while (pool.size < target && slices.isNotEmpty()) {
                if (searchRequest != request) break
                val incoming = InnerTubeClient.search(lookup, SLICE_LIMIT, params = slices.first())
                    .distinctBy { it.id }
                    .filter { it.title.isNotBlank() }
                if (incoming.isEmpty()) {
                    // A slice that answers with nothing is a refused request, not
                    // an empty filter — leave it queued so the next tap retries it.
                    moreFailed = true
                    break
                }
                slices = slices.drop(1)
                pool = SearchSlices.merge(pool, incoming)
            }
            isLoadingMore = false
            if (searchRequest != request) return@launch
            pendingSlices = slices
            searchResults = pool
            visibleCount = minOf(target, pool.size).coerceAtLeast(visibleCount)
        }
    }

    LaunchedEffect(searchQuery, isFieldFocused, isOnline) {
        if (!isFieldFocused || searchQuery.isBlank() || !isOnline) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(170)
        suggestions = InnerTubeClient.getSearchSuggestions(searchQuery.trim(), limit = 8)
            .filterNot { it.equals(searchQuery.trim(), ignoreCase = true) }
    }

    val artistGroups = remember(searchResults) { groupArtists(searchResults) }
    val albumGroups = remember(searchResults, liveAlbums) {
        mergeAlbumGroups(liveAlbums, groupAlbums(searchResults))
    }
    val downloadMatches = remember(searchedLabel, localPool, isOnline) {
        if (!isOnline || searchedLabel.isBlank()) emptyList()
        else localMatches(searchedLabel, localPool).take(5)
    }
    // The window is the page the user has revealed so far. On the All tab the
    // top result card is the first song of that window, so the rows start after it.
    val window = remember(searchResults, visibleCount) { searchResults.take(visibleCount) }
    val visibleSongs = when (activeTab) {
        SearchTab.ALL -> window.drop(1)
        else -> window
    }
    val canShowMore = visibleCount < searchResults.size || pendingSlices.isNotEmpty()
    val hasDeeperSongs = searchResults.size > window.size || pendingSlices.isNotEmpty()

    val categories = remember { browseCategories() }
    val isTyping = isFieldFocused && searchQuery.isNotBlank()
    val hasActiveQuery = searchQuery.isNotBlank() || searchResults.isNotEmpty() || isSearching

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        AMTopBar(
            title = "Search",
            onMenuClick = onMenuClick,
            onHomeClick = onHomeClick,
            onSearchClick = null,
            onTitleClick = { scope.launch { listState.animateScrollToItem(0) } }
        )

        SearchField(
            query = searchQuery,
            isFocused = isFieldFocused,
            isSearching = isSearching,
            reducedMotion = reducedMotion,
            onValueChange = { text ->
                searchQuery = text
                searchRequest = SearchRequest(text, text, immediate = false)
            },
            onFocusChanged = { isFieldFocused = it },
            onSubmit = { commitSearch(searchQuery) },
            onClear = { clearQuery() }
        )

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .nestedScroll(navConnection),
            contentPadding = PaddingValues(bottom = 190.dp)
        ) {
            if (isTyping) {
                suggestionsItems(
                    query = searchQuery.trim(),
                    suggestions = suggestions,
                    recents = recentQueries,
                    onPick = { commitSearch(it) }
                )
                return@LazyColumn
            }

            if (!hasActiveQuery) {
                browseItems(
                    recents = recentQueries,
                    categories = categories,
                    onPickRecent = { commitSearch(it) },
                    onRemoveRecent = { query -> recentQueries = SearchHistoryStore.remove(query) },
                    onClearRecents = {
                        SearchHistoryStore.clear()
                        recentQueries = emptyList()
                    },
                    onBrowse = { title, query -> commitSearch(title, query) }
                )
                return@LazyColumn
            }

            if (isSearching && searchResults.isEmpty()) {
                item(key = "search_pending", contentType = "pending") {
                    PendingLabel(label = searchedLabel)
                }
                items(3, key = { "search_skel_$it" }, contentType = { "skeleton" }) { index ->
                    SearchSkeletonRow(index = index)
                }
                return@LazyColumn
            }

            if (searchResults.isEmpty() && !isSearching) {
                item(key = "search_empty", contentType = "empty") {
                    SearchEmptyState(
                        label = searchedLabel,
                        isOnline = isOnline,
                        recents = recentQueries,
                        onPickRecent = { commitSearch(it) },
                        onBrowse = { title, query -> commitSearch(title, query) }
                    )
                }
                return@LazyColumn
            }

            item(key = "results_title", contentType = "header") {
                ResultsTitle(
                    label = searchedLabel,
                    shown = window.size,
                    found = searchResults.size,
                    slicesLeft = pendingSlices.isNotEmpty()
                )
            }

            item(key = "results_tabs", contentType = "chips") {
                SearchTabRow(
                    tabs = buildList {
                        add(SearchTab.ALL)
                        add(SearchTab.SONGS)
                        if (artistGroups.size > 1) add(SearchTab.ARTISTS)
                        if (albumGroups.isNotEmpty()) add(SearchTab.ALBUMS)
                    },
                    counts = mapOf(
                        SearchTab.SONGS to searchResults.size,
                        SearchTab.ARTISTS to artistGroups.size,
                        SearchTab.ALBUMS to albumGroups.size
                    ),
                    selected = activeTab,
                    onSelect = { activeTab = it }
                )
            }

            if (activeTab == SearchTab.ALL && searchResults.isNotEmpty()) {
                item(key = "top_result", contentType = "topResult") {
                    TopResultCard(
                        song = searchResults.first(),
                        isCurrentSong = currentSong?.id == searchResults.first().id,
                        isPlaying = isPlaying,
                        isFavorite = favoriteIds.contains(searchResults.first().id),
                        onPlay = {
                            PlayerManager.playSong(it, searchResults, QueueOrigin.SEARCH)
                            onExpandPlayer()
                        },
                        onFavoriteToggle = { song -> PlayerManager.toggleFavorite(song) },
                        onOptionsClick = onOptionsClick,
                        onOpenAlbum = { albumId -> onOpenAlbum(albumId) }
                    )
                }
            }

            if (activeTab == SearchTab.ARTISTS) {
                items(artistGroups, key = { "artist_${it.name}" }, contentType = { "artist" }) { group ->
                    ArtistResultRow(
                        group = group,
                        onClick = { commitSearch(group.name) }
                    )
                }
            } else if (activeTab == SearchTab.ALBUMS) {
                items(albumGroups, key = { "album_${it.name}" }, contentType = { "album" }) { group ->
                    AlbumResultRow(
                        group = group,
                        onClick = {
                            if (group.albumId.isNotBlank()) onOpenAlbum(group.albumId)
                            else commitSearch("${group.name} ${group.artist}".trim())
                        }
                    )
                }
            } else {
                if (activeTab == SearchTab.ALL) {
                    item(key = "songs_header", contentType = "sectionHeader") {
                        SectionRule(
                            title = "Songs",
                            action = if (hasDeeperSongs) "See all" else "Download all",
                            onAction = {
                                if (hasDeeperSongs) activeTab = SearchTab.SONGS
                                else enqueueAll(searchResults, context)
                            }
                        )
                    }
                } else {
                    item(key = "songs_header", contentType = "sectionHeader") {
                        SectionRule(
                            title = "All songs",
                            action = "Download all",
                            onAction = { enqueueAll(searchResults, context) }
                        )
                    }
                }

                itemsIndexed(
                    visibleSongs,
                    key = { _, song -> "search_${song.id}" },
                    contentType = { _, _ -> "song" }
                ) { index, song ->
                    SearchSongRow(
                        song = song,
                        rank = if (activeTab == SearchTab.ALL) -1 else index + 1,
                        isCurrentSong = currentSong?.id == song.id,
                        isPlaying = isPlaying,
                        isFavorite = favoriteIds.contains(song.id),
                        isDownloaded = downloadedIds.contains(song.id),
                        highlight = searchedLabel,
                        onPlay = {
                            PlayerManager.playSong(song, searchResults, QueueOrigin.SEARCH)
                            onExpandPlayer()
                        },
                        onFavoriteToggle = { PlayerManager.toggleFavorite(song) },
                        onOptionsClick = onOptionsClick?.let { handler -> { handler(song) } }
                    )
                }

                item(key = "songs_more", contentType = "more") {
                    SearchMoreFooter(
                        loading = isLoadingMore,
                        failed = moreFailed,
                        canShowMore = canShowMore,
                        shown = window.size,
                        found = searchResults.size,
                        label = searchedLabel,
                        onClick = { fetchMore() }
                    )
                }

                if (activeTab == SearchTab.ALL) {
                    if (artistGroups.size > 1) {
                        item(key = "artists_header", contentType = "sectionHeader") {
                            SectionRule(
                                title = "Artists",
                                action = "See all",
                                onAction = { activeTab = SearchTab.ARTISTS }
                            )
                        }
                        item(key = "artists_rail", contentType = "artistRail") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(18.dp)
                            ) {
                                items(
                                    artistGroups.take(8),
                                    key = { "artist_rail_${it.name}" },
                                    contentType = { "artistTile" }
                                ) { group ->
                                    ArtistResultTile(group = group, onClick = { commitSearch(group.name) })
                                }
                            }
                        }
                    }
                    if (albumGroups.isNotEmpty()) {
                        item(key = "albums_header", contentType = "sectionHeader") {
                            SectionRule(
                                title = "Albums",
                                action = "See all",
                                onAction = { activeTab = SearchTab.ALBUMS }
                            )
                        }
                        item(key = "albums_rail", contentType = "albumRail") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                items(
                                    albumGroups.take(8),
                                    key = { "album_rail_${it.name}" },
                                    contentType = { "albumTile" }
                                ) { group ->
                                    AlbumResultTile(
                                        group = group,
                                        onClick = {
                                            if (group.albumId.isNotBlank()) onOpenAlbum(group.albumId)
                                            else commitSearch("${group.name} ${group.artist}".trim())
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (downloadMatches.isNotEmpty() && activeTab == SearchTab.ALL) {
                item(key = "offline_header", contentType = "sectionHeader") {
                    SectionRule(title = "In your downloads", action = null, onAction = null)
                }
                items(
                    downloadMatches.filter { match -> searchResults.none { it.id == match.id } },
                    key = { "local_${it.id}" },
                    contentType = { "song" }
                ) { song ->
                    SearchSongRow(
                        song = song,
                        rank = -1,
                        isCurrentSong = currentSong?.id == song.id,
                        isPlaying = isPlaying,
                        isFavorite = favoriteIds.contains(song.id),
                        isDownloaded = true,
                        highlight = searchedLabel,
                        onPlay = {
                            PlayerManager.playSong(song, localPool, QueueOrigin.LIBRARY)
                            onExpandPlayer()
                        },
                        onFavoriteToggle = { PlayerManager.toggleFavorite(song) },
                        onOptionsClick = onOptionsClick?.let { handler -> { handler(song) } }
                    )
                }
            }

            item(key = "source_note", contentType = "note") {
                Text(
                    text = if (resultsAreOffline) {
                        "You are offline. These are matches from the songs already on this phone."
                    } else {
                        "Songs and albums are the live catalogue's own answers — albums come from its album " +
                            "filter, not from a guess. Artist groups are built from the songs on screen."
                    },
                    color = palette.textTertiary,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)
                )
            }
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────────
// Chrome
// ──────────────────────────────────────────────────────────────────────────────
@Composable
private fun SearchField(
    query: String,
    isFocused: Boolean,
    isSearching: Boolean,
    reducedMotion: Boolean,
    onValueChange: (String) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val shape = RoundedCornerShape(26.dp)
    val tint by animateColorAsState(
        targetValue = if (isFocused) AMAccent.copy(alpha = 0.12f) else Color.Transparent,
        animationSpec = tween(if (reducedMotion) 0 else 220),
        label = "searchFieldTint"
    )

    Column(modifier = Modifier.padding(horizontal = 20.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 54.dp)
                .appGlass(
                    shape = shape,
                    isDark = palette.isDark,
                    tone = if (isFocused) GlassTone.Thick else GlassTone.Regular,
                    tint = tint,
                    elevation = if (isFocused) 14.dp else 4.dp
                )
                .padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = if (isFocused) AMAccent else palette.textTertiary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(11.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 30.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = "Songs, artists, albums",
                        color = palette.textTertiary,
                        fontSize = 16.sp
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onValueChange,
                    textStyle = TextStyle(
                        color = palette.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    cursorBrush = SolidColor(AMAccent),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { onFocusChanged(it.isFocused) }
                )
            }
            if (isSearching) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = AMAccent,
                    strokeWidth = 2.dp
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            if (query.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(palette.textTertiary.copy(alpha = 0.14f))
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                            onClick = onClear
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear search",
                        tint = palette.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun PendingLabel(label: String) {
    val palette = LocalSangeetColors.current
    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
        Text(
            text = "Searching",
            color = palette.textPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.3).sp
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = if (label.isBlank()) "Finding tracks…" else "Finding “$label”…",
            color = palette.textTertiary,
            fontSize = 13.sp
        )
        Spacer(modifier = Modifier.height(6.dp))
        LinearProgressIndicator(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .clip(CircleShape),
            color = AMAccent,
            trackColor = palette.surfaceVariant
        )
    }
}

@Composable
private fun SearchSkeletonRow(index: Int) {
    val palette = LocalSangeetColors.current
    val reducedMotion = rememberReducedMotion()
    val transition = rememberInfiniteTransition(label = "skel$index")
    val pulse by transition.animateFloat(
        initialValue = 0.34f,
        targetValue = 0.86f,
        animationSpec = infiniteRepeatable(tween(660, easing = LinearEasing), RepeatMode.Reverse),
        label = "skelAlpha$index"
    )
    val alpha = if (reducedMotion) 0.5f else pulse
    val block = palette.surfaceVariant.copy(alpha = alpha * 0.7f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(block)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(if (index % 2 == 0) 0.62f else 0.74f)
                    .height(13.dp)
                    .clip(CircleShape)
                    .background(block)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth(if (index % 2 == 0) 0.34f else 0.44f)
                    .height(11.dp)
                    .clip(CircleShape)
                    .background(block.copy(alpha = alpha * 0.45f))
            )
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────────
// Browse (no query)
// ──────────────────────────────────────────────────────────────────────────────
private fun LazyListScope.browseItems(
    recents: List<String>,
    categories: List<CategoryItem>,
    onPickRecent: (String) -> Unit,
    onRemoveRecent: (String) -> Unit,
    onClearRecents: () -> Unit,
    onBrowse: (String, String) -> Unit
) {
    if (recents.isNotEmpty()) {
        item(key = "recent_header", contentType = "sectionHeader") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent searches",
                    modifier = Modifier.weight(1f),
                    color = LocalSangeetColors.current.textPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp
                )
                Text(
                    text = "Clear",
                    color = AMAccent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                            onClick = onClearRecents
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
        items(recents, key = { "recent_$it" }, contentType = { "recent" }) { query ->
            RecentRow(
                query = query,
                onClick = { onPickRecent(query) },
                onRemove = { onRemoveRecent(query) }
            )
        }
    }

    item(key = "browse_header", contentType = "sectionHeader") {
        AMSectionHeader(title = "Browse all")
    }

    itemsIndexed(
        categories.chunked(2),
        key = { index, _ -> "cat_row_$index" },
        contentType = { _, _ -> "categoryRow" }
    ) { _, pair ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            pair.forEach { cat ->
                Box(modifier = Modifier.weight(1f)) {
                    BrowseTile(
                        category = cat,
                        onClick = { onBrowse(cat.title, cat.query) }
                    )
                }
            }
            if (pair.size == 1) {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun RecentRow(
    query: String,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.98f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(palette.surfaceVariant.copy(alpha = 0.6f))
                .border(0.6.dp, palette.glassBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.History,
                contentDescription = null,
                tint = palette.textSecondary,
                modifier = Modifier.size(17.dp)
            )
        }
        Spacer(modifier = Modifier.width(13.dp))
        Text(
            text = query,
            modifier = Modifier.weight(1f),
            color = palette.textPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    onClick = onRemove
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Remove \"$query\"",
                tint = palette.textTertiary,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

/**
 * A Browse-all tile wearing the four real covers behind its own search, tinted
 * with the category hue and darkened under the name. Until they arrive — or
 * with no connection — the category gradient holds the tile on its own.
 */
@Composable
private fun BrowseTile(
    category: CategoryItem,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.95f)
    val reducedMotion = rememberReducedMotion()
    val shape = RoundedCornerShape(20.dp)
    val collection = remember(category) { browseCollection(category) }
    val state by CollectionEngine.observe(collection.id).collectAsState()
    val tones = category.colors.ifEmpty { listOf(AMAccent, AMAccent) }

    LaunchedEffect(collection.id) {
        CollectionEngine.ensurePreview(collection)
    }

    val artworks = remember(state.tracks) {
        state.tracks.take(CollectionEngine.PREVIEW_SIZE).map { DownloadManager.artworkModel(it) }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(116.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(14.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = 0.25f))
            .clip(shape)
            .background(
                Brush.linearGradient(tones, start = Offset.Zero, end = Offset.Infinite)
            )
            .border(0.6.dp, Color.White.copy(alpha = 0.18f), shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
    ) {
        AnimatedVisibility(
            visible = artworks.isNotEmpty(),
            enter = fadeIn(tween(if (reducedMotion) 0 else 420)),
            exit = fadeOut(tween(if (reducedMotion) 0 else 160)),
            modifier = Modifier.matchParentSize()
        ) {
            AlbumCoverArtwork(
                artworks = artworks,
                isLiked = false,
                modifier = Modifier.fillMaxSize(),
                cornerRadius = 20.dp
            )
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        0f to tones.first().copy(alpha = 0.30f),
                        1f to tones.last().copy(alpha = 0.20f)
                    )
                )
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0.38f to Color.Transparent,
                        0.72f to Color.Black.copy(alpha = 0.42f),
                        1f to Color.Black.copy(alpha = 0.78f)
                    )
                )
        )
        Text(
            text = category.title,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(16.dp),
            color = Color.White,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.2).sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// ──────────────────────────────────────────────────────────────────────────────
// Live suggestions
// ──────────────────────────────────────────────────────────────────────────────
private fun LazyListScope.suggestionsItems(
    query: String,
    suggestions: List<String>,
    recents: List<String>,
    onPick: (String) -> Unit
) {
    item(key = "commit_query", contentType = "commit") {
        SuggestionRow(
            text = query,
            query = query,
            icon = Icons.Rounded.Search,
            emphasis = true,
            onClick = { onPick(query) }
        )
    }
    val matchingRecents = recents
        .filter { it.contains(query, ignoreCase = true) && !it.equals(query, ignoreCase = true) }
        .take(3)
    if (matchingRecents.isNotEmpty()) {
        item(key = "commit_recent", contentType = "commit") {
            SuggestionRow(
                text = matchingRecents.first(),
                query = query,
                icon = Icons.Rounded.History,
                emphasis = false,
                onClick = { onPick(matchingRecents.first()) }
            )
        }
    }
    items(
        suggestions.filterNot { matchingRecents.contains(it) },
        key = { "sugg_$it" },
        contentType = { "suggestion" }
    ) { suggestion ->
        SuggestionRow(
            text = suggestion,
            query = query,
            icon = Icons.Rounded.Search,
            emphasis = false,
            onClick = { onPick(suggestion) }
        )
    }
}

@Composable
private fun SuggestionRow(
    text: String,
    query: String,
    icon: ImageVector,
    emphasis: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.98f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(14.dp))
            .background(if (emphasis) AMAccent.copy(alpha = 0.08f) else Color.Transparent)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (emphasis) AMAccent else palette.textTertiary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = highlightMatch(text, query, AMAccent),
            modifier = Modifier.weight(1f),
            color = if (emphasis) AMAccent else palette.textPrimary,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!emphasis) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = palette.textTertiary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

private fun highlightMatch(text: String, query: String, accent: Color): AnnotatedString =
    buildAnnotatedString {
        val needle = query.trim()
        if (needle.isEmpty()) {
            append(text)
            return@buildAnnotatedString
        }
        val index = text.indexOf(needle, ignoreCase = true)
        if (index < 0) {
            append(text)
            return@buildAnnotatedString
        }
        append(text.substring(0, index))
        withStyle(SpanStyle(color = accent, fontWeight = FontWeight.Bold)) {
            append(text.substring(index, index + needle.length))
        }
        append(text.substring(index + needle.length))
    }

// ──────────────────────────────────────────────────────────────────────────────
// Results
// ──────────────────────────────────────────────────────────────────────────────
@Composable
private fun ResultsTitle(label: String, shown: Int, found: Int, slicesLeft: Boolean) {
    val palette = LocalSangeetColors.current
    Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 4.dp)) {
        Text(
            text = "Results",
            color = palette.textPrimary,
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.6).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            // The count only becomes a total once every slice has been asked for.
            text = when {
                slicesLeft -> "Showing $shown songs for “$label”"
                shown < found -> "Showing $shown of $found songs for “$label”"
                else -> "$found songs for “$label”"
            },
            color = palette.textTertiary,
            fontSize = 13.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * The bottom of the song list: a page of ten more on tap, and once the filter
 * slices are used up an honest end of results instead of another dead button.
 */
@Composable
private fun SearchMoreFooter(
    loading: Boolean,
    failed: Boolean,
    canShowMore: Boolean,
    shown: Int,
    found: Int,
    label: String,
    onClick: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val remaining = found - shown
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        when {
            loading -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(palette.surfaceVariant.copy(alpha = 0.45f))
                        .border(0.6.dp, palette.glassBorder, RoundedCornerShape(22.dp)),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = AMAccent,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Fetching the next songs…",
                        color = palette.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            canShowMore -> {
                val interaction = remember { MutableInteractionSource() }
                val scale = rememberGlassPressScale(interaction, pressedScale = 0.97f)
                val shape = RoundedCornerShape(22.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .clip(shape)
                        .background(palette.surfaceVariant.copy(alpha = 0.55f))
                        .border(0.6.dp, palette.glassBorder, shape)
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            onClick = onClick
                        ),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when {
                            failed -> "Try again"
                            remaining >= SearchSlices.PAGE_SIZE ->
                                "View ${SearchSlices.PAGE_SIZE} more songs"
                            else -> "View more songs"
                        },
                        color = AMAccent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Icon(
                        imageVector = if (failed) Icons.Rounded.Refresh else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = AMAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (!failed) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (remaining > 0) "$remaining more in these results"
                        else "More songs under the same search",
                        color = palette.textTertiary,
                        fontSize = 11.sp
                    )
                }
            }
            else -> {
                Text(
                    text = "That is every song the catalogue returns for “$label”.",
                    color = palette.textTertiary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun SearchTabRow(
    tabs: List<SearchTab>,
    counts: Map<SearchTab, Int>,
    selected: SearchTab,
    onSelect: (SearchTab) -> Unit
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(tabs, key = { "tab_${it.name}" }, contentType = { "tab" }) { tab ->
            SearchTabChip(
                label = tab.label,
                count = counts[tab],
                isSelected = tab == selected,
                onClick = { onSelect(tab) }
            )
        }
    }
}

@Composable
private fun SearchTabChip(
    label: String,
    count: Int?,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.94f)
    val shape = RoundedCornerShape(20.dp)
    val fill by animateColorAsState(
        targetValue = if (isSelected) AMAccentFill else palette.surfaceVariant.copy(alpha = 0.55f),
        animationSpec = tween(200),
        label = "tabFill"
    )

    Box(
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(fill)
            .border(0.6.dp, if (isSelected) Color.Transparent else palette.glassBorder, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 9.dp)
    ) {
        Text(
            text = if (count != null && count > 0) "$label · $count" else label,
            color = if (isSelected) Color.White else palette.textSecondary,
            fontSize = 13.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun SectionRule(
    title: String,
    action: String?,
    onAction: (() -> Unit)?
) {
    val palette = LocalSangeetColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            color = palette.textPrimary,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.2).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (action != null && onAction != null) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = onAction
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = action,
                    color = AMAccent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun TopResultCard(
    song: Song,
    isCurrentSong: Boolean,
    isPlaying: Boolean,
    isFavorite: Boolean,
    onPlay: (Song) -> Unit,
    onFavoriteToggle: (Song) -> Unit,
    onOptionsClick: ((Song) -> Unit)?,
    onOpenAlbum: (String) -> Unit
) {
    val palette = LocalSangeetColors.current
    val reducedMotion = rememberReducedMotion()
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.975f)
    val artShape = RoundedCornerShape(22.dp)
    val facts = buildString {
        if (song.releaseYear > 0) append(song.releaseYear)
        if (song.durationSeconds > 0) {
            if (isNotEmpty()) append(" · ")
            append(formatPlaybackTime(song.durationSeconds * 1000))
        }
        if (song.isOfficialAudio) {
            if (isNotEmpty()) append(" · ")
            append("Official audio")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(26.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = { onPlay(song) }
            )
    ) {
        Text(
            text = "TOP RESULT",
            color = AMAccent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.4.sp
        )
        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .shadow(
                    elevation = 20.dp,
                    shape = artShape,
                    clip = false,
                    ambientColor = Color.Black.copy(alpha = 0.30f),
                    spotColor = Color.Black.copy(alpha = 0.22f)
                )
                .clip(artShape)
                .background(palette.surfaceVariant)
                .border(0.6.dp, Color.White.copy(alpha = if (palette.isDark) 0.12f else 0.45f), artShape)
        ) {
            AsyncImage(
                model = DownloadManager.highResArtworkModel(song),
                contentDescription = song.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.45f to Color.Transparent,
                            1f to Color(0xB3000000)
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        color = Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (song.artist.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = song.artist,
                            color = Color.White.copy(alpha = 0.82f),
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .shadow(10.dp, CircleShape, clip = false)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(palette.accentGradient)),
                    contentAlignment = Alignment.Center
                ) {
                    if (isCurrentSong && isPlaying && !reducedMotion) {
                        EqualizerWaveBars(barColor = Color.White)
                    } else {
                        Icon(
                            imageVector = if (isCurrentSong && isPlaying) {
                                Icons.Rounded.Pause
                            } else {
                                Icons.Rounded.PlayArrow
                            },
                            contentDescription = if (isCurrentSong) "Pause" else "Play ${song.title}",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                if (song.albumName.isNotBlank()) {
                    Text(
                        text = song.albumName,
                        color = palette.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (facts.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = facts,
                        color = palette.textTertiary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            LikeButton(
                checked = isFavorite,
                onToggle = { onFavoriteToggle(song) },
                size = 44.dp,
                iconSize = 21.dp
            )
            if (song.albumId.isNotBlank() && song.albumId.startsWith("MPREb_")) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                            onClick = { onOpenAlbum(song.albumId) }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Album,
                        contentDescription = "Open the album page",
                        tint = palette.textTertiary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            if (onOptionsClick != null) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() },
                            onClick = { onOptionsClick(song) }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More options for ${song.title}",
                        tint = palette.textTertiary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchSongRow(
    song: Song,
    rank: Int,
    isCurrentSong: Boolean,
    isPlaying: Boolean,
    isFavorite: Boolean,
    isDownloaded: Boolean,
    highlight: String,
    onPlay: () -> Unit,
    onFavoriteToggle: () -> Unit,
    onOptionsClick: (() -> Unit)?
) {
    val palette = LocalSangeetColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.985f)
    val rowShape = RoundedCornerShape(16.dp)
    val tint by animateColorAsState(
        targetValue = if (isCurrentSong) AMAccent.copy(alpha = 0.10f) else Color.Transparent,
        animationSpec = tween(240),
        label = "searchRowTint"
    )
    val duration = if (song.durationSeconds > 0) {
        formatPlaybackTime(song.durationSeconds * 1000)
    } else {
        null
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(rowShape)
            .background(tint)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onPlay
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (rank > 0) {
            Text(
                text = "$rank",
                color = if (isCurrentSong) AMAccent else palette.textTertiary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.width(24.dp)
            )
        }
        Box(
            modifier = Modifier
                .size(52.dp)
                .shadow(8.dp, RoundedCornerShape(13.dp), clip = false)
                .clip(RoundedCornerShape(13.dp))
                .background(palette.surfaceVariant)
                .border(0.5.dp, palette.glassBorder, RoundedCornerShape(13.dp))
        ) {
            AsyncImage(
                model = DownloadManager.artworkModel(song),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            if (isCurrentSong && isPlaying) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x66000000)),
                    contentAlignment = Alignment.Center
                ) {
                    EqualizerWaveBars(barColor = Color.White)
                }
            }
        }
        Spacer(modifier = Modifier.width(13.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = highlightMatch(song.title, highlight, AMAccent),
                color = if (isCurrentSong) AMAccent else palette.textPrimary,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = song.artist,
                    modifier = Modifier.weight(1f, fill = false),
                    color = palette.textSecondary,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isDownloaded) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(AMAccent.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Offline",
                            color = AMAccent,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.3.sp
                        )
                    }
                }
            }
        }
        if (duration != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = duration,
                color = palette.textTertiary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        LikeButton(
            checked = isFavorite,
            onToggle = onFavoriteToggle,
            size = 42.dp,
            iconSize = 19.dp
        )
        if (onOptionsClick != null) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() },
                        onClick = onOptionsClick
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "More options for ${song.title}",
                    tint = palette.textTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun ArtistResultRow(
    group: ArtistGroup,
    onClick: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.98f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .shadow(8.dp, CircleShape, clip = false)
                .clip(CircleShape)
                .background(palette.surfaceVariant)
                .border(0.5.dp, palette.glassBorder, CircleShape)
        ) {
            AsyncImage(
                model = DownloadManager.artworkModel(group.songs.first()),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = group.name,
                color = palette.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${group.songs.size} in these results",
                color = palette.textTertiary,
                fontSize = 12.sp,
                maxLines = 1
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = "Search everything by ${group.name}",
            tint = palette.textTertiary,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun AlbumResultRow(
    group: AlbumGroup,
    onClick: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.98f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .shadow(8.dp, RoundedCornerShape(13.dp), clip = false)
                .clip(RoundedCornerShape(13.dp))
                .background(palette.surfaceVariant)
                .border(0.5.dp, palette.glassBorder, RoundedCornerShape(13.dp))
        ) {
            AsyncImage(
                model = albumArtwork(group),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = group.name,
                color = palette.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = albumCaption(group),
                color = palette.textTertiary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = "Open ${group.name}",
            tint = palette.textTertiary,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun ArtistResultTile(
    group: ArtistGroup,
    onClick: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.95f)

    Column(
        modifier = Modifier
            .width(96.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .shadow(10.dp, CircleShape, clip = false)
                .clip(CircleShape)
                .background(palette.surfaceVariant)
                .border(0.5.dp, palette.glassBorder, CircleShape)
        ) {
            AsyncImage(
                model = DownloadManager.artworkModel(group.songs.first()),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
        Spacer(modifier = Modifier.height(9.dp))
        Text(
            text = group.name,
            color = palette.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "${group.songs.size} in results",
            color = palette.textTertiary,
            fontSize = 11.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun AlbumResultTile(
    group: AlbumGroup,
    onClick: () -> Unit
) {
    val palette = LocalSangeetColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberGlassPressScale(interaction, pressedScale = 0.95f)
    val artShape = RoundedCornerShape(14.dp)

    Column(
        modifier = Modifier
            .width(132.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(16.dp))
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
                .shadow(11.dp, artShape, clip = false)
                .clip(artShape)
                .background(palette.surfaceVariant)
                .border(0.5.dp, palette.glassBorder, artShape)
        ) {
            AsyncImage(
                model = albumArtwork(group),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = group.name,
            color = palette.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = albumCaption(group),
            color = palette.textTertiary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SearchEmptyState(
    label: String,
    isOnline: Boolean,
    recents: List<String>,
    onPickRecent: (String) -> Unit,
    onBrowse: (String, String) -> Unit
) {
    val palette = LocalSangeetColors.current
    GlassBox(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 24.dp),
        cornerRadius = 26.dp,
        tone = GlassTone.Regular
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .clip(CircleShape)
                    .background(palette.surfaceVariant.copy(alpha = 0.6f))
                    .border(0.6.dp, palette.glassBorder, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isOnline) Icons.Rounded.Search else Icons.Rounded.CloudOff,
                    contentDescription = null,
                    tint = palette.textSecondary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = if (isOnline) {
                    "Nothing found for \"$label\""
                } else {
                    "Nothing downloaded matches \"$label\""
                },
                color = palette.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (isOnline) {
                    "Try another spelling, an artist name, or start from a category."
                } else {
                    "Go online to search the full catalogue. Downloaded songs still play here."
                },
                color = palette.textTertiary,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center
            )

            if (isOnline && recents.isNotEmpty()) {
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = "OR TRY",
                    color = palette.textTertiary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                recents.take(4).forEach { query ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.surfaceVariant.copy(alpha = 0.45f))
                            .clickable { onPickRecent(query) }
                            .padding(horizontal = 14.dp, vertical = 11.dp)
                    ) {
                        Text(
                            text = query,
                            color = palette.textPrimary,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        CategoryItem("Bollywood", "latest bollywood songs", emptyList(), "bollywood_now"),
                        CategoryItem("Punjabi", "punjabi top 50 songs", emptyList(), "punjabi_top_50"),
                        CategoryItem("Chill", "chill acoustic lofi songs", emptyList(), "chill")
                    ).forEach { cat ->
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.surfaceVariant.copy(alpha = 0.45f))
                                .clickable { onBrowse(cat.title, cat.query) }
                                .padding(horizontal = 14.dp, vertical = 9.dp)
                        ) {
                            Text(
                                text = cat.title,
                                color = palette.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

// ──────────────────────────────────────────────────────────────────────────────
// Behaviour helpers
// ──────────────────────────────────────────────────────────────────────────────
private fun enqueueAll(songs: List<Song>, context: android.content.Context) {
    val added = DownloadManager.enqueueAll(songs)
    val message = when {
        added > 0 && NetworkMonitor.isOnlineNow() ->
            "Downloading $added song${if (added == 1) "" else "s"}"
        added > 0 ->
            "Queued $added song${if (added == 1) "" else "s"} · downloads when online"
        songs.all { DownloadManager.isDownloaded(it.id) } -> "All results are downloaded"
        else -> "Downloads already in progress"
    }
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}

private fun localMatches(query: String, pool: List<Song>): List<Song> {
    val needle = query.trim().lowercase()
    if (needle.isEmpty()) return emptyList()
    return pool.filter {
        it.title.lowercase().contains(needle) ||
            it.artist.lowercase().contains(needle) ||
            it.albumName.lowercase().contains(needle)
    }.distinctBy { it.id }
}

private fun groupArtists(songs: List<Song>): List<ArtistGroup> =
    songs.filter { it.artist.isNotBlank() }
        .groupBy { it.artist.trim() }
        .map { (name, tracks) -> ArtistGroup(name, tracks) }
        .sortedWith(
            compareByDescending<ArtistGroup> { it.songs.size }
                .thenByDescending { group -> group.songs.maxOfOrNull { it.playCount } ?: 0L }
        )

private fun groupAlbums(songs: List<Song>): List<AlbumGroup> =
    songs.filter { it.albumName.isNotBlank() }
        .groupBy { it.albumName.trim() }
        .map { (name, tracks) ->
            AlbumGroup(
                name = name,
                albumId = tracks.firstOrNull { it.albumId.isNotBlank() }?.albumId.orEmpty(),
                artist = tracks.firstOrNull { it.artist.isNotBlank() }?.artist.orEmpty(),
                songs = tracks
            )
        }
        .sortedByDescending { it.songs.size }

/**
 * The source's own album pages first, because they matched the query *as*
 * albums, then the albums implied by the song rows. A live album that the song
 * page already carries keeps those tracks, so its artwork and count come from
 * what is really on screen rather than from a label.
 */
private fun mergeAlbumGroups(live: List<AlbumHit>, derived: List<AlbumGroup>): List<AlbumGroup> {
    val merged = live.map { hit ->
        AlbumGroup(
            name = hit.title,
            albumId = hit.id,
            artist = hit.artist,
            songs = derived.firstOrNull { it.albumId == hit.id }?.songs.orEmpty(),
            thumbnailUrl = hit.thumbnailUrl,
            kind = hit.kind,
            year = hit.year
        )
    }.toMutableList()
    val seenIds = live.mapTo(HashSet()) { it.id }
    val seenNames = live.mapTo(HashSet()) { it.title.trim().lowercase() }
    derived.forEach { group ->
        val name = group.name.trim().lowercase()
        if (group.albumId in seenIds || name in seenNames) return@forEach
        if (group.albumId.isNotBlank()) seenIds += group.albumId
        seenNames += name
        merged += group
    }
    return merged
}

/** Local file when the album is already on device, otherwise the cover the source sent. */
private fun albumArtwork(group: AlbumGroup): Any? =
    group.songs.firstOrNull()?.let { DownloadManager.artworkModel(it) }
        ?: group.thumbnailUrl.ifBlank { null }

/** Artist, then whatever the source actually said about the album. */
private fun albumCaption(group: AlbumGroup): String = buildString {
    if (group.artist.isNotBlank()) append(group.artist)
    val detail = when {
        group.songs.size > 1 -> "${group.songs.size} songs here"
        else -> listOf(
            group.kind.takeIf { it.isNotBlank() },
            group.year.takeIf { it > 0 }?.toString()
        ).filterNotNull().joinToString(" · ")
    }
    if (detail.isNotBlank()) {
        if (isNotEmpty()) append(" · ")
        append(detail)
    }
}

private fun browseCategories(): List<CategoryItem> = listOf(
    CategoryItem("Bollywood", "latest bollywood songs", listOf(Color(0xFF1E40AF), Color(0xFF38BDF8)), "bollywood_now"),
    CategoryItem("Pop", "global pop chartbusters", listOf(Color(0xFF0284C7), Color(0xFF2563EB)), "english_pop"),
    CategoryItem("Hip-Hop", "hip hop rap trending", listOf(Color(0xFF3B0764), Color(0xFF2563EB)), "hip_hop"),
    CategoryItem("Punjabi", "punjabi top 50 songs", listOf(Color(0xFF0F766E), Color(0xFF2DD4BF)), "punjabi_top_50"),
    CategoryItem("Charts", "top 50 global charts", listOf(Color(0xFF0F766E), Color(0xFF34D399)), "india_top_100"),
    CategoryItem("Dance & EDM", "electronic dance festival hits", listOf(Color(0xFF4C1D95), Color(0xFF2563EB)), "browse_dance_edm"),
    CategoryItem("Chill", "chill acoustic lofi songs", listOf(Color(0xFF4CA1AF), Color(0xFF2C3E50)), "chill"),
    CategoryItem("Rock", "rock classics and modern rock", listOf(Color(0xFF1F2937), Color(0xFF4B5563)), "rock"),
    CategoryItem("Romance", "romantic hindi love songs", listOf(Color(0xFF4338CA), Color(0xFF818CF8)), "romance"),
    CategoryItem("Focus", "ambient focus instrumental", listOf(Color(0xFF1D2671), Color(0xFF2E5BFF)), "late_night"),
    CategoryItem("Indie", "indian indie hits", listOf(Color(0xFF0E7490), Color(0xFF22D3EE)), "browse_indie"),
    CategoryItem("Devotional", "bhajan mantra devotional", listOf(Color(0xFF7C2D12), Color(0xFFF59E0B)), "browse_devotional")
)

/**
 * The collection a tile wears. Eight of them already exist as editorial
 * collections, so their covers arrive from the cache the Albums page fills;
 * the rest get a preview built from the tile's own query, which the engine
 * caches under the same key.
 */
private fun browseCollection(category: CategoryItem): ChartCollection =
    ChartCollections.byId(category.collectionId) ?: ChartCollection(
        id = category.collectionId,
        title = category.title,
        subtitle = category.title,
        group = CollectionGroup.MOODS,
        queries = listOf(category.query),
        targetTracks = CollectionEngine.PREVIEW_SIZE
    )
