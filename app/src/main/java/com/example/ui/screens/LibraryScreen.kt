package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.OfflineBolt
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.OfflineTrackEntity
import com.example.model.EqPreset
import com.example.model.EqualizerState
import com.example.model.MediaTrack
import com.example.model.SyncedPlaylist
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassIconButton
import com.example.ui.components.shareTrackToSocial
import com.example.ui.theme.EmeraldOffline
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SubtleGlassBorder
import com.example.ui.viewmodel.UiState

private enum class LibrarySubTab(val label: String) {
    LOCAL_OFFLINE("Lokal & Offline"),
    PLAYLISTS("Playlist"),
    PRESETS("Preset EQ")
}

@Composable
fun LibraryScreen(
    allTracks: List<MediaTrack>,
    offlineTracksMap: Map<String, OfflineTrackEntity>,
    downloadProgress: Map<String, Float>,
    favoriteIds: Set<String>,
    playlistsState: UiState<List<SyncedPlaylist>>,
    eqState: EqualizerState,
    currentTrackId: String?,
    offlineModeEnabled: Boolean,
    hasMediaPermissions: Boolean,
    accentColor: Color,
    onToggleOfflineMode: (Boolean) -> Unit,
    onRefreshDeviceMedia: () -> Unit,
    onPlayTrack: (MediaTrack, List<MediaTrack>) -> Unit,
    onToggleFavorite: (MediaTrack) -> Unit,
    onToggleDownload: (MediaTrack) -> Unit,
    onAddToPlaylist: (MediaTrack) -> Unit,
    onCreatePlaylist: (String, String) -> Unit,
    onRenamePlaylist: (SyncedPlaylist, String, String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onRemoveTrackFromPlaylist: (SyncedPlaylist, MediaTrack) -> Unit,
    onPlayPlaylist: (List<MediaTrack>, MediaTrack) -> Unit,
    onSelectEqPreset: (EqPreset) -> Unit,
    onDeleteEqPreset: (EqPreset) -> Unit,
    onOpenEqualizer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var subTab by remember { mutableStateOf(LibrarySubTab.LOCAL_OFFLINE) }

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

    val downloadedTracksFromDb = offlineTracksMap.values.map { entity ->
        val existing = allTracks.firstOrNull { it.id == entity.trackId }
        existing ?: MediaTrack(
            id = entity.trackId,
            title = entity.title.ifBlank { "Offline Media" },
            artist = entity.artist.ifBlank { "RASmusic Download" },
            album = "Unduhan (${entity.formatLabel})",
            genre = entity.formatLabel,
            durationMs = 0L,
            artworkUri = entity.artworkUri,
            audioStreamUrl = entity.localFilePath,
            videoStreamUrl = if (entity.formatLabel == "MP4") entity.localFilePath else null,
            hasVideo = entity.formatLabel == "MP4"
        )
    }
    val offlineList = (allTracks.filter {
        it.isBundledOffline || it.isLocalDeviceFile || it.id in offlineTracksMap
    } + downloadedTracksFromDb).distinctBy { it.id }
    val activeDownloadItems = offlineTracksMap.values.filter {
        it.status == "DOWNLOADING" || it.trackId in downloadProgress
    }
    val favoriteList = allTracks.filter { it.id in favoriteIds }

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Perpustakaan",
                style = MaterialTheme.typography.displaySmall,
                color = PureWhite
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LibrarySubTab.entries.forEach { tab ->
                    val selected = tab == subTab
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                if (selected) accentColor.copy(alpha = 0.28f)
                                else Color.White.copy(alpha = 0.08f)
                            )
                            .border(
                                1.dp,
                                if (selected) accentColor.copy(alpha = 0.8f) else SubtleGlassBorder,
                                CircleShape
                            )
                            .clickable { subTab = tab }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) PureWhite else PureWhite.copy(alpha = 0.75f),
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }

        when (subTab) {
            LibrarySubTab.PLAYLISTS -> {
                PlaylistsScreen(
                    playlistsState = playlistsState,
                    allTracks = allTracks,
                    accentColor = accentColor,
                    onCreatePlaylist = onCreatePlaylist,
                    onRenamePlaylist = onRenamePlaylist,
                    onDeletePlaylist = onDeletePlaylist,
                    onRemoveTrackFromPlaylist = onRemoveTrackFromPlaylist,
                    onPlayPlaylist = onPlayPlaylist,
                    modifier = Modifier.weight(1f)
                )
            }

            LibrarySubTab.PRESETS -> {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 152.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 22.dp,
                            tintColor = accentColor.copy(alpha = 0.16f),
                            onClick = onOpenEqualizer
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(Icons.Rounded.Equalizer, contentDescription = null, tint = accentColor)
                                    Column {
                                        Text("Buka 10-Band DSP Equalizer", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                                        Text("Atur 10 slider frekuensi & Subwoofer Boost", style = MaterialTheme.typography.bodyMedium, color = PureWhite.copy(alpha = 0.72f))
                                    }
                                }
                            }
                        }
                    }

                    items(eqState.savedPresets, key = { "lib_preset_${it.id}" }) { preset ->
                        val active = eqState.activePresetId == preset.id
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 18.dp,
                            tintColor = if (active) accentColor.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.07f),
                            onClick = { onSelectEqPreset(preset) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = preset.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (active) accentColor else PureWhite
                                    )
                                    Text(
                                        text = "${if (preset.isBuiltIn) "Bawaan" else "Tersimpan"} • Subwoofer ${preset.subwooferPercent.toInt()}% • Pre-Amp ${preset.preAmpDb.toInt()}dB",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = PureWhite.copy(alpha = 0.68f)
                                    )
                                }
                                if (!preset.isBuiltIn) {
                                    IconButton(onClick = { onDeleteEqPreset(preset) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Hapus Preset",
                                            tint = Color(0xFFFF6B81)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            LibrarySubTab.LOCAL_OFFLINE -> {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 152.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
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
                                            "Putar hanya media lokal & unduhan tanpa internet",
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
                                        Text("File Audio & Video Perangkat", style = MaterialTheme.typography.titleMedium, color = PureWhite)
                                        Text(
                                            text = if (hasMediaPermissions) {
                                                "${allTracks.count { it.isLocalDeviceFile }} file perangkat ditemukan"
                                            } else {
                                                "Izinkan akses media untuk memutar lagu & video di HP"
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = PureWhite.copy(alpha = 0.7f)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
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

                    if (activeDownloadItems.isNotEmpty()) {
                        item {
                            Text(
                                text = "Status Unduhan Aktif (${activeDownloadItems.size})",
                                style = MaterialTheme.typography.titleLarge,
                                color = PureWhite
                            )
                        }
                        items(activeDownloadItems, key = { "dl_status_${it.trackId}" }) { item ->
                            val progress = downloadProgress[item.trackId] ?: 0.08f
                            GlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                cornerRadius = 18.dp,
                                tintColor = accentColor.copy(alpha = 0.14f)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = item.title.ifBlank { "Mengunduh media..." },
                                            style = MaterialTheme.typography.titleMedium,
                                            color = PureWhite,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "${item.formatLabel} • ${(progress * 100).toInt()}%",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = accentColor
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        color = accentColor,
                                        trackColor = Color.White.copy(alpha = 0.16f),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Text(
                            text = "Tersedia Offline & Unduhan (${offlineList.size})",
                            style = MaterialTheme.typography.titleLarge,
                            color = PureWhite
                        )
                    }

                    items(offlineList, key = { "offline_${it.id}" }) { track ->
                        val offlineMeta = offlineTracksMap[track.id]
                        val displayTrack = if (offlineMeta != null && offlineMeta.status == "COMPLETED") {
                            val sizeMb = offlineMeta.fileSizeBytes / (1024.0 * 1024.0)
                            val sizeText = if (sizeMb >= 0.1) String.format("%.1f MB", sizeMb) else "Tersimpan"
                            track.copy(album = "${offlineMeta.formatLabel} • $sizeText")
                        } else {
                            track
                        }
                        TrackRowCard(
                            track = displayTrack,
                            isActive = track.id == currentTrackId,
                            isFavorite = track.id in favoriteIds,
                            isOfflineReady = offlineMeta?.status != "FAILED",
                            downloadFraction = downloadProgress[track.id],
                            accentColor = accentColor,
                            onPlay = { onPlayTrack(track, offlineList) },
                            onToggleFavorite = { onToggleFavorite(track) },
                            onToggleDownload = { onToggleDownload(track) },
                            onAddToPlaylist = { onAddToPlaylist(track) },
                            onShare = { shareTrackToSocial(context, track) }
                        )
                    }

                    item {
                        Text(
                            text = "Favorit (${favoriteList.size})",
                            style = MaterialTheme.typography.titleLarge,
                            color = PureWhite
                        )
                    }

                    if (favoriteList.isEmpty()) {
                        item {
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Ketuk ikon hati pada lagu atau video apa pun untuk menyimpannya ke Favorit.",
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
                                onPlay = { onPlayTrack(track, favoriteList) },
                                onToggleFavorite = { onToggleFavorite(track) },
                                onToggleDownload = { onToggleDownload(track) },
                                onAddToPlaylist = { onAddToPlaylist(track) },
                                onShare = { shareTrackToSocial(context, track) }
                            )
                        }
                    }
                }
            }
        }
    }
}
