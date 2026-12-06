package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.MediaCatalog
import com.example.data.local.OfflineTrackEntity
import com.example.model.MediaTrack
import com.example.model.RecommendedTrack
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassIconButton
import com.example.ui.components.TrackArtwork
import com.example.ui.components.formatDuration
import com.example.ui.components.shareTrackToSocial
import com.example.ui.theme.CoralHeart
import com.example.ui.theme.EmeraldOffline
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SubtleGlassBorder

@Composable
fun HomeScreen(
    tracks: List<MediaTrack>,
    recommendations: List<RecommendedTrack>,
    youtubeTrendingTracks: List<MediaTrack>,
    isLoadingTrending: Boolean,
    currentTrackId: String?,
    favoriteIds: Set<String>,
    offlineMap: Map<String, OfflineTrackEntity>,
    downloadProgress: Map<String, Float>,
    offlineModeEnabled: Boolean,
    accentColor: Color,
    onOpenSearchTab: () -> Unit,
    onRefreshTrending: () -> Unit,
    onPlayTrack: (MediaTrack, List<MediaTrack>, Boolean) -> Unit,
    onToggleFavorite: (MediaTrack) -> Unit,
    onToggleDownload: (MediaTrack) -> Unit,
    onAddToPlaylist: (MediaTrack) -> Unit,
    onOpenGenrePreferences: () -> Unit,
    onOpenAudioEffects: () -> Unit,
    onToggleOfflineMode: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedGenre by remember { mutableStateOf("All") }
    val genres = remember { listOf("All") + MediaCatalog.availableGenres }

    val filteredTracks = remember(tracks, selectedGenre) {
        if (selectedGenre == "All") tracks else tracks.filter { it.genre.equals(selectedGenre, ignoreCase = true) }
    }
    val featuredTrack = youtubeTrendingTracks.firstOrNull()
        ?: filteredTracks.firstOrNull()
        ?: tracks.firstOrNull()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 152.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "RASmusic",
                        style = MaterialTheme.typography.displaySmall,
                        color = PureWhite,
                        modifier = Modifier.testTag("home_brand_title")
                    )
                    Text(
                        text = if (offlineModeEnabled) "Mode Offline Aktif" else "rspSTREAM • Audio & Video",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (offlineModeEnabled) EmeraldOffline else PureWhite.copy(alpha = 0.72f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassIconButton(
                        icon = if (offlineModeEnabled) Icons.Rounded.OfflinePin else Icons.Rounded.CloudDone,
                        contentDescription = "Toggle Offline Mode",
                        tint = if (offlineModeEnabled) EmeraldOffline else PureWhite,
                        onClick = { onToggleOfflineMode(!offlineModeEnabled) },
                        modifier = Modifier.testTag("home_offline_toggle")
                    )
                    GlassIconButton(
                        icon = Icons.Rounded.Equalizer,
                        contentDescription = "10-Band Equalizer",
                        onClick = onOpenAudioEffects,
                        modifier = Modifier.testTag("open_equalizer_button")
                    )
                    GlassIconButton(
                        icon = Icons.Rounded.Tune,
                        contentDescription = "Music Preferences",
                        onClick = onOpenGenrePreferences,
                        modifier = Modifier.testTag("open_preferences_button")
                    )
                }
            }
        }

        // Glass Search Shortcut Pill -> opens dedicated Search tab
        item {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("home_search_shortcut"),
                cornerRadius = 22.dp,
                tintColor = Color.White.copy(alpha = 0.08f),
                onClick = onOpenSearchTab
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Cari YouTube",
                        tint = accentColor
                    )
                    Text(
                        text = "Cari lagu, video YouTube, artis, atau album...",
                        style = MaterialTheme.typography.bodyLarge,
                        color = PureWhite.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (featuredTrack != null) {
            item {
                FeaturedHeroCard(
                    track = featuredTrack,
                    accentColor = accentColor,
                    onPlayAudio = {
                        val queue = if (featuredTrack.isYouTube) youtubeTrendingTracks else filteredTracks
                        onPlayTrack(featuredTrack, queue, false)
                    },
                    onPlayVideo = {
                        val queue = if (featuredTrack.isYouTube) youtubeTrendingTracks else filteredTracks
                        onPlayTrack(featuredTrack, queue, true)
                    },
                    onShare = { shareTrackToSocial(context, featuredTrack) }
                )
            }
        }

        if (!offlineModeEnabled) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocalFireDepartment,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Trending YouTube",
                                style = MaterialTheme.typography.titleLarge,
                                color = PureWhite
                            )
                        }
                        if (isLoadingTrending) {
                            CircularProgressIndicator(
                                color = accentColor,
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            IconButton(onClick = onRefreshTrending, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Refresh Trending",
                                    tint = accentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    if (youtubeTrendingTracks.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(youtubeTrendingTracks, key = { "yt_trend_${it.id}" }) { ytTrack ->
                                YouTubeTrendingCard(
                                    track = ytTrack,
                                    accentColor = accentColor,
                                    onPlayAudio = { onPlayTrack(ytTrack, youtubeTrendingTracks, false) },
                                    onPlayVideo = { onPlayTrack(ytTrack, youtubeTrendingTracks, true) }
                                )
                            }
                        }
                    } else if (!isLoadingTrending) {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = onOpenSearchTab
                        ) {
                            Text(
                                text = "Ketuk kolom pencarian untuk menemukan & memutar lagu maupun video YouTube asli.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = PureWhite.copy(alpha = 0.75f),
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
            }
        }

        if (recommendations.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Rekomendasi Untuk Anda",
                                style = MaterialTheme.typography.titleLarge,
                                color = PureWhite
                            )
                        }
                        Text(
                            text = "Atur",
                            style = MaterialTheme.typography.labelLarge,
                            color = accentColor,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(onClick = onOpenGenrePreferences)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(recommendations, key = { it.track.id }) { rec ->
                            RecommendationCard(
                                rec = rec,
                                accentColor = accentColor,
                                onClick = {
                                    onPlayTrack(rec.track, recommendations.map { it.track }, rec.track.isYouTube && rec.track.hasVideo)
                                }
                            )
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                genres.forEach { genre ->
                    val selected = genre == selectedGenre
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                if (selected) accentColor.copy(alpha = 0.28f)
                                else Color.White.copy(alpha = 0.08f)
                            )
                            .border(
                                1.dp,
                                if (selected) accentColor.copy(alpha = 0.75f) else SubtleGlassBorder,
                                CircleShape
                            )
                            .clickable { selectedGenre = genre }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = genre,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) PureWhite else PureWhite.copy(alpha = 0.75f)
                        )
                    }
                }
            }
        }

        item {
            Text(
                text = "Dengarkan & Tonton",
                style = MaterialTheme.typography.titleLarge,
                color = PureWhite
            )
        }

        if (filteredTracks.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Belum ada lagu pada filter ini", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (offlineModeEnabled) {
                                "Unduh lagu atau nonaktifkan Mode Offline untuk streaming."
                            } else {
                                "Pilih filter genre lainnya."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = PureWhite.copy(alpha = 0.7f)
                        )
                    }
                }
            }
        } else {
            items(filteredTracks, key = { it.id }) { track ->
                TrackRowCard(
                    track = track,
                    isActive = track.id == currentTrackId,
                    isFavorite = track.id in favoriteIds,
                    isOfflineReady = track.isBundledOffline || track.isLocalDeviceFile || track.id in offlineMap,
                    downloadFraction = downloadProgress[track.id],
                    accentColor = accentColor,
                    onPlay = { onPlayTrack(track, filteredTracks, track.isYouTube && track.hasVideo) },
                    onPlayVideo = { onPlayTrack(track, filteredTracks, true) },
                    onToggleFavorite = { onToggleFavorite(track) },
                    onToggleDownload = { onToggleDownload(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) },
                    onShare = { shareTrackToSocial(context, track) }
                )
            }
        }
    }
}

@Composable
private fun YouTubeTrendingCard(
    track: MediaTrack,
    accentColor: Color,
    onPlayAudio: () -> Unit,
    onPlayVideo: () -> Unit
) {
    GlassCard(
        modifier = Modifier
            .width(204.dp)
            .testTag("yt_trending_card_${track.id}"),
        cornerRadius = 22.dp,
        onClick = onPlayVideo
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Box {
                TrackArtwork(
                    track = track,
                    cornerRadius = 14.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(116.dp)
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.72f))
                        .border(1.dp, accentColor.copy(alpha = 0.7f), CircleShape)
                        .clickable(onClick = onPlayAudio)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Videocam,
                            contentDescription = "Putar Video",
                            tint = accentColor,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (track.durationMs > 0L) formatDuration(track.durationMs) else "STREAM",
                            style = MaterialTheme.typography.labelSmall,
                            color = PureWhite,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                color = PureWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = PureWhite.copy(alpha = 0.68f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FeaturedHeroCard(
    track: MediaTrack,
    accentColor: Color,
    onPlayAudio: () -> Unit,
    onPlayVideo: () -> Unit,
    onShare: () -> Unit
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 28.dp,
        tintColor = accentColor.copy(alpha = 0.14f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            TrackArtwork(
                track = track,
                cornerRadius = 20.dp,
                modifier = Modifier.size(104.dp)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (track.isYouTube) "TRENDING STREAM" else "FEATURED MIX",
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = PureWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${track.artist} • ${track.genre}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PureWhite.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (track.hasVideo) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Brush.horizontalGradient(listOf(accentColor, accentColor.copy(alpha = 0.75f))))
                                .clickable(onClick = onPlayVideo)
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Videocam,
                                contentDescription = "Watch Video",
                                tint = Color.Black,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Video",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.Black,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                            .border(1.dp, SubtleGlassBorder, CircleShape)
                            .clickable(onClick = onPlayAudio)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Play Audio",
                            tint = PureWhite,
                            modifier = Modifier.size(18.dp)
                        )
                        Text("Audio", style = MaterialTheme.typography.labelLarge, color = PureWhite)
                    }
                    IconButton(onClick = onShare, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Share Featured Track",
                            tint = PureWhite.copy(alpha = 0.85f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecommendationCard(
    rec: RecommendedTrack,
    accentColor: Color,
    onClick: () -> Unit
) {
    GlassCard(
        modifier = Modifier
            .width(172.dp)
            .testTag("rec_card_${rec.track.id}"),
        cornerRadius = 22.dp,
        onClick = onClick
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Box {
                TrackArtwork(
                    track = rec.track,
                    cornerRadius = 16.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp)
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.68f))
                        .border(1.dp, accentColor.copy(alpha = 0.7f), CircleShape)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "${rec.matchPercent}% Match",
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = rec.track.title,
                style = MaterialTheme.typography.titleMedium,
                color = PureWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = rec.reason,
                style = MaterialTheme.typography.bodyMedium,
                color = PureWhite.copy(alpha = 0.65f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun TrackRowCard(
    track: MediaTrack,
    isActive: Boolean,
    isFavorite: Boolean,
    isOfflineReady: Boolean,
    downloadFraction: Float?,
    accentColor: Color,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleDownload: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onShare: () -> Unit,
    onPlayVideo: (() -> Unit)? = null
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("track_card_${track.id}"),
        cornerRadius = 20.dp,
        tintColor = if (isActive) accentColor.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.07f),
        onClick = onPlay
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TrackArtwork(
                track = track,
                cornerRadius = 14.dp,
                modifier = Modifier.size(56.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isActive) accentColor else PureWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (track.hasVideo) {
                        Icon(
                            imageVector = Icons.Rounded.Videocam,
                            contentDescription = "Watch Video",
                            tint = accentColor,
                            modifier = Modifier
                                .size(16.dp)
                                .let { mod ->
                                    if (onPlayVideo != null) mod.clickable(onClick = onPlayVideo) else mod
                                }
                        )
                    }
                    if (isOfflineReady) {
                        Icon(
                            imageVector = Icons.Rounded.OfflinePin,
                            contentDescription = "Offline Available",
                            tint = EmeraldOffline,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                Text(
                    text = "${track.artist} • ${if (track.durationMs > 0L) formatDuration(track.durationMs) else "Stream"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PureWhite.copy(alpha = 0.68f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (downloadFraction != null) {
                CircularProgressIndicator(
                    progress = { downloadFraction },
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .size(22.dp),
                    color = accentColor,
                    strokeWidth = 2.5.dp
                )
            } else if (!track.isBundledOffline && !track.isLocalDeviceFile) {
                IconButton(onClick = onToggleDownload) {
                    Icon(
                        imageVector = if (isOfflineReady) Icons.Rounded.OfflinePin else Icons.Rounded.DownloadForOffline,
                        contentDescription = if (isOfflineReady) "Remove Offline Download" else "Download for Offline",
                        tint = if (isOfflineReady) EmeraldOffline else PureWhite.copy(alpha = 0.72f)
                    )
                }
            }

            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Toggle Favorite",
                    tint = if (isFavorite) CoralHeart else PureWhite.copy(alpha = 0.72f)
                )
            }

            IconButton(onClick = onAddToPlaylist) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    contentDescription = "Add to Playlist",
                    tint = PureWhite.copy(alpha = 0.8f)
                )
            }

            IconButton(onClick = onShare) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = "Share Track",
                    tint = PureWhite.copy(alpha = 0.8f)
                )
            }
        }
    }
}
