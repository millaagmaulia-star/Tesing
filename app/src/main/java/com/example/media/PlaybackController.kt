package com.example.media

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.local.OfflineTrackEntity
import com.example.model.MediaTrack
import com.example.model.PlaybackMode
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class PlayerUiState(
    val currentTrack: MediaTrack? = null,
    val queue: List<MediaTrack> = emptyList(),
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackMode: PlaybackMode = PlaybackMode.AUDIO,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val playbackError: String? = null
)

class PlaybackController(private val context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var positionJob: Job? = null
    private var pendingPlayRequest: Triple<MediaTrack, List<MediaTrack>, Boolean>? = null

    private val _player = MutableStateFlow<Player?>(null)
    val player: StateFlow<Player?> = _player.asStateFlow()

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private var trackCatalogMap: Map<String, MediaTrack> = emptyMap()
    private var offlineMap: Map<String, OfflineTrackEntity> = emptyMap()
    private var trackResolver: (suspend (MediaTrack) -> MediaTrack?)? = null

    fun setTrackResolver(resolver: suspend (MediaTrack) -> MediaTrack?) {
        trackResolver = resolver
    }

    fun connectIfNeeded() {
        if (controllerFuture != null || mediaController != null) return
        try {
            val sessionToken = SessionToken(
                appContext,
                ComponentName(appContext, AuraPlayMediaService::class.java)
            )
            val future = MediaController.Builder(appContext, sessionToken).buildAsync()
            controllerFuture = future
            future.addListener(
                {
                    try {
                        val controller = future.get()
                        mediaController = controller
                        _player.value = controller
                        attachListener(controller)
                        syncStateFromPlayer(controller)
                        startPositionTicker()
                        pendingPlayRequest?.let { (track, queue, startInVideo) ->
                            pendingPlayRequest = null
                            playTrackInternal(controller, track, queue, startInVideo)
                        }
                    } catch (t: Throwable) {
                        Log.e("PlaybackController", "MediaController connection failed", t)
                        controllerFuture = null
                        _state.update {
                            it.copy(playbackError = "Unable to connect audio/video engine: ${t.localizedMessage ?: "Unknown error"}")
                        }
                    }
                },
                ContextCompat.getMainExecutor(appContext)
            )
        } catch (t: Throwable) {
            Log.e("PlaybackController", "Failed starting MediaController buildAsync", t)
            controllerFuture = null
        }
    }

    fun updateCatalogAndOffline(
        tracks: List<MediaTrack>,
        offlineEntities: Map<String, OfflineTrackEntity>
    ) {
        trackCatalogMap = tracks.associateBy { it.id }
        offlineMap = offlineEntities
    }

    private fun attachListener(controller: MediaController) {
        controller.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _state.update { it.copy(isPlaying = isPlaying) }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                _state.update {
                    it.copy(
                        isBuffering = playbackState == Player.STATE_BUFFERING,
                        durationMs = controller.duration.coerceAtLeast(
                            it.currentTrack?.durationMs ?: 0L
                        )
                    )
                }
                if (playbackState == Player.STATE_ENDED) {
                    advanceOnTrackEnded(controller)
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val mediaId = mediaItem?.mediaId
                val matched = mediaId?.let { id ->
                    trackCatalogMap[id] ?: _state.value.queue.firstOrNull { it.id == id }
                }
                val activeMode = if (matched?.isYouTube == true && matched.hasVideo &&
                    reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
                ) {
                    _state.value.playbackMode
                } else {
                    _state.value.playbackMode
                }
                _state.update {
                    it.copy(
                        currentTrack = matched ?: it.currentTrack,
                        positionMs = controller.currentPosition.coerceAtLeast(0L),
                        durationMs = controller.duration.coerceAtLeast(matched?.durationMs ?: 0L),
                        playbackMode = activeMode,
                        playbackError = null
                    )
                }
                if (matched != null && matched.isYouTube && matched.audioStreamUrl.isBlank()) {
                    resolveTrackInQueue(matched)
                } else {
                    preResolveNextInQueue(controller)
                }
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                _state.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                _state.update { it.copy(repeatMode = repeatMode) }
            }

            override fun onPlayerError(error: PlaybackException) {
                val active = _state.value.currentTrack
                if (active != null && active.isYouTube && active.audioStreamUrl.isBlank()) {
                    resolveTrackInQueue(active)
                    return
                }
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        playbackError = error.localizedMessage ?: "Playback failed. Check connection or offline file."
                    )
                }
            }
        })
    }

    private fun advanceOnTrackEnded(controller: MediaController) {
        if (controller.repeatMode == Player.REPEAT_MODE_ONE) {
            controller.seekTo(0L)
            controller.play()
            return
        }
        val nextIndex = controller.nextMediaItemIndex
        if (nextIndex != androidx.media3.common.C.INDEX_UNSET) {
            controller.seekTo(nextIndex, 0L)
            controller.play()
        }
    }

    private fun preResolveNextInQueue(controller: MediaController) {
        val resolver = trackResolver ?: return
        val nextIdx = controller.nextMediaItemIndex
        if (nextIdx == androidx.media3.common.C.INDEX_UNSET) return
        val nextId = controller.getMediaItemAt(nextIdx).mediaId
        val nextTrack = _state.value.queue.firstOrNull { it.id == nextId } ?: trackCatalogMap[nextId]
        if (nextTrack != null && nextTrack.isYouTube && nextTrack.audioStreamUrl.isBlank()) {
            scope.launch {
                val resolved = runCatching { resolver(nextTrack) }.getOrNull() ?: return@launch
                if (resolved.audioStreamUrl.isNotBlank()) {
                    trackCatalogMap = trackCatalogMap + (resolved.id to resolved)
                    _state.update { st ->
                        st.copy(queue = st.queue.map { if (it.id == resolved.id) resolved else it })
                    }
                    if (nextIdx < controller.mediaItemCount &&
                        controller.getMediaItemAt(nextIdx).mediaId == resolved.id
                    ) {
                        runCatching {
                            controller.replaceMediaItem(
                                nextIdx,
                                toMediaItem(resolved, _state.value.playbackMode)
                            )
                        }
                    }
                }
            }
        }
    }

    private fun syncStateFromPlayer(controller: MediaController) {
        val currentId = controller.currentMediaItem?.mediaId
        val matched = currentId?.let { trackCatalogMap[it] }
        _state.update {
            it.copy(
                currentTrack = matched ?: it.currentTrack,
                isPlaying = controller.isPlaying,
                isBuffering = controller.playbackState == Player.STATE_BUFFERING,
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                durationMs = controller.duration.coerceAtLeast(matched?.durationMs ?: 0L),
                shuffleEnabled = controller.shuffleModeEnabled,
                repeatMode = controller.repeatMode
            )
        }
    }

    private fun resolveTrackInQueue(unresolved: MediaTrack) {
        val resolver = trackResolver ?: return
        val controller = mediaController ?: return
        scope.launch {
            _state.update { it.copy(isBuffering = true) }
            val resolved = runCatching { resolver(unresolved) }.getOrNull()
            if (resolved != null && resolved.audioStreamUrl.isNotBlank()) {
                trackCatalogMap = trackCatalogMap + (resolved.id to resolved)
                val updatedQueue = _state.value.queue.map { if (it.id == resolved.id) resolved else it }
                val mode = _state.value.playbackMode
                val idx = controller.currentMediaItemIndex
                if (idx >= 0 && controller.currentMediaItem?.mediaId == resolved.id) {
                    runCatching {
                        controller.replaceMediaItem(idx, toMediaItem(resolved, mode))
                        controller.prepare()
                        controller.play()
                    }
                }
                _state.update {
                    it.copy(
                        currentTrack = if (it.currentTrack?.id == resolved.id) resolved else it.currentTrack,
                        queue = updatedQueue,
                        durationMs = resolved.durationMs.takeIf { d -> d > 0L } ?: it.durationMs
                    )
                }
                preResolveNextInQueue(controller)
            } else {
                _state.update {
                    it.copy(
                        isBuffering = false,
                        playbackError = "Unable to load stream for \"${unresolved.title}\""
                    )
                }
            }
        }
    }

    private fun startPositionTicker() {
        positionJob?.cancel()
        positionJob = scope.launch {
            while (isActive) {
                val ctrl = mediaController
                if (ctrl != null) {
                    val pos = ctrl.currentPosition.coerceAtLeast(0L)
                    val dur = ctrl.duration.coerceAtLeast(_state.value.currentTrack?.durationMs ?: 0L)
                    if (pos != _state.value.positionMs || dur != _state.value.durationMs) {
                        _state.update { it.copy(positionMs = pos, durationMs = dur) }
                    }
                }
                delay(350L)
            }
        }
    }

    fun setPreparingTrack(track: MediaTrack, queue: List<MediaTrack>, startInVideo: Boolean = false) {
        val orderedQueue = if (queue.any { it.id == track.id }) queue else listOf(track) + queue
        val initialMode = if ((startInVideo || track.isYouTube) && track.hasVideo) {
            PlaybackMode.VIDEO
        } else {
            PlaybackMode.AUDIO
        }
        _state.update {
            it.copy(
                currentTrack = track,
                queue = orderedQueue,
                playbackMode = initialMode,
                isBuffering = true,
                isPlaying = false,
                positionMs = 0L,
                durationMs = track.durationMs,
                playbackError = null
            )
        }
    }

    fun playTrack(track: MediaTrack, queue: List<MediaTrack>, startInVideo: Boolean = false) {
        val controller = mediaController
        val initialMode = when {
            startInVideo && track.hasVideo -> PlaybackMode.VIDEO
            track.isYouTube && track.hasVideo -> PlaybackMode.VIDEO
            else -> _state.value.playbackMode
        }
        if (controller == null) {
            pendingPlayRequest = Triple(track, queue, initialMode == PlaybackMode.VIDEO)
            _state.update {
                it.copy(
                    currentTrack = track,
                    queue = if (queue.any { q -> q.id == track.id }) queue else listOf(track) + queue,
                    playbackMode = initialMode,
                    isBuffering = true,
                    playbackError = null
                )
            }
            connectIfNeeded()
            return
        }
        playTrackInternal(controller, track, queue, initialMode == PlaybackMode.VIDEO)
    }

    private fun playTrackInternal(
        controller: MediaController,
        track: MediaTrack,
        queue: List<MediaTrack>,
        startInVideo: Boolean
    ) {
        try {
            val orderedQueue = if (queue.any { it.id == track.id }) queue else listOf(track) + queue
            orderedQueue.forEach { t ->
                trackCatalogMap = trackCatalogMap + (t.id to t)
            }
            val startIndex = orderedQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
            val targetMode = when {
                startInVideo && track.hasVideo -> PlaybackMode.VIDEO
                track.isYouTube && track.hasVideo -> PlaybackMode.VIDEO
                else -> _state.value.playbackMode
            }
            val mediaItems = orderedQueue.map { itemTrack ->
                val itemMode = if (itemTrack.id == track.id) targetMode else {
                    if (itemTrack.isYouTube && itemTrack.hasVideo) PlaybackMode.VIDEO else PlaybackMode.AUDIO
                }
                toMediaItem(itemTrack, itemMode)
            }

            _state.update {
                it.copy(
                    currentTrack = track,
                    queue = orderedQueue,
                    playbackMode = targetMode,
                    playbackError = null
                )
            }

            controller.setMediaItems(mediaItems, startIndex, 0L)
            controller.prepare()
            controller.play()
            preResolveNextInQueue(controller)
        } catch (t: Throwable) {
            Log.e("PlaybackController", "Error starting playback", t)
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    playbackError = t.localizedMessage ?: "Failed to start playback"
                )
            }
        }
    }

    fun setPlaybackMode(mode: PlaybackMode) {
        val prevMode = _state.value.playbackMode
        _state.update { it.copy(playbackMode = mode) }
        if (prevMode == mode) return

        val controller = mediaController ?: return
        val track = _state.value.currentTrack ?: return
        val currentUri = controller.currentMediaItem?.localConfiguration?.uri?.toString()
        val desiredUri = resolveUriForTrack(track, mode).toString()

        if (!desiredUri.isBlank() && currentUri != null && currentUri != desiredUri) {
            try {
                val resumePos = controller.currentPosition.coerceAtLeast(0L)
                val shouldPlay = controller.playWhenReady || controller.isPlaying
                val currentIdx = controller.currentMediaItemIndex.coerceAtLeast(0)
                val updatedItem = toMediaItem(track, mode)
                controller.replaceMediaItem(currentIdx, updatedItem)
                controller.seekTo(currentIdx, resumePos)
                controller.prepare()
                controller.playWhenReady = shouldPlay
            } catch (t: Throwable) {
                Log.w("PlaybackController", "Seamless mode swap fallback", t)
            }
        }
    }

    fun togglePlayPause() {
        val controller = mediaController ?: run {
            _state.value.currentTrack?.let { playTrack(it, _state.value.queue) }
            return
        }
        try {
            if (controller.isPlaying) {
                controller.pause()
            } else {
                if (controller.playbackState == Player.STATE_IDLE && _state.value.currentTrack != null) {
                    controller.prepare()
                }
                controller.play()
            }
        } catch (t: Throwable) {
            Log.e("PlaybackController", "Error toggling play/pause", t)
        }
    }

    fun seekTo(positionMs: Long) {
        val controller = mediaController ?: return
        val clamped = positionMs.coerceIn(0L, _state.value.durationMs.coerceAtLeast(1L))
        controller.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
    }

    fun seekBy(deltaMs: Long) {
        val current = mediaController?.currentPosition ?: _state.value.positionMs
        seekTo(current + deltaMs)
    }

    fun skipNext() {
        val controller = mediaController ?: return
        val nextIndex = controller.nextMediaItemIndex
        if (nextIndex != androidx.media3.common.C.INDEX_UNSET) {
            controller.seekTo(nextIndex, 0L)
        } else if (controller.hasNextMediaItem()) {
            controller.seekToNextMediaItem()
        } else if (controller.mediaItemCount > 0) {
            controller.seekTo(0, 0L)
        }
        controller.play()
    }

    fun skipPrevious() {
        val controller = mediaController ?: return
        if (controller.currentPosition > 3000L) {
            controller.seekTo(0L)
        } else {
            val prevIndex = controller.previousMediaItemIndex
            if (prevIndex != androidx.media3.common.C.INDEX_UNSET) {
                controller.seekTo(prevIndex, 0L)
            } else if (controller.hasPreviousMediaItem()) {
                controller.seekToPreviousMediaItem()
            } else {
                controller.seekTo(0L)
            }
        }
    }

    fun toggleShuffle(): Boolean {
        val controller = mediaController ?: return false
        val next = !controller.shuffleModeEnabled
        controller.shuffleModeEnabled = next
        _state.update { it.copy(shuffleEnabled = next) }
        return next
    }

    fun cycleRepeatMode(): Int {
        val controller = mediaController ?: return Player.REPEAT_MODE_OFF
        val next = when (controller.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        controller.repeatMode = next
        _state.update { it.copy(repeatMode = next) }
        return next
    }

    fun clearError() {
        _state.update { it.copy(playbackError = null) }
    }

    private fun resolveUriForTrack(track: MediaTrack, mode: PlaybackMode): Uri {
        val offlineRecord = offlineMap[track.id]
        val localFile = offlineRecord?.localFilePath?.let { File(it) }?.takeIf { it.exists() }
        return when {
            localFile != null -> Uri.fromFile(localFile)
            mode == PlaybackMode.VIDEO && !track.videoStreamUrl.isNullOrBlank() -> Uri.parse(track.videoStreamUrl)
            track.audioStreamUrl.isNotBlank() -> Uri.parse(track.audioStreamUrl)
            !track.videoStreamUrl.isNullOrBlank() -> Uri.parse(track.videoStreamUrl)
            else -> Uri.EMPTY
        }
    }

    @OptIn(UnstableApi::class)
    private fun toMediaItem(track: MediaTrack, mode: PlaybackMode = PlaybackMode.AUDIO): MediaItem {
        val resolvedUri = resolveUriForTrack(track, mode)

        val artworkUri = when {
            track.artworkUri != null -> Uri.parse(track.artworkUri)
            track.artworkResId != null -> Uri.parse("android.resource://${appContext.packageName}/${track.artworkResId}")
            else -> null
        }

        val extrasBundle = Bundle().apply {
            if (mode == PlaybackMode.VIDEO && track.isVideoOnlyMerged && track.audioStreamUrl.isNotBlank()) {
                putString(MergingMediaSourceFactory.EXTRA_MERGED_AUDIO_URI, track.audioStreamUrl)
            }
        }

        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .setGenre(track.genre)
            .setArtworkUri(artworkUri)
            .setExtras(extrasBundle)
            .build()

        return MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(resolvedUri)
            .setMediaMetadata(metadata)
            .build()
    }

    fun release() {
        positionJob?.cancel()
        controllerFuture?.let {
            runCatching { MediaController.releaseFuture(it) }
        }
        controllerFuture = null
        mediaController = null
        _player.value = null
    }
}
