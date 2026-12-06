package com.example.model

import androidx.annotation.DrawableRes

enum class PlaybackMode {
    AUDIO,
    VIDEO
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
    val isLocalDeviceFile: Boolean = false,
    val isBundledOffline: Boolean = false,
    val isYouTube: Boolean = false,
    val sourceUrl: String? = null,
    val hasVideo: Boolean = videoStreamUrl != null,
    val shareUrl: String = sourceUrl ?: audioStreamUrl
)

data class RecommendedTrack(
    val track: MediaTrack,
    val matchPercent: Int,
    val reason: String
)
