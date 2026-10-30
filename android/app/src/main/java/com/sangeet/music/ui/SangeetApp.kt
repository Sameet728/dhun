package com.sangeet.music.ui

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.sangeet.music.collection.ChartCollection
import com.sangeet.music.data.LibraryStore
import com.sangeet.music.download.DownloadNotifier
import com.sangeet.music.model.Song
import com.sangeet.music.player.PlayerManager
import com.sangeet.music.ui.components.AMNavDrawerContent
import com.sangeet.music.ui.components.AddToAlbumSheet
import com.sangeet.music.ui.components.FloatingNavBar
import com.sangeet.music.ui.components.LiquidGlassBackdrop
import com.sangeet.music.ui.components.LyricsScreen
import com.sangeet.music.ui.components.NavScrollState
import com.sangeet.music.ui.components.NowPlayingSurface
import com.sangeet.music.ui.components.SongOptionsMenuSheet
import com.sangeet.music.ui.components.UpNextSheet
import com.sangeet.music.ui.components.rememberReducedMotion
import com.sangeet.music.ui.settings.AMSettingsSheet
import com.sangeet.music.ui.settings.SettingsPage
import com.sangeet.music.ui.theme.LocalSangeetColors
import kotlinx.coroutines.launch

enum class Screen { LISTEN_NOW, ALBUMS, LIBRARY, SEARCH }

@Composable
fun SangeetApp() {
    var currentScreen by remember { mutableStateOf(Screen.LISTEN_NOW) }
    var settingsPage by remember { mutableStateOf<SettingsPage?>(null) }
    var settingsInitialPage by remember { mutableStateOf(SettingsPage.ROOT) }
    var isQueueOpen by remember { mutableStateOf(false) }
    var songForOptions by remember { mutableStateOf<Song?>(null) }
    var optionsAlbumId by remember { mutableStateOf<String?>(null) }
    var addToAlbumSong by remember { mutableStateOf<Song?>(null) }
    var lyricsSong by remember { mutableStateOf<Song?>(null) }
    var activeSearchQuery by remember { mutableStateOf("") }
    var isPlayerOpen by remember { mutableStateOf(false) }
    var libraryTab by remember { mutableStateOf(LibraryTab.SONGS) }
    var openAlbumId by remember { mutableStateOf<String?>(null) }
    var openCollection by remember { mutableStateOf<ChartCollection?>(null) }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val palette = LocalSangeetColors.current
    val reducedMotion = rememberReducedMotion()
    val expansion = remember { Animatable(0f) }
    val density = LocalDensity.current
    val navScrollState = remember(density) { NavScrollState(density) }
    val saveableStateHolder = rememberSaveableStateHolder()

    val currentSong by PlayerManager.currentSong.collectAsState()
    val isPlaying by PlayerManager.isPlaying.collectAsState()
    val isLoading by PlayerManager.isLoading.collectAsState()
    val imeInsets = WindowInsets.ime
    val imeVisible by remember(imeInsets, density) {
        derivedStateOf { imeInsets.getBottom(density) > 0 }
    }

    LaunchedEffect(Unit) {
        snapshotFlow { expansion.value > 0.5f }.collect { isPlayerOpen = it }
    }

    // A destination change or a collapsed player always restores the bar.
    LaunchedEffect(currentScreen) {
        navScrollState.reset()
        if (currentScreen != Screen.SEARCH) activeSearchQuery = ""
    }
    LaunchedEffect(isPlayerOpen) { if (!isPlayerOpen) navScrollState.reset() }

    // Tapping the download notification should land on the list it is reporting.
    val downloadsRequests by DownloadNotifier.openDownloads.collectAsState()
    LaunchedEffect(downloadsRequests) {
        if (downloadsRequests == 0) return@LaunchedEffect
        settingsPage = null
        openAlbumId = null
        currentScreen = Screen.LIBRARY
        libraryTab = LibraryTab.DOWNLOADS
    }

    fun openPlayer() {
        scope.launch {
            if (reducedMotion) {
                expansion.snapTo(1f)
            } else {
                expansion.animateTo(
                    1f,
                    spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow)
                )
            }
        }
    }

    fun closePlayer() {
        scope.launch {
            if (reducedMotion) {
                expansion.snapTo(0f)
            } else {
                expansion.animateTo(
                    0f,
                    spring(dampingRatio = 0.92f, stiffness = Spring.StiffnessMediumLow)
                )
            }
        }
    }

    fun openSettings(page: SettingsPage) {
        settingsInitialPage = page
        settingsPage = page
    }

    fun openSongOptions(song: Song, albumId: String? = null) {
        optionsAlbumId = albumId
        songForOptions = song
    }

    fun searchArtist(artist: String) {
        activeSearchQuery = artist
        currentScreen = Screen.SEARCH
        closePlayer()
    }

    fun openSearch() {
        activeSearchQuery = ""
        currentScreen = Screen.SEARCH
        closePlayer()
    }

    fun openHome() {
        currentScreen = Screen.LISTEN_NOW
    }

    BackHandler(
        enabled = songForOptions != null || addToAlbumSong != null || lyricsSong != null ||
            isQueueOpen || settingsPage != null || drawerState.isOpen || openAlbumId != null ||
            openCollection != null || isPlayerOpen || currentScreen != Screen.LISTEN_NOW
    ) {
        when {
            songForOptions != null -> {
                songForOptions = null
                optionsAlbumId = null
            }
            addToAlbumSong != null -> addToAlbumSong = null
            lyricsSong != null -> lyricsSong = null
            isQueueOpen -> isQueueOpen = false
            settingsPage != null -> settingsPage = null
            drawerState.isOpen -> scope.launch { drawerState.close() }
            openCollection != null -> openCollection = null
            openAlbumId != null -> openAlbumId = null
            isPlayerOpen -> closePlayer()
            currentScreen != Screen.LISTEN_NOW -> currentScreen = Screen.LISTEN_NOW
        }
    }

    // Modal layers darken the live app behind them. Runtime blur of the whole
    // screen was removed: it forced a full-surface redraw on every frame.
    val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    ModalNavigationDrawer(
        drawerState = drawerState,
        scrimColor = Color.Black.copy(alpha = if (palette.isDark) 0.38f else 0.22f),
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = Color.Transparent,
                drawerContentColor = palette.textPrimary,
                drawerShape = RoundedCornerShape(topEnd = 30.dp, bottomEnd = 30.dp),
                drawerTonalElevation = 0.dp,
                windowInsets = WindowInsets(0, 0, 0, 0)
            ) {
                AMNavDrawerContent(
                    currentScreen = currentScreen,
                    onNavigate = { currentScreen = it },
                    onOpenLikedSongs = {
                        currentScreen = Screen.LIBRARY
                        libraryTab = LibraryTab.ALBUMS
                        openAlbumId = LibraryStore.LIKED_ALBUM_ID
                    },
                    onOpenDownloads = {
                        currentScreen = Screen.LIBRARY
                        libraryTab = LibraryTab.DOWNLOADS
                    },
                    onOpenSettings = { openSettings(it) },
                    onCloseDrawer = { scope.launch { drawerState.close() } }
                )
            }
        }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            LiquidGlassBackdrop(modifier = Modifier.fillMaxSize())

            Box(modifier = Modifier.fillMaxSize()) {
                AnimatedContent(
                    targetState = currentScreen,
                    transitionSpec = {
                        if (reducedMotion) {
                            fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        } else {
                            // Alpha and a short rise only, and the outgoing page
                            // is gone in 90ms. Scaling a screen re-rasterises it
                            // every frame, and the two pages drawn at once is
                            // what turned the tab switch into a stutter.
                            (
                                fadeIn(tween(170)) +
                                    slideInVertically(tween(250, easing = FastOutSlowInEasing)) { it / 20 }
                                ) togetherWith
                                fadeOut(tween(90))
                        }
                    },
                    label = "screenSwitch"
                ) { screen ->
                    saveableStateHolder.SaveableStateProvider(screen.name) {
                        when (screen) {
                            Screen.LISTEN_NOW -> ListenNowScreen(
                                onMenuClick = { scope.launch { drawerState.open() } },
                                onHomeClick = { openHome() },
                                onSearchClick = { openSearch() },
                                onExpandPlayer = { openPlayer() },
                                onSearchArtist = { artist -> searchArtist(artist) },
                                onOptionsClick = { openSongOptions(it) },
                                navScrollState = navScrollState
                            )
                            Screen.ALBUMS -> AlbumsScreen(
                                onMenuClick = { scope.launch { drawerState.open() } },
                                onHomeClick = { openHome() },
                                onSearchClick = { openSearch() },
                                onExpandPlayer = { openPlayer() },
                                onOpenCollection = { openCollection = it },
                                navScrollState = navScrollState
                            )
                            Screen.LIBRARY -> LibraryScreen(
                                onMenuClick = { scope.launch { drawerState.open() } },
                                onHomeClick = { openHome() },
                                onSearchClick = { openSearch() },
                                onExpandPlayer = { openPlayer() },
                                onOptionsClick = { openSongOptions(it) },
                                navScrollState = navScrollState,
                                selectedTab = libraryTab,
                                onTabSelected = { libraryTab = it },
                                onOpenAlbum = { openAlbumId = it }
                            )
                            Screen.SEARCH -> SearchScreen(
                                onMenuClick = { scope.launch { drawerState.open() } },
                                onHomeClick = { openHome() },
                                onExpandPlayer = { openPlayer() },
                                initialQuery = activeSearchQuery,
                                onOptionsClick = { openSongOptions(it) },
                                onOpenAlbum = { openAlbumId = it },
                                navScrollState = navScrollState
                            )
                        }
                    }
                }

                FloatingNavBar(
                    currentScreen = currentScreen,
                    expansion = { expansion.value },
                    dockProgress = { navScrollState.progress },
                    imeVisible = imeVisible,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    onScreenSelected = { currentScreen = it }
                )

                NowPlayingSurface(
                    song = currentSong,
                    isPlaying = isPlaying,
                    isLoading = isLoading,
                    expansion = expansion,
                    dockProgress = { navScrollState.progress },
                    onExpand = { openPlayer() },
                    onCollapse = { closePlayer() },
                    onTogglePlay = { PlayerManager.togglePlayPause() },
                    onNext = { PlayerManager.playNext(userInitiated = true) },
                    onPrevious = { PlayerManager.playPrevious(userInitiated = true) },
                    onSeek = { PlayerManager.seekTo(it) },
                    onOptionsClick = { songForOptions = it },
                    onLyricsClick = { lyricsSong = it },
                    onQueueClick = { isQueueOpen = true }
                )
            }

            if (settingsPage != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Color.Black.copy(
                                alpha = when {
                                    canBlur && palette.isDark -> 0.20f
                                    canBlur -> 0.08f
                                    palette.isDark -> 0.48f
                                    else -> 0.30f
                                }
                            )
                        )
                )
            }

            AnimatedVisibility(
                visible = settingsPage != null,
                enter = slideInVertically(
                    initialOffsetY = { it },
                    animationSpec = if (reducedMotion) {
                        tween(0)
                    } else {
                        spring(dampingRatio = 0.88f, stiffness = 360f)
                    }
                ) + fadeIn(tween(if (reducedMotion) 0 else 200, easing = FastOutSlowInEasing)),
                exit = slideOutVertically(
                    targetOffsetY = { it },
                    animationSpec = tween(if (reducedMotion) 0 else 260, easing = FastOutSlowInEasing)
                ) + fadeOut(tween(if (reducedMotion) 0 else 180))
            ) {
                AMSettingsSheet(
                    initialPage = settingsInitialPage,
                    onDismiss = { settingsPage = null },
                    onManageDownloads = {
                        settingsPage = null
                        currentScreen = Screen.LIBRARY
                        libraryTab = LibraryTab.DOWNLOADS
                    }
                )
            }

            openCollection?.let { collection ->
                CollectionDetailScreen(
                    collection = collection,
                    onBack = {
                        openCollection = null
                        optionsAlbumId = null
                    },
                    onExpandPlayer = { openPlayer() },
                    onOptionsClick = { song -> openSongOptions(song) }
                )
            }

            openAlbumId?.let { albumId ->
                AlbumDetailScreen(
                    albumId = albumId,
                    onBack = {
                        openAlbumId = null
                        optionsAlbumId = null
                    },
                    onExpandPlayer = { openPlayer() },
                    onOptionsClick = { song -> openSongOptions(song, albumId) }
                )
            }
        }
    }

    if (isQueueOpen) {
        UpNextSheet(onDismiss = { isQueueOpen = false })
    }

    val lyricsOpen = lyricsSong != null
    var lastLyricsSong by remember { mutableStateOf<Song?>(null) }
    LaunchedEffect(lyricsSong) {
        lyricsSong?.let { lastLyricsSong = it }
    }
    AnimatedVisibility(
        visible = lyricsOpen,
        enter = slideInVertically(
            initialOffsetY = { it },
            animationSpec = if (reducedMotion) {
                tween(0)
            } else {
                spring(dampingRatio = 0.9f, stiffness = 320f)
            }
        ) + fadeIn(tween(if (reducedMotion) 0 else 200, easing = FastOutSlowInEasing)),
        exit = slideOutVertically(
            targetOffsetY = { it },
            animationSpec = tween(if (reducedMotion) 0 else 300, easing = FastOutSlowInEasing)
        ) + fadeOut(tween(if (reducedMotion) 0 else 180))
    ) {
        (lyricsSong ?: lastLyricsSong)?.let { song ->
            LyricsScreen(song = song, onDismiss = { lyricsSong = null })
        }
    }

    songForOptions?.let { song ->
        SongOptionsMenuSheet(
            song = song,
            onDismiss = {
                songForOptions = null
                optionsAlbumId = null
            },
            onSearchArtist = { artistName ->
                songForOptions = null
                optionsAlbumId = null
                searchArtist(artistName)
            },
            onAddToAlbum = { target ->
                songForOptions = null
                optionsAlbumId = null
                addToAlbumSong = target
            },
            removeFromAlbumId = optionsAlbumId,
            removeFromAlbumName = optionsAlbumId?.let { LibraryStore.albumById(it)?.name }
        )
    }

    addToAlbumSong?.let { song ->
        AddToAlbumSheet(
            song = song,
            onDismiss = { addToAlbumSong = null }
        )
    }
}
