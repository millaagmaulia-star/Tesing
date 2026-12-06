package com.example.data.remote

import android.util.Log
import com.example.model.MediaTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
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
    val sourceUrl: String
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

    suspend fun searchYouTube(query: String): Result<List<MediaTrack>> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@runCatching emptyList()
            ensureInitialized()

            val searchExtractor = ServiceList.YouTube.getSearchExtractor(trimmed)
            searchExtractor.fetchPage()

            val items = searchExtractor.initialPage.items
                .filterIsInstance<StreamInfoItem>()
                .filter { !it.url.isNullOrBlank() && !it.name.isNullOrBlank() }

            items.map { item -> item.toMediaTrack(genreLabel = "YouTube Search") }
        }.onFailure { err ->
            Log.w(TAG, "YouTube search failed for query=$query", err)
        }
    }

    suspend fun getSearchSuggestions(query: String): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = query.trim()
            if (trimmed.length < 2) return@runCatching emptyList()
            ensureInitialized()
            val extractor = ServiceList.YouTube.getSuggestionExtractor()
            extractor?.suggestionList(trimmed)?.take(8).orEmpty()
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
                .take(15)

            items.map { item -> item.toMediaTrack(genreLabel = "Trending") }
        }.onFailure { err ->
            Log.w(TAG, "YouTube trending fetch failed", err)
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
                val videoUrl = pickBestVideoUrl(
                    muxedStreams = extractor.videoStreams,
                    hlsUrl = runCatching { extractor.hlsUrl }.getOrNull()
                )
                val resolvedAudio = audioUrl ?: videoUrl
                    ?: error("No playable stream URL found for this video")

                val lengthSeconds = runCatching { extractor.length }.getOrDefault(0L)
                val durationMs = if (lengthSeconds > 0L) lengthSeconds * 1000L else 0L
                val artwork = pickBestThumbnailUrl(runCatching { extractor.thumbnails }.getOrDefault(emptyList()))
                val title = runCatching { extractor.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: "YouTube Stream"
                val artist = runCatching { extractor.uploaderName }.getOrNull()?.takeIf { it.isNotBlank() } ?: "YouTube"

                val resolved = ResolvedYouTubeStream(
                    title = title,
                    artist = artist,
                    durationMs = durationMs,
                    artworkUrl = artwork,
                    audioStreamUrl = resolvedAudio,
                    videoStreamUrl = videoUrl,
                    sourceUrl = youtubeUrl
                )
                resolvedCache[youtubeUrl] = resolved
                resolved
            }.onFailure { err ->
                Log.e(TAG, "Stream resolution failed for $youtubeUrl", err)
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

    private fun pickBestVideoUrl(
        muxedStreams: List<VideoStream>,
        hlsUrl: String?
    ): String? {
        val progressiveMuxed = muxedStreams.filter {
            !it.isVideoOnly &&
                it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP &&
                it.content.isNotBlank()
        }
        val preferred720or360 = progressiveMuxed
            .sortedByDescending { it.height }
            .firstOrNull { it.height in 360..1080 }
            ?: progressiveMuxed.maxByOrNull { it.height }

        return preferred720or360?.content
            ?: hlsUrl?.takeIf { it.isNotBlank() }
    }

    private fun StreamInfoItem.toMediaTrack(genreLabel: String): MediaTrack {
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
            isLocalDeviceFile = false,
            isBundledOffline = false,
            isYouTube = true,
            sourceUrl = watchUrl,
            hasVideo = true,
            shareUrl = watchUrl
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
