package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.MediaCatalog
import com.example.data.RecommendationEngine
import com.example.data.local.AuraPlayDatabase
import com.example.data.local.ListeningHistoryEntity
import com.example.data.local.LocalMediaScanner
import com.example.data.local.OfflineDownloadManager
import com.example.data.local.OfflineTrackEntity
import com.example.data.local.PreferencesDataStore
import com.example.data.remote.PlaylistRepository
import com.example.data.remote.StreamExtractorRepository
import com.example.media.AudioEffectsUiState
import com.example.media.AuraPlayMediaService
import com.example.media.PlaybackController
import com.example.media.PlayerUiState
import com.example.model.MediaTrack
import com.example.model.PlaybackMode
import com.example.model.RecommendedTrack
import com.example.model.SyncedPlaylist
import com.example.model.UserSyncPreferences
import com.example.ui.theme.DynamicPaletteColors
import com.example.ui.theme.PaletteExtractor
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

class AuraPlayViewModel(
    private val appContext: Context,
    private val repository: PlaylistRepository,
    private val streamExtractorRepository: StreamExtractorRepository,
    private val database: AuraPlayDatabase,
    private val localMediaScanner: LocalMediaScanner,
    private val downloadManager: OfflineDownloadManager,
    private val prefsStore: PreferencesDataStore,
    val playbackController: PlaybackController
) : ViewModel() {

    private val catalogTracks = MediaCatalog.getCatalogTracks(appContext)
    private val _localDeviceTracks = MutableStateFlow<List<MediaTrack>>(emptyList())
    private val _youtubeTrendingTracks = MutableStateFlow<List<MediaTrack>>(emptyList())
    private val _youtubeSearchResults = MutableStateFlow<List<MediaTrack>>(emptyList())
    private val _searchQuery = MutableStateFlow("")
    private val _searchSuggestions = MutableStateFlow<List<String>>(emptyList())
    private val _isSearchingYouTube = MutableStateFlow(false)
    private val _isLoadingTrending = MutableStateFlow(false)
    private val _hasActiveSearch = MutableStateFlow(false)
    private val _youtubeError = MutableStateFlow<String?>(null)

    private val _hasMediaPermissions = MutableStateFlow(localMediaScanner.hasMediaPermissions())
    private val _paletteColors = MutableStateFlow(DynamicPaletteColors())
    private val _statusMessage = MutableStateFlow<String?>(null)
    private val _isNowPlayingExpanded = MutableStateFlow(false)
    private val _isFullscreenVideo = MutableStateFlow(false)

    private var suggestionJob: Job? = null
    private var searchJob: Job? = null
    private var resolveJob: Job? = null

    val hasMediaPermissions: StateFlow<Boolean> = _hasMediaPermissions.asStateFlow()
    val paletteColors: StateFlow<DynamicPaletteColors> = _paletteColors.asStateFlow()
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()
    val isNowPlayingExpanded: StateFlow<Boolean> = _isNowPlayingExpanded.asStateFlow()
    val isFullscreenVideo: StateFlow<Boolean> = _isFullscreenVideo.asStateFlow()

    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()
    val searchSuggestions: StateFlow<List<String>> = _searchSuggestions.asStateFlow()
    val youtubeSearchResults: StateFlow<List<MediaTrack>> = _youtubeSearchResults.asStateFlow()
    val youtubeTrendingTracks: StateFlow<List<MediaTrack>> = _youtubeTrendingTracks.asStateFlow()
    val isSearchingYouTube: StateFlow<Boolean> = _isSearchingYouTube.asStateFlow()
    val isLoadingTrending: StateFlow<Boolean> = _isLoadingTrending.asStateFlow()
    val hasActiveSearch: StateFlow<Boolean> = _hasActiveSearch.asStateFlow()
    val youtubeError: StateFlow<String?> = _youtubeError.asStateFlow()

    val playerState: StateFlow<PlayerUiState> = playbackController.state
    val downloadProgress: StateFlow<Map<String, Float>> = downloadManager.downloadProgress
    val audioEffectsState: StateFlow<AudioEffectsUiState> = AuraPlayMediaService.sharedEffectsManager.state

    val hasPromptedPermissions: StateFlow<Boolean> = prefsStore.hasPromptedPermissions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val offlineModeEnabled: StateFlow<Boolean> = prefsStore.offlineModeEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    val offlineTracksMap: StateFlow<Map<String, OfflineTrackEntity>> =
        database.offlineTrackDao().observeAll()
            .map { list -> list.associateBy { it.trackId } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyMap())

    val allMergedTracksUnfiltered: StateFlow<List<MediaTrack>> = combine(
        _localDeviceTracks,
        _youtubeTrendingTracks,
        _youtubeSearchResults
    ) { local, trending, searched ->
        (catalogTracks + local + trending + searched).distinctBy { it.id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), catalogTracks)

    val allTracks: StateFlow<List<MediaTrack>> = combine(
        _localDeviceTracks,
        offlineModeEnabled,
        offlineTracksMap,
        allMergedTracksUnfiltered
    ) { localFiles, offlineOnly, downloaded, allMerged ->
        playbackController.updateCatalogAndOffline(allMerged, downloaded)
        val baseCatalog = (catalogTracks + localFiles).distinctBy { it.id }
        if (offlineOnly) {
            allMerged.filter { it.isBundledOffline || it.isLocalDeviceFile || it.id in downloaded }
        } else {
            baseCatalog
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), catalogTracks)

    val playlistsState: StateFlow<UiState<List<SyncedPlaylist>>> =
        repository.observePlaylists()
            .map<List<SyncedPlaylist>, UiState<List<SyncedPlaylist>>> { UiState.Success(it) }
            .catch { error ->
                Log.w("RASmusicVM", "Error observing local playlists", error)
                emit(UiState.Error(error.localizedMessage ?: "Failed to load playlists"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val syncPreferences: StateFlow<UserSyncPreferences> =
        repository.observePreferences()
            .catch { emit(UserSyncPreferences()) }
            .stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5000L),
                UserSyncPreferences()
            )

    val listeningHistory: StateFlow<List<ListeningHistoryEntity>> =
        database.listeningHistoryDao().observeAll()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val recommendations: StateFlow<List<RecommendedTrack>> = combine(
        allMergedTracksUnfiltered,
        listeningHistory,
        syncPreferences,
        playerState
    ) { tracks, history, prefs, player ->
        RecommendationEngine.recommend(
            allTracks = tracks,
            history = history,
            preferredGenres = prefs.preferredGenres,
            favoriteTrackIds = prefs.favoriteTrackIds.toSet(),
            currentTrackId = player.currentTrack?.id
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    init {
        playbackController.setTrackResolver { track ->
            resolveYouTubeTrackIfNeeded(track)
        }
        refreshLocalMedia()
        observeActiveArtworkForPalette()
    }

    fun initializeStreamingEngine() {
        streamExtractorRepository.ensureInitialized()
        if (_youtubeTrendingTracks.value.isEmpty() && !offlineModeEnabled.value) {
            loadYouTubeTrending()
        }
    }

    fun loadYouTubeTrending() {
        if (_isLoadingTrending.value) return
        viewModelScope.launch {
            _isLoadingTrending.value = true
            val result = streamExtractorRepository.getTrendingYouTube()
            result.onSuccess { items ->
                _youtubeTrendingTracks.value = items
            }
            _isLoadingTrending.value = false
        }
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
        if (query.isBlank()) {
            suggestionJob?.cancel()
            _searchSuggestions.value = emptyList()
            _youtubeSearchResults.value = emptyList()
            _hasActiveSearch.value = false
            _youtubeError.value = null
            return
        }
        suggestionJob?.cancel()
        suggestionJob = viewModelScope.launch {
            delay(280L)
            val result = streamExtractorRepository.getSearchSuggestions(query)
            result.onSuccess { suggestions ->
                if (_searchQuery.value == query) {
                    _searchSuggestions.value = suggestions
                }
            }
        }
    }

    fun submitYouTubeSearch(query: String = _searchQuery.value) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        _searchQuery.value = trimmed
        _searchSuggestions.value = emptyList()
        _hasActiveSearch.value = true
        _youtubeError.value = null

        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _isSearchingYouTube.value = true
            val result = streamExtractorRepository.searchYouTube(trimmed)
            result.fold(
                onSuccess = { tracks ->
                    _youtubeSearchResults.value = tracks
                    _youtubeError.value = if (tracks.isEmpty()) "No YouTube results found for \"$trimmed\"" else null
                },
                onFailure = { err ->
                    _youtubeSearchResults.value = emptyList()
                    _youtubeError.value = err.localizedMessage ?: "YouTube search failed. Check internet connection."
                }
            )
            _isSearchingYouTube.value = false
        }
    }

    fun clearYouTubeSearch() {
        suggestionJob?.cancel()
        searchJob?.cancel()
        _searchQuery.value = ""
        _searchSuggestions.value = emptyList()
        _youtubeSearchResults.value = emptyList()
        _hasActiveSearch.value = false
        _isSearchingYouTube.value = false
        _youtubeError.value = null
    }

    private fun observeActiveArtworkForPalette() {
        viewModelScope.launch {
            var lastKey: String? = null
            playerState.collect { state ->
                val track = state.currentTrack ?: catalogTracks.firstOrNull()
                val key = track?.let { "${it.id}|${it.artworkUri}" }
                if (track != null && key != lastKey) {
                    lastKey = key
                    _paletteColors.value = runCatching {
                        PaletteExtractor.extractForTrack(appContext, track)
                    }.getOrDefault(DynamicPaletteColors())
                }
            }
        }
    }

    fun markPermissionsPrompted() {
        viewModelScope.launch {
            prefsStore.markPermissionsPrompted()
        }
    }

    fun refreshLocalMedia() {
        val granted = localMediaScanner.hasMediaPermissions()
        _hasMediaPermissions.value = granted
        if (granted) {
            viewModelScope.launch {
                _localDeviceTracks.value = runCatching {
                    localMediaScanner.scanDeviceMedia()
                }.getOrDefault(emptyList())
            }
        } else {
            _localDeviceTracks.value = emptyList()
        }
    }

    fun playTrack(track: MediaTrack, queue: List<MediaTrack> = allTracks.value, startInVideo: Boolean = false) {
        if (!track.isYouTube || track.audioStreamUrl.isNotBlank()) {
            playbackController.playTrack(track, queue, startInVideo)
            recordTrackPlay(track)
            return
        }

        resolveJob?.cancel()
        playbackController.setPreparingTrack(track, queue, startInVideo)
        resolveJob = viewModelScope.launch {
            val resolved = resolveYouTubeTrackIfNeeded(track)
            if (resolved != null && resolved.audioStreamUrl.isNotBlank()) {
                val updatedQueue = queue.map { if (it.id == resolved.id) resolved else it }
                playbackController.playTrack(resolved, updatedQueue, startInVideo)
                recordTrackPlay(resolved)
            } else {
                _statusMessage.value = "Failed to load YouTube stream for \"${track.title}\""
                playbackController.clearError()
            }
        }
    }

    private suspend fun resolveYouTubeTrackIfNeeded(track: MediaTrack): MediaTrack? {
        if (!track.isYouTube || track.audioStreamUrl.isNotBlank()) return track
        val url = track.sourceUrl ?: track.shareUrl
        if (url.isBlank()) return null

        val result = streamExtractorRepository.resolveYouTubeStream(url)
        val resolvedStream = result.getOrNull() ?: return null
        val updated = track.copy(
            title = resolvedStream.title,
            artist = resolvedStream.artist,
            durationMs = resolvedStream.durationMs.takeIf { it > 0L } ?: track.durationMs,
            artworkUri = resolvedStream.artworkUrl ?: track.artworkUri,
            audioStreamUrl = resolvedStream.audioStreamUrl,
            videoStreamUrl = resolvedStream.videoStreamUrl,
            hasVideo = resolvedStream.videoStreamUrl != null,
            sourceUrl = resolvedStream.sourceUrl,
            shareUrl = resolvedStream.sourceUrl
        )
        _youtubeSearchResults.value = _youtubeSearchResults.value.map { if (it.id == updated.id) updated else it }
        _youtubeTrendingTracks.value = _youtubeTrendingTracks.value.map { if (it.id == updated.id) updated else it }
        return updated
    }

    fun setPlaybackMode(mode: PlaybackMode) {
        playbackController.setPlaybackMode(mode)
    }

    fun openNowPlaying() {
        _isNowPlayingExpanded.value = true
    }

    fun closeNowPlaying() {
        _isFullscreenVideo.value = false
        _isNowPlayingExpanded.value = false
    }

    fun setFullscreenVideo(fullscreen: Boolean) {
        _isFullscreenVideo.value = fullscreen
    }

    fun toggleOfflineMode(enabled: Boolean) {
        viewModelScope.launch {
            prefsStore.setOfflineMode(enabled)
            _statusMessage.value = if (enabled) "Offline Mode enabled" else "Streaming Mode enabled"
            if (!enabled && _youtubeTrendingTracks.value.isEmpty()) {
                loadYouTubeTrending()
            }
        }
    }

    fun toggleDownloadTrack(track: MediaTrack) {
        viewModelScope.launch {
            val isDownloaded = track.id in offlineTracksMap.value
            if (isDownloaded) {
                downloadManager.removeOfflineTrack(track.id)
                _statusMessage.value = "Removed \"${track.title}\" from offline storage"
            } else {
                _statusMessage.value = "Preparing download for \"${track.title}\"..."
                val downloadable = resolveYouTubeTrackIfNeeded(track) ?: track
                if (downloadable.audioStreamUrl.isBlank()) {
                    _statusMessage.value = "Unable to resolve stream URL for download"
                    return@launch
                }
                val result = downloadManager.downloadTrack(downloadable)
                _statusMessage.value = result.fold(
                    onSuccess = { "\"${downloadable.title}\" saved for offline playback" },
                    onFailure = { it.localizedMessage ?: "Download failed" }
                )
            }
        }
    }

    fun toggleFavorite(track: MediaTrack) {
        viewModelScope.launch {
            val current = syncPreferences.value
            val currentFavs = current.favoriteTrackIds
            val updatedFavs = if (track.id in currentFavs) {
                currentFavs - track.id
            } else {
                listOf(track.id) + currentFavs
            }
            repository.savePreferences(
                favoriteTrackIds = updatedFavs,
                preferredGenres = current.preferredGenres,
                recentTrackIds = current.recentTrackIds
            )
        }
    }

    fun updatePreferredGenres(genres: List<String>) {
        viewModelScope.launch {
            val current = syncPreferences.value
            val result = repository.savePreferences(
                favoriteTrackIds = current.favoriteTrackIds,
                preferredGenres = genres,
                recentTrackIds = current.recentTrackIds
            )
            _statusMessage.value = if (result.isSuccess) "Preferences updated"
            else result.exceptionOrNull()?.localizedMessage ?: "Save failed"
        }
    }

    fun createPlaylist(name: String, description: String, initialTrackIds: List<String> = emptyList()) {
        viewModelScope.launch {
            val result = repository.createPlaylist(
                name = name,
                description = description,
                initialTrackIds = initialTrackIds
            )
            _statusMessage.value = if (result.isSuccess) "Playlist \"$name\" created"
            else result.exceptionOrNull()?.localizedMessage ?: "Failed to create playlist"
        }
    }

    fun renamePlaylist(playlist: SyncedPlaylist, name: String, description: String) {
        viewModelScope.launch {
            val result = repository.updatePlaylist(
                playlistId = playlist.id,
                name = name,
                description = description,
                trackIds = playlist.trackIds,
                accentHex = playlist.accentHex
            )
            _statusMessage.value = if (result.isSuccess) "Playlist updated"
            else result.exceptionOrNull()?.localizedMessage ?: "Failed to update playlist"
        }
    }

    fun toggleTrackInPlaylist(playlist: SyncedPlaylist, track: MediaTrack) {
        viewModelScope.launch {
            val updatedIds = if (track.id in playlist.trackIds) {
                playlist.trackIds - track.id
            } else {
                playlist.trackIds + track.id
            }
            val result = repository.updatePlaylist(
                playlistId = playlist.id,
                name = playlist.name,
                description = playlist.description,
                trackIds = updatedIds,
                accentHex = playlist.accentHex
            )
            _statusMessage.value = if (result.isSuccess) {
                if (track.id in updatedIds) "Added to ${playlist.name}" else "Removed from ${playlist.name}"
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Failed to update playlist"
            }
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            val result = repository.deletePlaylist(playlistId)
            _statusMessage.value = if (result.isSuccess) "Playlist deleted"
            else result.exceptionOrNull()?.localizedMessage ?: "Delete failed"
        }
    }

    fun setAudioEffectsEnabled(enabled: Boolean) {
        AuraPlayMediaService.sharedEffectsManager.setEffectsEnabled(enabled)
    }

    fun selectEqPreset(index: Int) {
        AuraPlayMediaService.sharedEffectsManager.selectPreset(index)
    }

    fun setBassBoost(strength: Int) {
        AuraPlayMediaService.sharedEffectsManager.setBassBoost(strength)
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    private fun recordTrackPlay(track: MediaTrack) {
        viewModelScope.launch {
            runCatching {
                val existing = database.listeningHistoryDao().getById(track.id)
                database.listeningHistoryDao().upsert(
                    ListeningHistoryEntity(
                        trackId = track.id,
                        genre = track.genre,
                        artist = track.artist,
                        playCount = (existing?.playCount ?: 0) + 1,
                        lastPlayedAtMs = System.currentTimeMillis()
                    )
                )
                prefsStore.setLastTrackId(track.id)

                val current = syncPreferences.value
                val updatedRecents = (listOf(track.id) + current.recentTrackIds.filterNot { it == track.id }).take(50)
                repository.savePreferences(
                    favoriteTrackIds = current.favoriteTrackIds,
                    preferredGenres = current.preferredGenres,
                    recentTrackIds = updatedRecents
                )
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        playbackController.release()
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) as Application
                val database = AuraPlayDatabase.getInstance(app)
                val prefsStore = PreferencesDataStore(app.applicationContext)
                AuraPlayViewModel(
                    appContext = app.applicationContext,
                    repository = PlaylistRepository(prefsStore),
                    streamExtractorRepository = StreamExtractorRepository(),
                    database = database,
                    localMediaScanner = LocalMediaScanner(app.applicationContext),
                    downloadManager = OfflineDownloadManager(app.applicationContext, database.offlineTrackDao()),
                    prefsStore = prefsStore,
                    playbackController = PlaybackController(app.applicationContext)
                )
            }
        }
    }
}
