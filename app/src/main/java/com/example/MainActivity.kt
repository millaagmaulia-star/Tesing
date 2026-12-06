package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.MediaTrack
import com.example.ui.components.AddToPlaylistSheet
import com.example.ui.components.CreatePlaylistDialog
import com.example.ui.components.DownloadFormatSheet
import com.example.ui.components.DynamicMeshBackground
import com.example.ui.components.GenrePreferencesSheet
import com.example.ui.components.MiniPlayerBar
import com.example.ui.screens.AnimatedSplashScreen
import com.example.ui.screens.EqualizerBottomSheet
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.NowPlayingScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AuraPlayTheme
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SubtleGlassBorder
import com.example.ui.viewmodel.AuraPlayViewModel
import com.example.ui.viewmodel.UiState

private enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    BERANDA("Beranda", Icons.Rounded.Home, Icons.Outlined.Home),
    SEARCH("Search", Icons.Rounded.Search, Icons.Outlined.Search),
    PERPUSTAKAAN("Perpustakaan", Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic),
    PENGATURAN("Pengaturan", Icons.Rounded.Settings, Icons.Outlined.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AuraPlayTheme {
                val viewModel: AuraPlayViewModel = viewModel(factory = AuraPlayViewModel.Factory)
                var showSplash by remember { mutableStateOf(true) }

                Crossfade(
                    targetState = showSplash,
                    animationSpec = tween(durationMillis = 550),
                    label = "splash_to_main"
                ) { isSplashVisible ->
                    if (isSplashVisible) {
                        AnimatedSplashScreen(
                            onInitBackground = { viewModel.initializeStreamingEngine() },
                            onSplashFinished = { showSplash = false }
                        )
                    } else {
                        AuraPlayMainContent(viewModel = viewModel)
                    }
                }
            }
        }
    }
}

@Composable
private fun AuraPlayMainContent(viewModel: AuraPlayViewModel) {
    val allTracks by viewModel.allTracks.collectAsStateWithLifecycle()
    val unfilteredTracks by viewModel.allMergedTracksUnfiltered.collectAsStateWithLifecycle()
    val recommendations by viewModel.recommendations.collectAsStateWithLifecycle()
    val youtubeTrendingTracks by viewModel.youtubeTrendingTracks.collectAsStateWithLifecycle()
    val youtubeSearchResults by viewModel.youtubeSearchResults.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchFilter by viewModel.searchFilter.collectAsStateWithLifecycle()
    val searchSuggestions by viewModel.searchSuggestions.collectAsStateWithLifecycle()
    val searchHistory by viewModel.searchHistory.collectAsStateWithLifecycle()
    val isSearchingYouTube by viewModel.isSearchingYouTube.collectAsStateWithLifecycle()
    val isLoadingMoreSearch by viewModel.isLoadingMoreSearch.collectAsStateWithLifecycle()
    val hasNextSearchPage by viewModel.hasNextSearchPage.collectAsStateWithLifecycle()
    val isLoadingTrending by viewModel.isLoadingTrending.collectAsStateWithLifecycle()
    val hasActiveSearch by viewModel.hasActiveSearch.collectAsStateWithLifecycle()
    val youtubeError by viewModel.youtubeError.collectAsStateWithLifecycle()
    val playlistsState by viewModel.playlistsState.collectAsStateWithLifecycle()
    val syncPrefs by viewModel.syncPreferences.collectAsStateWithLifecycle()
    val offlineMap by viewModel.offlineTracksMap.collectAsStateWithLifecycle()
    val downloadProgress by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val offlineModeEnabled by viewModel.offlineModeEnabled.collectAsStateWithLifecycle()
    val hasMediaPermissions by viewModel.hasMediaPermissions.collectAsStateWithLifecycle()
    val hasPromptedPermissions by viewModel.hasPromptedPermissions.collectAsStateWithLifecycle()
    val palette by viewModel.paletteColors.collectAsStateWithLifecycle()
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val player by viewModel.playbackController.player.collectAsStateWithLifecycle()
    val eqState by viewModel.equalizerState.collectAsStateWithLifecycle()
    val isNowPlayingExpanded by viewModel.isNowPlayingExpanded.collectAsStateWithLifecycle()
    val isFullscreenVideo by viewModel.isFullscreenVideo.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    val permissionsToRequest = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_AUDIO,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.POST_NOTIFICATIONS
            )
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshLocalMedia()
    }

    LaunchedEffect(hasPromptedPermissions, hasMediaPermissions) {
        if (!hasPromptedPermissions && !hasMediaPermissions) {
            viewModel.markPermissionsPrompted()
            runCatching {
                permissionLauncher.launch(permissionsToRequest)
            }
        }
    }

    val animatedAccent by animateColorAsState(
        targetValue = palette.vibrant,
        animationSpec = tween(700),
        label = "main_accent"
    )

    var currentTab by remember { mutableStateOf(MainTab.BERANDA) }
    var trackForPlaylistSheet by remember { mutableStateOf<MediaTrack?>(null) }
    var trackForDownloadFormatSheet by remember { mutableStateOf<MediaTrack?>(null) }
    var showCreatePlaylistWithTrack by remember { mutableStateOf<MediaTrack?>(null) }
    var showGenrePrefs by remember { mutableStateOf(false) }
    var showEqualizerSheet by remember { mutableStateOf(false) }

    val handleDownloadAction: (MediaTrack) -> Unit = { target ->
        if (offlineMap[target.id]?.status == "COMPLETED") {
            viewModel.removeOfflineTrack(target)
        } else {
            trackForDownloadFormatSheet = target
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    LaunchedEffect(playerState.playbackError) {
        val err = playerState.playbackError
        if (err != null) {
            snackbarHostState.showSnackbar(err)
            viewModel.playbackController.clearError()
        }
    }

    val favoriteIds = remember(syncPrefs.favoriteTrackIds) { syncPrefs.favoriteTrackIds.toSet() }
    val playlistsList = (playlistsState as? UiState.Success)?.data.orEmpty()

    AuraPlayTheme(
        vibrantAccent = animatedAccent,
        darkMutedSurface = palette.darkMuted
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            DynamicMeshBackground(
                vibrantColor = palette.vibrant,
                darkMutedColor = palette.darkMuted,
                accentGlow = palette.accentGlow
            )

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isWideScreen = maxWidth >= 640.dp

                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    bottomBar = {
                        if (!isWideScreen && !isNowPlayingExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                            ) {
                                MiniPlayerBar(
                                    playerState = playerState,
                                    palette = palette,
                                    onOpenNowPlaying = { viewModel.openNowPlaying() },
                                    onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                                    onNext = { viewModel.playbackController.skipNext() }
                                )
                                GlassBottomNavigationBar(
                                    currentTab = currentTab,
                                    accentColor = animatedAccent,
                                    onSelectTab = { currentTab = it }
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .padding(innerPadding)
                    ) {
                        if (isWideScreen) {
                            NavigationRail(
                                containerColor = Color.Black.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxHeight()
                            ) {
                                MainTab.entries.forEach { tab ->
                                    val selected = tab == currentTab
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { currentTab = tab },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = tab.label,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        colors = NavigationRailItemDefaults.colors(
                                            selectedIconColor = animatedAccent,
                                            selectedTextColor = PureWhite,
                                            indicatorColor = animatedAccent.copy(alpha = 0.22f),
                                            unselectedIconColor = PureWhite.copy(alpha = 0.6f),
                                            unselectedTextColor = PureWhite.copy(alpha = 0.6f)
                                        )
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            when (currentTab) {
                                MainTab.BERANDA -> HomeScreen(
                                    tracks = allTracks,
                                    recommendations = recommendations,
                                    youtubeTrendingTracks = youtubeTrendingTracks,
                                    isLoadingTrending = isLoadingTrending,
                                    currentTrackId = playerState.currentTrack?.id,
                                    favoriteIds = favoriteIds,
                                    offlineMap = offlineMap,
                                    downloadProgress = downloadProgress,
                                    offlineModeEnabled = offlineModeEnabled,
                                    accentColor = animatedAccent,
                                    onOpenSearchTab = { currentTab = MainTab.SEARCH },
                                    onRefreshTrending = { viewModel.loadYouTubeTrending() },
                                    onPlayTrack = { track, queue, startInVideo ->
                                        viewModel.playTrack(track, queue, startInVideo)
                                        if (startInVideo || (track.isYouTube && track.hasVideo)) {
                                            viewModel.openNowPlaying()
                                        }
                                    },
                                    onToggleFavorite = { viewModel.toggleFavorite(it) },
                                    onToggleDownload = handleDownloadAction,
                                    onAddToPlaylist = { trackForPlaylistSheet = it },
                                    onOpenGenrePreferences = { showGenrePrefs = true },
                                    onOpenAudioEffects = { showEqualizerSheet = true },
                                    onToggleOfflineMode = { viewModel.toggleOfflineMode(it) }
                                )

                                MainTab.SEARCH -> SearchScreen(
                                    searchQuery = searchQuery,
                                    selectedFilter = searchFilter,
                                    searchSuggestions = searchSuggestions,
                                    searchHistory = searchHistory,
                                    searchResults = youtubeSearchResults,
                                    isSearching = isSearchingYouTube,
                                    isLoadingMore = isLoadingMoreSearch,
                                    hasNextPage = hasNextSearchPage,
                                    hasActiveSearch = hasActiveSearch,
                                    searchError = youtubeError,
                                    currentTrackId = playerState.currentTrack?.id,
                                    isPlaying = playerState.isPlaying,
                                    favoriteIds = favoriteIds,
                                    offlineMap = offlineMap,
                                    accentColor = animatedAccent,
                                    onQueryChanged = { viewModel.onSearchQueryChanged(it) },
                                    onSelectFilter = { viewModel.onSelectSearchFilter(it) },
                                    onSubmitSearch = { viewModel.submitYouTubeSearch(it) },
                                    onLoadMore = { viewModel.loadMoreSearchResults() },
                                    onClearSearch = { viewModel.clearYouTubeSearch() },
                                    onRemoveHistoryItem = { viewModel.removeSearchHistoryItem(it) },
                                    onClearHistory = { viewModel.clearSearchHistory() },
                                    onPlayTrack = { track, queue, startInVideo ->
                                        viewModel.playTrack(track, queue, startInVideo)
                                        if (startInVideo || (track.isYouTube && track.hasVideo)) {
                                            viewModel.openNowPlaying()
                                        }
                                    },
                                    onPlayNext = { viewModel.enqueueTrackNext(it) },
                                    onToggleFavorite = { viewModel.toggleFavorite(it) },
                                    onToggleDownload = handleDownloadAction,
                                    onAddToPlaylist = { trackForPlaylistSheet = it }
                                )

                                MainTab.PERPUSTAKAAN -> LibraryScreen(
                                    allTracks = unfilteredTracks,
                                    offlineTracksMap = offlineMap,
                                    downloadProgress = downloadProgress,
                                    favoriteIds = favoriteIds,
                                    playlistsState = playlistsState,
                                    eqState = eqState,
                                    currentTrackId = playerState.currentTrack?.id,
                                    offlineModeEnabled = offlineModeEnabled,
                                    hasMediaPermissions = hasMediaPermissions,
                                    accentColor = animatedAccent,
                                    onToggleOfflineMode = { viewModel.toggleOfflineMode(it) },
                                    onRefreshDeviceMedia = { viewModel.refreshLocalMedia() },
                                    onPlayTrack = { track, queue -> viewModel.playTrack(track, queue) },
                                    onToggleFavorite = { viewModel.toggleFavorite(it) },
                                    onToggleDownload = handleDownloadAction,
                                    onAddToPlaylist = { trackForPlaylistSheet = it },
                                    onCreatePlaylist = { name, desc -> viewModel.createPlaylist(name, desc) },
                                    onRenamePlaylist = { pl, name, desc -> viewModel.renamePlaylist(pl, name, desc) },
                                    onDeletePlaylist = { viewModel.deletePlaylist(it) },
                                    onRemoveTrackFromPlaylist = { pl, track -> viewModel.toggleTrackInPlaylist(pl, track) },
                                    onPlayPlaylist = { queue, startTrack -> viewModel.playTrack(startTrack, queue) },
                                    onSelectEqPreset = { viewModel.selectEqualizerPreset(it) },
                                    onDeleteEqPreset = { viewModel.deleteCustomEqualizerPreset(it) },
                                    onOpenEqualizer = { showEqualizerSheet = true }
                                )

                                MainTab.PENGATURAN -> SettingsScreen(
                                    eqState = eqState,
                                    offlineModeEnabled = offlineModeEnabled,
                                    preferredGenres = syncPrefs.preferredGenres,
                                    hasMediaPermissions = hasMediaPermissions,
                                    accentColor = animatedAccent,
                                    onOpenEqualizer = { showEqualizerSheet = true },
                                    onToggleOfflineMode = { viewModel.toggleOfflineMode(it) },
                                    onOpenGenrePreferences = { showGenrePrefs = true },
                                    onRefreshDeviceMedia = { viewModel.refreshLocalMedia() }
                                )
                            }

                            if (isWideScreen && !isNowPlayingExpanded && playerState.currentTrack != null) {
                                MiniPlayerBar(
                                    playerState = playerState,
                                    palette = palette,
                                    onOpenNowPlaying = { viewModel.openNowPlaying() },
                                    onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                                    onNext = { viewModel.playbackController.skipNext() },
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .navigationBarsPadding()
                                        .padding(horizontal = 24.dp, vertical = 12.dp)
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = isNowPlayingExpanded && playerState.currentTrack != null,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(tween(240)),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(tween(240))
            ) {
                val activeTrack = playerState.currentTrack
                if (activeTrack != null) {
                    NowPlayingScreen(
                        playerState = playerState,
                        player = player,
                        palette = palette,
                        isFavorite = activeTrack.id in favoriteIds,
                        isOfflineReady = activeTrack.isBundledOffline || activeTrack.isLocalDeviceFile ||
                            offlineMap[activeTrack.id]?.status == "COMPLETED",
                        downloadFraction = downloadProgress[activeTrack.id],
                        isFullscreenVideo = isFullscreenVideo,
                        onSetFullscreenVideo = { viewModel.setFullscreenVideo(it) },
                        onCollapse = { viewModel.closeNowPlaying() },
                        onSelectMode = { viewModel.setPlaybackMode(it) },
                        onTogglePlayPause = { viewModel.playbackController.togglePlayPause() },
                        onSeekTo = { viewModel.playbackController.seekTo(it) },
                        onSeekBy = { viewModel.playbackController.seekBy(it) },
                        onNext = { viewModel.playbackController.skipNext() },
                        onPrevious = { viewModel.playbackController.skipPrevious() },
                        onToggleShuffle = { viewModel.playbackController.toggleShuffle() },
                        onCycleRepeat = { viewModel.playbackController.cycleRepeatMode() },
                        onToggleAutoPlayRadio = { viewModel.toggleAutoPlayRadio(it) },
                        onSetPitchAndSpeed = { semi, spd -> viewModel.setPitchAndSpeed(semi, spd) },
                        onSetSleepTimerMinutes = { viewModel.setSleepTimerMinutes(it) },
                        onSetSleepTimerEndOfTrack = { viewModel.setSleepTimerEndOfTrack() },
                        onCancelSleepTimer = { viewModel.cancelSleepTimer() },
                        onToggleFavorite = { viewModel.toggleFavorite(activeTrack) },
                        onToggleDownload = { handleDownloadAction(activeTrack) },
                        onAddToPlaylist = { trackForPlaylistSheet = activeTrack },
                        onOpenEqualizer = { showEqualizerSheet = true }
                    )
                }
            }

            trackForDownloadFormatSheet?.let { dlTrack ->
                DownloadFormatSheet(
                    track = dlTrack,
                    accentColor = animatedAccent,
                    onDismiss = { trackForDownloadFormatSheet = null },
                    onSelectFormat = { format ->
                        viewModel.downloadTrackWithFormat(dlTrack, format)
                        trackForDownloadFormatSheet = null
                    }
                )
            }

            trackForPlaylistSheet?.let { track ->
                AddToPlaylistSheet(
                    track = track,
                    playlists = playlistsList,
                    onDismiss = { trackForPlaylistSheet = null },
                    onToggleTrackInPlaylist = { pl, targetTrack ->
                        viewModel.toggleTrackInPlaylist(pl, targetTrack)
                    },
                    onCreateNewPlaylist = {
                        showCreatePlaylistWithTrack = track
                        trackForPlaylistSheet = null
                    }
                )
            }

            showCreatePlaylistWithTrack?.let { pendingTrack ->
                CreatePlaylistDialog(
                    onDismiss = { showCreatePlaylistWithTrack = null },
                    onConfirm = { name, desc ->
                        viewModel.createPlaylist(name, desc, listOf(pendingTrack.id))
                        showCreatePlaylistWithTrack = null
                    }
                )
            }

            if (showGenrePrefs) {
                GenrePreferencesSheet(
                    selectedGenres = syncPrefs.preferredGenres,
                    onDismiss = { showGenrePrefs = false },
                    onSaveGenres = { viewModel.updatePreferredGenres(it) }
                )
            }

            if (showEqualizerSheet) {
                EqualizerBottomSheet(
                    eqState = eqState,
                    accentColor = animatedAccent,
                    onDismiss = { showEqualizerSheet = false },
                    onToggleEnabled = { viewModel.setEqualizerEnabled(it) },
                    onBandChanged = { index, gain -> viewModel.setEqualizerBand(index, gain) },
                    onSubwooferChanged = { viewModel.setSubwooferPercent(it) },
                    onPreAmpChanged = { viewModel.setPreAmpDb(it) },
                    onSelectPreset = { viewModel.selectEqualizerPreset(it) },
                    onSaveCustomPreset = { viewModel.saveCustomEqualizerPreset(it) },
                    onRenamePreset = { preset, newName -> viewModel.renameCustomEqualizerPreset(preset, newName) },
                    onDeletePreset = { viewModel.deleteCustomEqualizerPreset(it) }
                )
            }
        }
    }
}

@Composable
private fun GlassBottomNavigationBar(
    currentTab: MainTab,
    accentColor: Color,
    onSelectTab: (MainTab) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xD90E1422))
            .border(1.dp, SubtleGlassBorder, RoundedCornerShape(24.dp))
    ) {
        NavigationBar(
            containerColor = Color.Transparent,
            windowInsets = WindowInsets(0, 0, 0, 0)
        ) {
            MainTab.entries.forEach { tab ->
                val selected = tab == currentTab
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelectTab(tab) },
                    icon = {
                        Icon(
                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = tab.label
                        )
                    },
                    label = {
                        Text(
                            text = tab.label,
                            fontSize = 11.sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    alwaysShowLabel = true,
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = accentColor,
                        selectedTextColor = PureWhite,
                        indicatorColor = accentColor.copy(alpha = 0.2f),
                        unselectedIconColor = PureWhite.copy(alpha = 0.62f),
                        unselectedTextColor = PureWhite.copy(alpha = 0.62f)
                    ),
                    modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                )
            }
        }
    }
}
