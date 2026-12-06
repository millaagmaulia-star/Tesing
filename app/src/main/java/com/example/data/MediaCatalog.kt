package com.example.data

import android.content.Context
import com.example.R
import com.example.model.MediaTrack

object MediaCatalog {
    fun getCatalogTracks(context: Context): List<MediaTrack> {
        val rawUri = "android.resource://${context.packageName}/${R.raw.auraplay_ambient_session}"
        return listOf(
            MediaTrack(
                id = "track_neon_horizon",
                title = "Neon Horizon (Spatial AV)",
                artist = "Kairo & Nova",
                album = "Midnight Glass Sessions",
                genre = "Synthwave",
                durationMs = 15_000L,
                artworkResId = R.drawable.img_album_neon_horizon,
                audioStreamUrl = "https://storage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4",
                videoStreamUrl = "https://storage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4",
                hasVideo = true,
                shareUrl = "https://storage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4"
            ),
            MediaTrack(
                id = "track_velvet_echo",
                title = "Velvet Echoes",
                artist = "Soraia",
                album = "Amber Resonance",
                genre = "Electronic",
                durationMs = 15_000L,
                artworkResId = R.drawable.img_album_velvet_echo,
                audioStreamUrl = "https://storage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4",
                videoStreamUrl = "https://storage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4",
                hasVideo = true,
                shareUrl = "https://storage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4"
            ),
            MediaTrack(
                id = "track_solar_drift",
                title = "Solar Drift (Offline Ready)",
                artist = "Aura Ensemble",
                album = "Aurora Suite",
                genre = "Ambient",
                durationMs = 12_000L,
                artworkResId = R.drawable.img_album_solar_drift,
                audioStreamUrl = rawUri,
                videoStreamUrl = null,
                isBundledOffline = true,
                hasVideo = false,
                shareUrl = "https://auraplay.app/track/solar-drift"
            ),
            MediaTrack(
                id = "track_midnight_ocean",
                title = "Midnight Ocean Drive",
                artist = "Vespera",
                album = "Bioluminescence",
                genre = "Chill",
                durationMs = 15_000L,
                artworkResId = R.drawable.img_album_midnight_ocean,
                audioStreamUrl = "https://storage.googleapis.com/gtv-videos-bucket/sample/ForBiggerJoy.mp4",
                videoStreamUrl = "https://storage.googleapis.com/gtv-videos-bucket/sample/ForBiggerJoy.mp4",
                hasVideo = true,
                shareUrl = "https://storage.googleapis.com/gtv-videos-bucket/sample/ForBiggerJoy.mp4"
            ),
            MediaTrack(
                id = "track_jazz_paris",
                title = "Jazz in Paris",
                artist = "Media Right Productions",
                album = "Acoustic Lounge",
                genre = "Jazz",
                durationMs = 113_000L,
                artworkResId = R.drawable.img_album_velvet_echo,
                audioStreamUrl = "https://storage.googleapis.com/exoplayer-test-media-0/Jazz_In_Paris.mp3",
                videoStreamUrl = null,
                hasVideo = false,
                shareUrl = "https://storage.googleapis.com/exoplayer-test-media-0/Jazz_In_Paris.mp3"
            ),
            MediaTrack(
                id = "track_prism_pulse",
                title = "Prism Pulse Live",
                artist = "Aether Collective",
                album = "Glass Stage Tour",
                genre = "Synthwave",
                durationMs = 15_000L,
                artworkResId = R.drawable.img_album_neon_horizon,
                audioStreamUrl = "https://storage.googleapis.com/gtv-videos-bucket/sample/ForBiggerMeltdowns.mp4",
                videoStreamUrl = "https://storage.googleapis.com/gtv-videos-bucket/sample/ForBiggerMeltdowns.mp4",
                hasVideo = true,
                shareUrl = "https://storage.googleapis.com/gtv-videos-bucket/sample/ForBiggerMeltdowns.mp4"
            ),
            MediaTrack(
                id = "track_deep_current",
                title = "Deep Current",
                artist = "Nyx & Lumen",
                album = "Submerged",
                genre = "Ambient",
                durationMs = 60_000L,
                artworkResId = R.drawable.img_album_midnight_ocean,
                audioStreamUrl = "https://storage.googleapis.com/gtv-videos-bucket/sample/SubaruOutbackOnStreetAndDirt.mp4",
                videoStreamUrl = "https://storage.googleapis.com/gtv-videos-bucket/sample/SubaruOutbackOnStreetAndDirt.mp4",
                hasVideo = true,
                shareUrl = "https://storage.googleapis.com/gtv-videos-bucket/sample/SubaruOutbackOnStreetAndDirt.mp4"
            )
        )
    }

    val availableGenres = listOf("Synthwave", "Electronic", "Ambient", "Chill", "Jazz")
}
