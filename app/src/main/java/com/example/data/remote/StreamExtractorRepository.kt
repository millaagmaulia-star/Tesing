package com.example.data.remote

import android.util.Log
import com.example.model.MediaTrack
import com.example.model.SearchFilterType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.VideoStream
import java.util.concurrent.ConcurrentHashMap

data class ResolvedYouTubeStream(
    val title: String,
    val artist: String,
    val durationMs: Long,
    val artworkUrl: String?,
    val audioStreamUrl: String,
    val videoStreamUrl: String?,
    val isVideoOnlyMerged: Boolean,
    val sourceUrl: String,
    val relatedTracks: List<MediaTrack> = emptyList()
)

data class YouTubeSearchPage(
    val tracks: List<MediaTrack>,
    val nextPage: Page?
)

class StreamExtractorRepository {

    private val resolvedCache = ConcurrentHashMap<String, ResolvedYouTubeStream>()

    @Volatile
    private var initialized = false

    private val initLock = Any()

    fun ensureInitialized() {
        if (initialized) return
        synchronized(initLock) {
            if (initialized) return
            try {
                NewPipe.init(OkHttpDownloaderImpl())
                initialized = true
                Log.d(TAG, "NewPipe initialized successfully")
            } catch (t: Throwable) {
                Log.e(TAG, "Safe catch during NewPipe.init", t)
            }
        }
    }

    suspend fun searchYouTube(
        query: String,
        filterType: SearchFilterType = SearchFilterType.ALL,
        page: Page? = null
    ): Result<YouTubeSearchPage> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@runCatching YouTubeSearchPage(emptyList(), null)
            ensureInitialized()

            val contentFilter = when (filterType) {
                SearchFilterType.ALL -> listOf(YoutubeSearchQueryHandlerFactory.ALL)
                SearchFilterType.SONGS -> listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS)
                SearchFilterType.VIDEOS -> listOf(YoutubeSearchQueryHandlerFactory.VIDEOS)
                SearchFilterType.ALBUMS -> listOf(YoutubeSearchQueryHandlerFactory.MUSIC_ALBUMS)
                SearchFilterType.ARTISTS -> listOf(YoutubeSearchQueryHandlerFactory.MUSIC_ARTISTS)
                SearchFilterType.PLAYLISTS -> listOf(YoutubeSearchQueryHandlerFactory.PLAYLISTS)
            }

            val extractor = ServiceList.YouTube.getSearchExtractor(trimmed, contentFilter, "")
            val itemsPage = if (page == null) {
                extractor.fetchPage()
                extractor.initialPage
            } else {
                extractor.getPage(page)
            }

            val mapped = itemsPage.items.mapNotNull { item ->
                mapInfoItemToTrack(item, filterType)
            }
            YouTubeSearchPage(
                tracks = mapped,
                nextPage = if (itemsPage.hasNextPage()) itemsPage.nextPage else null
            )
        }.onFailure { err ->
            Log.w(TAG, "YouTube search failed for query=$query filter=$filterType", err)
        }
    }

    suspend fun getSearchSuggestions(query: String): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = query.trim()
            if (trimmed.length < 2) return@runCatching emptyList()
            ensureInitialized()
            val extractor = ServiceList.YouTube.getSuggestionExtractor()
            extractor?.suggestionList(trimmed)?.take(10).orEmpty()
        }.onFailure { err ->
            Log.w(TAG, "YouTube suggestions failed for query=$query", err)
        }
    }

    suspend fun getTrendingYouTube(): Result<List<MediaTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInitialized()
            val kioskExtractor = ServiceList.YouTube.kioskList.defaultKioskExtractor
            kioskExtractor.fetchPage()
            val items = kioskExtractor.initialPage.items
                .filterIsInstance<StreamInfoItem>()
                .filter { !it.url.isNullOrBlank() && !it.name.isNullOrBlank() }
                .take(20)

            items.map { item -> item.toMediaTrack(genreLabel = "Trending", category = "video") }
        }.onFailure { err ->
            Log.w(TAG, "YouTube trending fetch failed", err)
        }
    }

    suspend fun resolveCollectionTracks(item: MediaTrack): Result<List<MediaTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInitialized()
            val targetUrl = item.sourceUrl ?: item.shareUrl
            when (item.itemCategory) {
                "playlist", "album" -> {
                    val playlistExtractor = ServiceList.YouTube.getPlaylistExtractor(targetUrl)
                    playlistExtractor.fetchPage()
                    playlistExtractor.initialPage.items
                        .filterIsInstance<StreamInfoItem>()
                        .filter { !it.url.isNullOrBlank() }
                        .map { it.toMediaTrack(genreLabel = item.title, category = "song") }
                }
                "artist" -> {
                    val page = searchYouTube(item.title, SearchFilterType.SONGS).getOrThrow()
                    if (page.tracks.isNotEmpty()) page.tracks
                    else searchYouTube(item.title, SearchFilterType.ALL).getOrThrow().tracks
                }
                else -> listOf(item)
            }
        }
    }

    suspend fun resolveYouTubeStream(youtubeUrl: String): Result<ResolvedYouTubeStream> =
        withContext(Dispatchers.IO) {
            runCatching {
                resolvedCache[youtubeUrl]?.let { return@runCatching it }
                ensureInitialized()

                val extractor = ServiceList.YouTube.getStreamExtractor(youtubeUrl)
                extractor.fetchPage()

                val audioUrl = pickBestAudioUrl(extractor.audioStreams)
                val muxedVideoUrl = pickBestMuxedVideoUrl(extractor.videoStreams)
                val videoOnlyUrl = if (muxedVideoUrl == null && audioUrl != null) {
                    pickBestVideoOnlyUrl(extractor.videoOnlyStreams)
                } else {
                    null
                }
                val hlsUrl = runCatching { extractor.hlsUrl }.getOrNull()?.takeIf { it.isNotBlank() }

                val finalVideoUrl = muxedVideoUrl ?: videoOnlyUrl ?: hlsUrl
                val isMergedVideoOnly = muxedVideoUrl == null && videoOnlyUrl != null && audioUrl != null
                val resolvedAudio = audioUrl ?: muxedVideoUrl ?: hlsUrl
                    ?: error("No playable stream URL found for this video")

                val lengthSeconds = runCatching { extractor.length }.getOrDefault(0L)
                val durationMs = if (lengthSeconds > 0L) lengthSeconds * 1000L else 0L
                val artwork = pickBestThumbnailUrl(runCatching { extractor.thumbnails }.getOrDefault(emptyList()))
                val title = runCatching { extractor.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: "YouTube Stream"
                val artist = runCatching { extractor.uploaderName }.getOrNull()?.takeIf { it.isNotBlank() } ?: "YouTube"
                val relatedItems = runCatching {
                    extractor.relatedItems?.items
                        ?.filterIsInstance<StreamInfoItem>()
                        ?.filter { !it.url.isNullOrBlank() && !it.name.isNullOrBlank() && it.url != youtubeUrl }
                        ?.take(15)
                        ?.map { it.toMediaTrack(genreLabel = "Up Next", category = "video") }
                        .orEmpty()
                }.getOrDefault(emptyList())

                val resolved = ResolvedYouTubeStream(
                    title = title,
                    artist = artist,
                    durationMs = durationMs,
                    artworkUrl = artwork,
                    audioStreamUrl = resolvedAudio,
                    videoStreamUrl = finalVideoUrl,
                    isVideoOnlyMerged = isMergedVideoOnly,
                    sourceUrl = youtubeUrl,
                    relatedTracks = relatedItems
                )
                resolvedCache[youtubeUrl] = resolved
                resolved
            }.onFailure { err ->
                Log.e(TAG, "Stream resolution failed for $youtubeUrl", err)
            }
        }

    suspend fun getRelatedTracks(youtubeUrl: String): Result<List<MediaTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            val cached = resolvedCache[youtubeUrl]
            if (cached != null && cached.relatedTracks.isNotEmpty()) {
                return@runCatching cached.relatedTracks
            }
            resolveYouTubeStream(youtubeUrl).getOrThrow().relatedTracks
        }
    }

    private fun pickBestAudioUrl(streams: List<AudioStream>): String? {
        val progressive = streams.filter {
            it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.content.isNotBlank()
        }
        val m4aPreferred = progressive
            .filter { it.format?.name?.contains("M4A", ignoreCase = true) == true }
            .maxByOrNull { it.averageBitrate }
        val fallbackBest = progressive.maxByOrNull { it.averageBitrate }
        return (m4aPreferred ?: fallbackBest ?: streams.firstOrNull { it.content.isNotBlank() })?.content
    }

    private fun pickBestMuxedVideoUrl(muxedStreams: List<VideoStream>): String? {
        val progressiveMuxed = muxedStreams.filter {
            !it.isVideoOnly &&
                it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP &&
                it.content.isNotBlank()
        }
        return progressiveMuxed
            .sortedByDescending { it.height }
            .firstOrNull { it.height in 360..1080 }
            ?.content
            ?: progressiveMuxed.maxByOrNull { it.height }?.content
    }

    private fun pickBestVideoOnlyUrl(videoOnlyStreams: List<VideoStream>): String? {
        val progressive = videoOnlyStreams.filter {
            it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP &&
                it.content.isNotBlank() &&
                it.format?.name?.contains("MPEG_4", ignoreCase = true) == true
        }
        val candidates = progressive.ifEmpty {
            videoOnlyStreams.filter {
                it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.content.isNotBlank()
            }
        }
        return candidates
            .sortedByDescending { it.height }
            .firstOrNull { it.height in 360..1080 }
            ?.content
            ?: candidates.maxByOrNull { it.height }?.content
    }

    private fun mapInfoItemToTrack(item: InfoItem, filterType: SearchFilterType): MediaTrack? {
        return when (item) {
            is StreamInfoItem -> {
                if (item.url.isNullOrBlank() || item.name.isNullOrBlank()) return null
                val cat = when (filterType) {
                    SearchFilterType.SONGS -> "song"
                    else -> "video"
                }
                item.toMediaTrack(genreLabel = filterType.label, category = cat)
            }
            is PlaylistInfoItem -> {
                if (item.url.isNullOrBlank() || item.name.isNullOrBlank()) return null
                val cat = if (filterType == SearchFilterType.ALBUMS) "album" else "playlist"
                MediaTrack(
                    id = "yt_pl_${item.url.hashCode()}",
                    title = item.name,
                    artist = item.uploaderName ?: "${item.streamCount} tracks",
                    album = if (cat == "album") "YouTube Album" else "YouTube Playlist",
                    genre = filterType.label,
                    durationMs = 0L,
                    artworkUri = pickBestThumbnailUrl(item.thumbnails),
                    audioStreamUrl = "",
                    videoStreamUrl = null,
                    isYouTube = true,
                    sourceUrl = item.url,
                    hasVideo = false,
                    shareUrl = item.url,
                    itemCategory = cat
                )
            }
            is ChannelInfoItem -> {
                if (item.url.isNullOrBlank() || item.name.isNullOrBlank()) return null
                MediaTrack(
                    id = "yt_ch_${item.url.hashCode()}",
                    title = item.name,
                    artist = "Channel • ${item.subscriberCount.coerceAtLeast(0L)} subscribers",
                    album = "YouTube Artist",
                    genre = "Artis",
                    durationMs = 0L,
                    artworkUri = pickBestThumbnailUrl(item.thumbnails),
                    audioStreamUrl = "",
                    videoStreamUrl = null,
                    isYouTube = true,
                    sourceUrl = item.url,
                    hasVideo = false,
                    shareUrl = item.url,
                    itemCategory = "artist"
                )
            }
            else -> null
        }
    }

    private fun StreamInfoItem.toMediaTrack(genreLabel: String, category: String): MediaTrack {
        val watchUrl = this.url.orEmpty()
        val videoId = extractVideoId(watchUrl)
        val bestThumb = pickBestThumbnailUrl(this.thumbnails)
            ?: videoId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }
        val durationMs = if (this.duration > 0L) this.duration * 1000L else 0L
        val cached = resolvedCache[watchUrl]

        return MediaTrack(
            id = "yt_${videoId ?: watchUrl.hashCode()}",
            title = this.name ?: "Untitled Video",
            artist = this.uploaderName ?: "YouTube Creator",
            album = "YouTube",
            genre = genreLabel,
            durationMs = if (cached != null && cached.durationMs > 0L) cached.durationMs else durationMs,
            artworkResId = null,
            artworkUri = cached?.artworkUrl ?: bestThumb,
            audioStreamUrl = cached?.audioStreamUrl.orEmpty(),
            videoStreamUrl = cached?.videoStreamUrl,
            isVideoOnlyMerged = cached?.isVideoOnlyMerged ?: false,
            isLocalDeviceFile = false,
            isBundledOffline = false,
            isYouTube = true,
            sourceUrl = watchUrl,
            hasVideo = true,
            shareUrl = watchUrl,
            itemCategory = category
        )
    }

    private fun pickBestThumbnailUrl(thumbnails: List<Image>): String? {
        if (thumbnails.isEmpty()) return null
        return thumbnails
            .filter { it.url.isNotBlank() }
            .maxByOrNull { it.width.coerceAtLeast(1) * it.height.coerceAtLeast(1) }
            ?.url
    }

    private fun extractVideoId(url: String): String? {
        val vMatch = Regex("[?&]v=([a-zA-Z0-9_-]{6,})").find(url)
        if (vMatch != null) return vMatch.groupValues[1]
        val shortMatch = Regex("youtu\\.be/([a-zA-Z0-9_-]{6,})").find(url)
        return shortMatch?.groupValues?.getOrNull(1)
    }

    companion object {
        private const val TAG = "StreamExtractorRepo"
    }
}
