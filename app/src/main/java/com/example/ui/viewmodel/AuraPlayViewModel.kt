package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.media3.common.util.UnstableApi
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
import com.example.media.AuraPlayMediaService
import com.example.media.PlaybackController
import com.example.media.PlayerUiState
import com.example.model.DownloadFormat
import com.example.model.EqPreset
import com.example.model.EqualizerState
import com.example.model.MediaTrack
import com.example.model.PlaybackMode
import com.example.model.RecommendedTrack
import com.example.model.SearchFilterType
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
import org.schabi.newpipe.extractor.Page
import java.util.UUID

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@OptIn(UnstableApi::class)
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
    private val _searchFilter = MutableStateFlow(SearchFilterType.ALL)
    private val _searchSuggestions = MutableStateFlow<List<String>>(emptyList())
    private val _isSearchingYouTube = MutableStateFlow(false)
    private val _isLoadingMoreSearch = MutableStateFlow(false)
    private val _isLoadingTrending = MutableStateFlow(false)
    private val _hasActiveSearch = MutableStateFlow(false)
    private val _youtubeError = MutableStateFlow<String?>(null)
    private var nextSearchPage: Page? = null
    private val _hasNextSearchPage = MutableStateFlow(false)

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
    val searchFilter: StateFlow<SearchFilterType> = _searchFilter.asStateFlow()
    val searchSuggestions: StateFlow<List<String>> = _searchSuggestions.asStateFlow()
    val youtubeSearchResults: StateFlow<List<MediaTrack>> = _youtubeSearchResults.asStateFlow()
    val youtubeTrendingTracks: StateFlow<List<MediaTrack>> = _youtubeTrendingTracks.asStateFlow()
    val isSearchingYouTube: StateFlow<Boolean> = _isSearchingYouTube.asStateFlow()
    val isLoadingMoreSearch: StateFlow<Boolean> = _isLoadingMoreSearch.asStateFlow()
    val hasNextSearchPage: StateFlow<Boolean> = _hasNextSearchPage.asStateFlow()
    val isLoadingTrending: StateFlow<Boolean> = _isLoadingTrending.asStateFlow()
    val hasActiveSearch: StateFlow<Boolean> = _hasActiveSearch.asStateFlow()
    val youtubeError: StateFlow<String?> = _youtubeError.asStateFlow()

    val searchHistory: StateFlow<List<String>> = prefsStore.searchHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val equalizerState: StateFlow<EqualizerState> = prefsStore.equalizerState
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), EqualizerState())

    val playerState: StateFlow<PlayerUiState> = playbackController.state
    val downloadProgress: StateFlow<Map<String, Float>> = downloadManager.downloadProgress

    val hasPromptedPermissions: StateFlow<Boolean> = prefsStore.hasPromptedPermissions
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val offlineModeEnabled: StateFlow<Boolean> = prefsStore.offlineModeEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    val autoPlayRadioEnabled: StateFlow<Boolean> = prefsStore.autoPlayRadioEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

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
        playbackController.setRelatedTrackProvider(
            provider = { current ->
                if (current.isYouTube && !(current.sourceUrl ?: current.shareUrl).isBlank()) {
                    streamExtractorRepository.getRelatedTracks(current.sourceUrl ?: current.shareUrl)
                        .getOrDefault(emptyList())
                        .ifEmpty { _youtubeTrendingTracks.value }
                } else {
                    recommendations.value.map { it.track }.ifEmpty { catalogTracks }
                }
            },
            onTrackStarted = { nextTrack ->
                recordTrackPlay(nextTrack)
                _statusMessage.value = "Auto-Play: ${nextTrack.title}"
            }
        )
        refreshLocalMedia()
        observeActiveArtworkForPalette()
        observeEqualizerStateSync()
        observeAutoPlayRadioSync()
    }

    private fun observeAutoPlayRadioSync() {
        viewModelScope.launch {
            prefsStore.autoPlayRadioEnabled.collect { enabled ->
                playbackController.setAutoPlayRadioEnabled(enabled)
            }
        }
    }

    private fun observeEqualizerStateSync() {
        viewModelScope.launch {
            prefsStore.equalizerState.collect { eqState ->
                AuraPlayMediaService.sharedEqualizerProcessor.applyState(eqState)
            }
        }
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
            nextSearchPage = null
            _hasNextSearchPage.value = false
            return
        }
        suggestionJob?.cancel()
        suggestionJob = viewModelScope.launch {
            delay(260L)
            val result = streamExtractorRepository.getSearchSuggestions(query)
            result.onSuccess { suggestions ->
                if (_searchQuery.value == query) {
                    _searchSuggestions.value = suggestions
                }
            }
        }
    }

    fun onSelectSearchFilter(filter: SearchFilterType) {
        if (_searchFilter.value == filter) return
        _searchFilter.value = filter
        if (_searchQuery.value.isNotBlank() && _hasActiveSearch.value) {
            submitYouTubeSearch(_searchQuery.value)
        }
    }

    fun submitYouTubeSearch(query: String = _searchQuery.value) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        _searchQuery.value = trimmed
        _searchSuggestions.value = emptyList()
        _hasActiveSearch.value = true
        _youtubeError.value = null
        nextSearchPage = null
        _hasNextSearchPage.value = false

        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            prefsStore.addSearchHistoryQuery(trimmed)
            _isSearchingYouTube.value = true
            val result = streamExtractorRepository.searchYouTube(trimmed, _searchFilter.value, null)
            result.fold(
                onSuccess = { page ->
                    _youtubeSearchResults.value = page.tracks
                    nextSearchPage = page.nextPage
                    _hasNextSearchPage.value = page.nextPage != null
                    _youtubeError.value = if (page.tracks.isEmpty()) {
                        "Tidak ditemukan hasil untuk \"$trimmed\""
                    } else null
                },
                onFailure = { err ->
                    _youtubeSearchResults.value = emptyList()
                    _youtubeError.value = err.localizedMessage ?: "Pencarian YouTube gagal. Periksa koneksi internet."
                }
            )
            _isSearchingYouTube.value = false
        }
    }

    fun loadMoreSearchResults() {
        val pageToLoad = nextSearchPage ?: return
        if (_isLoadingMoreSearch.value || _isSearchingYouTube.value) return
        val currentQuery = _searchQuery.value.trim()
        if (currentQuery.isEmpty()) return

        viewModelScope.launch {
            _isLoadingMoreSearch.value = true
            val result = streamExtractorRepository.searchYouTube(currentQuery, _searchFilter.value, pageToLoad)
            result.onSuccess { page ->
                _youtubeSearchResults.value = (_youtubeSearchResults.value + page.tracks).distinctBy { it.id }
                nextSearchPage = page.nextPage
                _hasNextSearchPage.value = page.nextPage != null
            }
            _isLoadingMoreSearch.value = false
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
        _isLoadingMoreSearch.value = false
        nextSearchPage = null
        _hasNextSearchPage.value = false
        _youtubeError.value = null
    }

    fun removeSearchHistoryItem(query: String) {
        viewModelScope.launch {
            prefsStore.removeSearchHistoryQuery(query)
        }
    }

    fun clearSearchHistory() {
        viewModelScope.launch {
            prefsStore.clearSearchHistory()
        }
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
        if (track.isYouTube && track.itemCategory in setOf("playlist", "album", "artist")) {
            resolveJob?.cancel()
            playbackController.setPreparingTrack(track, queue, true)
            resolveJob = viewModelScope.launch {
                val collectionResult = streamExtractorRepository.resolveCollectionTracks(track)
                val collectionTracks = collectionResult.getOrDefault(emptyList())
                val firstTrack = collectionTracks.firstOrNull()
                if (firstTrack != null) {
                    playTrack(firstTrack, collectionTracks, true)
                } else {
                    _statusMessage.value = "Tidak dapat membuka koleksi \"${track.title}\""
                }
            }
            return
        }

        val initialVideo = startInVideo || (track.isYouTube && track.hasVideo)
        if (!track.isYouTube || track.audioStreamUrl.isNotBlank()) {
            playbackController.playTrack(track, queue, initialVideo)
            recordTrackPlay(track)
            return
        }

        resolveJob?.cancel()
        playbackController.setPreparingTrack(track, queue, initialVideo)
        resolveJob = viewModelScope.launch {
            val resolved = resolveYouTubeTrackIfNeeded(track)
            if (resolved != null && resolved.audioStreamUrl.isNotBlank()) {
                val updatedQueue = queue.map { if (it.id == resolved.id) resolved else it }
                playbackController.playTrack(resolved, updatedQueue, initialVideo)
                recordTrackPlay(resolved)
            } else {
                _statusMessage.value = "Gagal memuat stream YouTube untuk \"${track.title}\""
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
            isVideoOnlyMerged = resolvedStream.isVideoOnlyMerged,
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
            _statusMessage.value = if (enabled) "Mode Offline diaktifkan" else "Mode Streaming diaktifkan"
            if (!enabled && _youtubeTrendingTracks.value.isEmpty()) {
                loadYouTubeTrending()
            }
        }
    }

    fun toggleAutoPlayRadio(enabled: Boolean) {
        viewModelScope.launch {
            prefsStore.setAutoPlayRadio(enabled)
            playbackController.setAutoPlayRadioEnabled(enabled)
            _statusMessage.value = if (enabled) "Auto-Play Rekomendasi aktif" else "Auto-Play Rekomendasi dimatikan"
        }
    }

    fun enqueueTrackNext(track: MediaTrack) {
        playbackController.enqueueNext(track)
        _statusMessage.value = "\"${track.title}\" akan diputar berikutnya"
    }

    fun setPitchAndSpeed(semitones: Float, speed: Float) {
        playbackController.setPitchAndSpeed(semitones, speed)
    }

    fun setSleepTimerMinutes(minutes: Int) {
        playbackController.setSleepTimerMinutes(minutes)
        _statusMessage.value = "Sleep Timer diatur: $minutes menit"
    }

    fun setSleepTimerEndOfTrack() {
        playbackController.setSleepTimerEndOfTrack()
        _statusMessage.value = "Pemutaran berhenti di akhir lagu ini"
    }

    fun cancelSleepTimer() {
        playbackController.cancelSleepTimer()
        _statusMessage.value = "Sleep Timer dimatikan"
    }

    fun downloadTrackWithFormat(track: MediaTrack, format: DownloadFormat) {
        viewModelScope.launch {
            _statusMessage.value = "Mengunduh \"${track.title}\" (${format.label})..."
            val downloadable = resolveYouTubeTrackIfNeeded(track) ?: track
            if (downloadable.audioStreamUrl.isBlank() && downloadable.videoStreamUrl.isNullOrBlank()) {
                _statusMessage.value = "URL stream tidak tersedia untuk diunduh"
                return@launch
            }
            val result = downloadManager.downloadTrack(downloadable, format)
            _statusMessage.value = result.fold(
                onSuccess = { "\"${downloadable.title}\" (${format.label}) tersimpan" },
                onFailure = { it.localizedMessage ?: "Unduhan gagal" }
            )
        }
    }

    fun removeOfflineTrack(track: MediaTrack) {
        viewModelScope.launch {
            downloadManager.removeOfflineTrack(track.id)
            _statusMessage.value = "\"${track.title}\" dihapus dari penyimpanan offline"
        }
    }

    fun toggleDownloadTrack(track: MediaTrack) {
        if (track.id in offlineTracksMap.value) {
            removeOfflineTrack(track)
        } else {
            downloadTrackWithFormat(track, DownloadFormat.AUDIO_M4A)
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
            _statusMessage.value = if (result.isSuccess) "Preferensi diperbarui"
            else result.exceptionOrNull()?.localizedMessage ?: "Gagal menyimpan"
        }
    }

    fun createPlaylist(name: String, description: String, initialTrackIds: List<String> = emptyList()) {
        viewModelScope.launch {
            val result = repository.createPlaylist(
                name = name,
                description = description,
                initialTrackIds = initialTrackIds
            )
            _statusMessage.value = if (result.isSuccess) "Playlist \"$name\" dibuat"
            else result.exceptionOrNull()?.localizedMessage ?: "Gagal membuat playlist"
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
            _statusMessage.value = if (result.isSuccess) "Playlist diperbarui"
            else result.exceptionOrNull()?.localizedMessage ?: "Gagal memperbarui playlist"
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
                if (track.id in updatedIds) "Ditambahkan ke ${playlist.name}" else "Dihapus dari ${playlist.name}"
            } else {
                result.exceptionOrNull()?.localizedMessage ?: "Gagal memperbarui playlist"
            }
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            val result = repository.deletePlaylist(playlistId)
            _statusMessage.value = if (result.isSuccess) "Playlist dihapus"
            else result.exceptionOrNull()?.localizedMessage ?: "Gagal menghapus"
        }
    }

    // ---- 10-Band DSP Equalizer Controls ----

    fun setEqualizerEnabled(enabled: Boolean) {
        updateEqualizerState(equalizerState.value.copy(isEnabled = enabled))
    }

    fun setEqualizerBand(bandIndex: Int, gainDb: Float) {
        val current = equalizerState.value
        val updatedBands = current.bandGainsDb.toMutableList()
        if (bandIndex in updatedBands.indices) {
            updatedBands[bandIndex] = gainDb.coerceIn(-12f, 12f)
        }
        updateEqualizerState(
            current.copy(
                bandGainsDb = updatedBands,
                activePresetId = "preset_custom",
                activePresetName = "Custom"
            )
        )
    }

    fun setSubwooferPercent(percent: Float) {
        val current = equalizerState.value
        updateEqualizerState(
            current.copy(
                subwooferPercent = percent.coerceIn(0f, 100f),
                activePresetId = "preset_custom",
                activePresetName = "Custom"
            )
        )
    }

    fun setPreAmpDb(preAmpDb: Float) {
        val current = equalizerState.value
        updateEqualizerState(
            current.copy(
                preAmpDb = preAmpDb.coerceIn(-12f, 12f),
                activePresetId = "preset_custom",
                activePresetName = "Custom"
            )
        )
    }

    fun selectEqualizerPreset(preset: EqPreset) {
        val current = equalizerState.value
        updateEqualizerState(
            current.copy(
                bandGainsDb = preset.bandGainsDb,
                subwooferPercent = preset.subwooferPercent,
                preAmpDb = preset.preAmpDb,
                activePresetId = preset.id,
                activePresetName = preset.name
            )
        )
    }

    fun saveCustomEqualizerPreset(name: String) {
        val cleanName = name.trim().take(32)
        if (cleanName.isEmpty()) return
        viewModelScope.launch {
            val current = equalizerState.value
            val newPreset = EqPreset(
                id = "custom_${UUID.randomUUID()}",
                name = cleanName,
                bandGainsDb = current.bandGainsDb,
                subwooferPercent = current.subwooferPercent,
                preAmpDb = current.preAmpDb,
                isBuiltIn = false
            )
            val updatedList = current.savedPresets + newPreset
            prefsStore.saveCustomEqPresets(updatedList)
            updateEqualizerState(
                current.copy(
                    activePresetId = newPreset.id,
                    activePresetName = newPreset.name,
                    savedPresets = updatedList
                )
            )
            _statusMessage.value = "Preset \"$cleanName\" disimpan"
        }
    }

    fun renameCustomEqualizerPreset(preset: EqPreset, newName: String) {
        if (preset.isBuiltIn) return
        val cleanName = newName.trim().take(32)
        if (cleanName.isEmpty()) return
        viewModelScope.launch {
            val current = equalizerState.value
            val updatedList = current.savedPresets.map {
                if (it.id == preset.id) it.copy(name = cleanName) else it
            }
            prefsStore.saveCustomEqPresets(updatedList)
            val updatedName = if (current.activePresetId == preset.id) cleanName else current.activePresetName
            updateEqualizerState(current.copy(activePresetName = updatedName, savedPresets = updatedList))
            _statusMessage.value = "Preset diubah ke \"$cleanName\""
        }
    }

    fun deleteCustomEqualizerPreset(preset: EqPreset) {
        if (preset.isBuiltIn) return
        viewModelScope.launch {
            val current = equalizerState.value
            val updatedList = current.savedPresets.filterNot { it.id == preset.id }
            prefsStore.saveCustomEqPresets(updatedList)
            val nextState = if (current.activePresetId == preset.id) {
                current.copy(activePresetId = "preset_custom", activePresetName = "Custom", savedPresets = updatedList)
            } else {
                current.copy(savedPresets = updatedList)
            }
            updateEqualizerState(nextState)
            _statusMessage.value = "Preset \"${preset.name}\" dihapus"
        }
    }

    private fun updateEqualizerState(next: EqualizerState) {
        AuraPlayMediaService.sharedEqualizerProcessor.applyState(next)
        viewModelScope.launch {
            prefsStore.saveEqualizerState(next)
        }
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
