package com.example.media

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import com.example.data.remote.OkHttpDownloaderImpl

@UnstableApi
class MergingMediaSourceFactory(context: Context) : MediaSource.Factory {

    private val httpFactory = DefaultHttpDataSource.Factory()
        .setUserAgent(OkHttpDownloaderImpl.MODERN_USER_AGENT)
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(15_000)
        .setReadTimeoutMs(25_000)

    private val dataSourceFactory = DefaultDataSource.Factory(context.applicationContext, httpFactory)
    private val delegate = DefaultMediaSourceFactory(dataSourceFactory)

    override fun setDrmSessionManagerProvider(drmSessionManagerProvider: DrmSessionManagerProvider): MediaSource.Factory {
        delegate.setDrmSessionManagerProvider(drmSessionManagerProvider)
        return this
    }

    override fun setLoadErrorHandlingPolicy(loadErrorHandlingPolicy: LoadErrorHandlingPolicy): MediaSource.Factory {
        delegate.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
        return this
    }

    override fun getSupportedTypes(): IntArray = delegate.supportedTypes

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val mergedAudioUri = mediaItem.mediaMetadata.extras?.getString(EXTRA_MERGED_AUDIO_URI)
        val primarySource = delegate.createMediaSource(mediaItem)
        if (!mergedAudioUri.isNullOrBlank()) {
            val audioItem = MediaItem.Builder()
                .setMediaId("${mediaItem.mediaId}_audio")
                .setUri(Uri.parse(mergedAudioUri))
                .build()
            val audioSource = delegate.createMediaSource(audioItem)
            return MergingMediaSource(true, true, primarySource, audioSource)
        }
        return primarySource
    }

    companion object {
        const val EXTRA_MERGED_AUDIO_URI = "rasmusic_merged_audio_uri"
    }
}
