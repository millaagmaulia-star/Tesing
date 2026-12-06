package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.OfflineBolt
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.OfflineTrackEntity
import com.example.model.MediaTrack
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassIconButton
import com.example.ui.components.shareTrackToSocial
import com.example.ui.theme.EmeraldOffline
import com.example.ui.theme.PureWhite

@Composable
fun LibraryScreen(
    allTracks: List<MediaTrack>,
    offlineTracksMap: Map<String, OfflineTrackEntity>,
    downloadProgress: Map<String, Float>,
    favoriteIds: Set<String>,
    currentTrackId: String?,
    offlineModeEnabled: Boolean,
    hasMediaPermissions: Boolean,
    accentColor: Color,
    onToggleOfflineMode: (Boolean) -> Unit,
    onRefreshDeviceMedia: () -> Unit,
    onPlayTrack: (MediaTrack) -> Unit,
    onToggleFavorite: (MediaTrack) -> Unit,
    onToggleDownload: (MediaTrack) -> Unit,
    onAddToPlaylist: (MediaTrack) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val permissionsToRequest = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(
            Manifest.permission.READ_MEDIA_AUDIO,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.POST_NOTIFICATIONS
        )
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRefreshDeviceMedia()
    }

    val offlineList = allTracks.filter {
        it.isBundledOffline || it.isLocalDeviceFile || it.id in offlineTracksMap
    }
    val favoriteList = allTracks.filter { it.id in favoriteIds }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 148.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "Library & Offline",
                style = MaterialTheme.typography.displaySmall,
                color = PureWhite
            )
        }

        item {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 24.dp,
                tintColor = if (offlineModeEnabled) EmeraldOffline.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.08f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OfflineBolt,
                            contentDescription = null,
                            tint = if (offlineModeEnabled) EmeraldOffline else accentColor,
                            modifier = Modifier.size(28.dp)
                        )
                        Column {
                            Text("Offline Mode", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                            Text(
                                "Only play downloaded & local device media without internet",
                                style = MaterialTheme.typography.bodyMedium,
                                color = PureWhite.copy(alpha = 0.7f)
                            )
                        }
                    }
                    Switch(
                        checked = offlineModeEnabled,
                        onCheckedChange = onToggleOfflineMode,
                        modifier = Modifier.testTag("library_offline_switch")
                    )
                }
            }
        }

        item {
            GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 24.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(26.dp)
                        )
                        Column {
                            Text("Local Device Audio & Video", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                            Text(
                                text = if (hasMediaPermissions) {
                                    "Device media access granted (${allTracks.count { it.isLocalDeviceFile }} files found)"
                                } else {
                                    "Allow media & notification access to play local songs and videos"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = PureWhite.copy(alpha = 0.7f)
                            )
                        }
                    }
                    if (hasMediaPermissions) {
                        GlassIconButton(
                            icon = Icons.Rounded.Refresh,
                            contentDescription = "Rescan Device Media",
                            onClick = onRefreshDeviceMedia
                        )
                    } else {
                        Button(
                            onClick = { permissionLauncher.launch(permissionsToRequest) },
                            modifier = Modifier.testTag("grant_media_permission_button")
                        ) {
                            Text("Scan")
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Available Offline (${offlineList.size})",
                style = MaterialTheme.typography.titleLarge,
                color = PureWhite
            )
        }

        items(offlineList, key = { "offline_${it.id}" }) { track ->
            TrackRowCard(
                track = track,
                isActive = track.id == currentTrackId,
                isFavorite = track.id in favoriteIds,
                isOfflineReady = true,
                downloadFraction = downloadProgress[track.id],
                accentColor = accentColor,
                onPlay = { onPlayTrack(track) },
                onToggleFavorite = { onToggleFavorite(track) },
                onToggleDownload = { onToggleDownload(track) },
                onAddToPlaylist = { onAddToPlaylist(track) },
                onShare = { shareTrackToSocial(context, track) }
            )
        }

        item {
            Text(
                text = "Favorites (${favoriteList.size})",
                style = MaterialTheme.typography.titleLarge,
                color = PureWhite
            )
        }

        if (favoriteList.isEmpty()) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Tap the heart icon on any track to save your favorites across devices.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PureWhite.copy(alpha = 0.7f),
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(favoriteList, key = { "fav_${it.id}" }) { track ->
                TrackRowCard(
                    track = track,
                    isActive = track.id == currentTrackId,
                    isFavorite = true,
                    isOfflineReady = track.isBundledOffline || track.isLocalDeviceFile || track.id in offlineTracksMap,
                    downloadFraction = downloadProgress[track.id],
                    accentColor = accentColor,
                    onPlay = { onPlayTrack(track) },
                    onToggleFavorite = { onToggleFavorite(track) },
                    onToggleDownload = { onToggleDownload(track) },
                    onAddToPlaylist = { onAddToPlaylist(track) },
                    onShare = { shareTrackToSocial(context, track) }
                )
            }
        }
    }
}
