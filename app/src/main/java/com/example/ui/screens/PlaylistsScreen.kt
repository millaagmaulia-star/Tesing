package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.Button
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.MediaTrack
import com.example.model.SyncedPlaylist
import com.example.ui.components.CreatePlaylistDialog
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassIconButton
import com.example.ui.components.TrackArtwork
import com.example.ui.components.formatDuration
import com.example.ui.theme.PureWhite
import com.example.ui.viewmodel.UiState

@Composable
fun PlaylistsScreen(
    playlistsState: UiState<List<SyncedPlaylist>>,
    allTracks: List<MediaTrack>,
    accentColor: Color,
    onCreatePlaylist: (String, String) -> Unit,
    onRenamePlaylist: (SyncedPlaylist, String, String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onRemoveTrackFromPlaylist: (SyncedPlaylist, MediaTrack) -> Unit,
    onPlayPlaylist: (List<MediaTrack>, MediaTrack) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedPlaylistId by remember { mutableStateOf<String?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingPlaylist by remember { mutableStateOf<SyncedPlaylist?>(null) }

    val trackLookup = remember(allTracks) { allTracks.associateBy { it.id } }

    if (showCreateDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, desc ->
                onCreatePlaylist(name, desc)
                showCreateDialog = false
            }
        )
    }

    editingPlaylist?.let { target ->
        CreatePlaylistDialog(
            initialTitle = target.name,
            initialDescription = target.description,
            dialogTitle = "Edit Playlist",
            confirmLabel = "Save",
            onDismiss = { editingPlaylist = null },
            onConfirm = { name, desc ->
                onRenamePlaylist(target, name, desc)
                editingPlaylist = null
            }
        )
    }

    val playlists = (playlistsState as? UiState.Success)?.data.orEmpty()
    val selectedPlaylist = playlists.firstOrNull { it.id == selectedPlaylistId }

    if (selectedPlaylist != null) {
        BackHandler { selectedPlaylistId = null }
        val playlistTracks = selectedPlaylist.trackIds.mapNotNull { trackLookup[it] }

        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 148.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    GlassIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to Playlists",
                        onClick = { selectedPlaylistId = null }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassIconButton(
                            icon = Icons.Rounded.Edit,
                            contentDescription = "Edit Playlist",
                            onClick = { editingPlaylist = selectedPlaylist }
                        )
                        GlassIconButton(
                            icon = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete Playlist",
                            onClick = {
                                onDeletePlaylist(selectedPlaylist.id)
                                selectedPlaylistId = null
                            }
                        )
                    }
                }
            }

            item {
                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 26.dp,
                    tintColor = accentColor.copy(alpha = 0.16f)
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(selectedPlaylist.name, style = MaterialTheme.typography.headlineMedium, color = PureWhite)
                        if (selectedPlaylist.description.isNotBlank()) {
                            Text(
                                selectedPlaylist.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = PureWhite.copy(alpha = 0.75f)
                            )
                        }
                        Text(
                            "${playlistTracks.size} tracks • Synced across devices",
                            style = MaterialTheme.typography.labelLarge,
                            color = accentColor
                        )
                        if (playlistTracks.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Button(
                                onClick = { onPlayPlaylist(playlistTracks, playlistTracks.first()) },
                                shape = CircleShape
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Play All")
                            }
                        }
                    }
                }
            }

            if (playlistTracks.isEmpty()) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "This playlist is empty. Tap the playlist icon on any track to add songs or videos.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = PureWhite.copy(alpha = 0.72f),
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                }
            } else {
                items(playlistTracks, key = { "pl_${selectedPlaylist.id}_${it.id}" }) { track ->
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 18.dp,
                        onClick = { onPlayPlaylist(playlistTracks, track) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TrackArtwork(track = track, cornerRadius = 12.dp, modifier = Modifier.size(50.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    track.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = PureWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    "${track.artist} • ${formatDuration(track.durationMs)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = PureWhite.copy(alpha = 0.65f)
                                )
                            }
                            IconButton(onClick = { onRemoveTrackFromPlaylist(selectedPlaylist, track) }) {
                                Icon(
                                    imageVector = Icons.Rounded.RemoveCircleOutline,
                                    contentDescription = "Remove from playlist",
                                    tint = PureWhite.copy(alpha = 0.75f)
                                )
                            }
                        }
                    }
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 148.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Synced Playlists",
                        style = MaterialTheme.typography.displaySmall,
                        color = PureWhite
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudDone,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Real-time cloud sync enabled",
                            style = MaterialTheme.typography.bodyMedium,
                            color = PureWhite.copy(alpha = 0.7f)
                        )
                    }
                }
                GlassIconButton(
                    icon = Icons.Rounded.Add,
                    contentDescription = "Create Playlist",
                    tint = accentColor,
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.testTag("create_playlist_button")
                )
            }
        }

        when (playlistsState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = accentColor)
                    }
                }
            }
            is UiState.Error -> {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = playlistsState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            }
            is UiState.Success -> {
                if (playlistsState.data.isEmpty()) {
                    item {
                        GlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = 24.dp,
                            onClick = { showCreateDialog = true }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.QueueMusic,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(40.dp)
                                )
                                Text("Create Your First Playlist", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    "Organize audio & video tracks and access them seamlessly on every device.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = PureWhite.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }
                } else {
                    items(playlistsState.data, key = { it.id }) { playlist ->
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("playlist_card_${playlist.id}"),
                            cornerRadius = 22.dp,
                            onClick = { selectedPlaylistId = playlist.id }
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
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(accentColor.copy(alpha = 0.22f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.QueueMusic,
                                            contentDescription = null,
                                            tint = accentColor,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            playlist.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = PureWhite,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            "${playlist.trackIds.size} tracks" +
                                                if (playlist.description.isNotBlank()) " • ${playlist.description}" else "",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = PureWhite.copy(alpha = 0.68f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                IconButton(onClick = { editingPlaylist = playlist }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = "Edit Playlist",
                                        tint = PureWhite.copy(alpha = 0.75f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
