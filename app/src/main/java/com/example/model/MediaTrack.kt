package com.example.model

import androidx.annotation.DrawableRes

enum class PlaybackMode {
    AUDIO,
    VIDEO
}

enum class DownloadFormat(val label: String, val extension: String) {
    AUDIO_M4A("Audio (M4A)", "m4a"),
    VIDEO_MP4("Video (MP4)", "mp4")
}

enum class SearchFilterType(val label: String, val ytFilter: String?) {
    ALL("Semua", null),
    SONGS("Lagu", "music_songs"),
    VIDEOS("Video", "videos"),
    ALBUMS("Album", "music_albums"),
    ARTISTS("Artis", "music_artists"),
    PLAYLISTS("Playlist", "playlists")
}

data class MediaTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String,
    val durationMs: Long,
    @DrawableRes val artworkResId: Int? = null,
    val artworkUri: String? = null,
    val audioStreamUrl: String,
    val videoStreamUrl: String? = null,
    val isVideoOnlyMerged: Boolean = false,
    val isLocalDeviceFile: Boolean = false,
    val isBundledOffline: Boolean = false,
    val isYouTube: Boolean = false,
    val sourceUrl: String? = null,
    val hasVideo: Boolean = videoStreamUrl != null,
    val shareUrl: String = sourceUrl ?: audioStreamUrl,
    val itemCategory: String = if (hasVideo) "video" else "song"
)

data class RecommendedTrack(
    val track: MediaTrack,
    val matchPercent: Int,
    val reason: String
)
