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
import com.example.data.local.LocalPlaylistRepository
import com.example.data.local.OfflineDownloadManager
import com.example.data.local.OfflineTrackEntity
import com.example.data.local.PreferencesDataStore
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
    private val repository: LocalPlaylistRepository,
    private val database: AuraPlayDatabase,
    private val localMediaScanner: LocalMediaScanner,
    private val downloadManager: OfflineDownloadManager,
    private val prefsStore: PreferencesDataStore,
    val playbackController: PlaybackController
) : ViewModel() {

    private val catalogTracks = MediaCatalog.getCatalogTracks(appContext)
    private val _localDeviceTracks = MutableStateFlow<List<MediaTrack>>(emptyList())
    private val _hasMediaPermissions = MutableStateFlow(localMediaScanner.hasMediaPermissions())
    private val _paletteColors = MutableStateFlow(DynamicPaletteColors())
    private val _statusMessage = MutableStateFlow<String?>(null)
    private val _isNowPlayingExpanded = MutableStateFlow(false)
    private val _isFullscreenVideo = MutableStateFlow(false)

    val hasMediaPermissions: StateFlow<Boolean> = _hasMediaPermissions.asStateFlow()
    val paletteColors: StateFlow<DynamicPaletteColors> = _paletteColors.asStateFlow()
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()
    val isNowPlayingExpanded: StateFlow<Boolean> = _isNowPlayingExpanded.asStateFlow()
    val isFullscreenVideo: StateFlow<Boolean> = _isFullscreenVideo.asStateFlow()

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

    val allTracks: StateFlow<List<MediaTrack>> = combine(
        _localDeviceTracks,
        offlineModeEnabled,
        offlineTracksMap
    ) { localFiles, offlineOnly, downloaded ->
        val merged = (catalogTracks + localFiles).distinctBy { it.id }
        playbackController.updateCatalogAndOffline(merged, downloaded)
        if (offlineOnly) {
            merged.filter { it.isBundledOffline || it.isLocalDeviceFile || it.id in downloaded }
        } else {
            merged
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), catalogTracks)

    val allMergedTracksUnfiltered: StateFlow<List<MediaTrack>> = _localDeviceTracks
        .map { local -> (catalogTracks + local).distinctBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), catalogTracks)

    val playlistsState: StateFlow<UiState<List<SyncedPlaylist>>> =
        repository.observePlaylists()
            .map<List<SyncedPlaylist>, UiState<List<SyncedPlaylist>>> { UiState.Success(it) }
            .catch { error ->
                Log.w("AuraPlayVM", "Error observing local playlists", error)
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
        allTracks,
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
        refreshLocalMedia()
        observeActiveArtworkForPalette()
    }

    private fun observeActiveArtworkForPalette() {
        viewModelScope.launch {
            var lastTrackId: String? = null
            playerState.collect { state ->
                val track = state.currentTrack ?: catalogTracks.firstOrNull()
                if (track != null && track.id != lastTrackId) {
                    lastTrackId = track.id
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
        playbackController.playTrack(track, queue, startInVideo)
        recordTrackPlay(track)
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
        }
    }

    fun toggleDownloadTrack(track: MediaTrack) {
        viewModelScope.launch {
            val isDownloaded = track.id in offlineTracksMap.value
            if (isDownloaded) {
                downloadManager.removeOfflineTrack(track.id)
                _statusMessage.value = "Removed \"${track.title}\" from offline storage"
            } else {
                _statusMessage.value = "Downloading \"${track.title}\"..."
                val result = downloadManager.downloadTrack(track)
                _statusMessage.value = result.fold(
                    onSuccess = { "\"${track.title}\" saved for offline playback" },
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
                    repository = LocalPlaylistRepository(database.playlistDao(), prefsStore),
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
