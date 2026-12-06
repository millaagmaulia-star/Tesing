package com.example.ui.components

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.MediaCatalog
import com.example.model.DownloadFormat
import com.example.model.MediaTrack
import com.example.model.SyncedPlaylist
import com.example.ui.theme.DeepSlateGlass
import com.example.ui.theme.PureWhite

fun shareTrackToSocial(context: Context, track: MediaTrack) {
    val modeLabel = if (track.hasVideo) "Music & Video" else "Audio"
    val message = "Listening to \"${track.title}\" by ${track.artist} ($modeLabel) on RASmusic\n${track.shareUrl}"
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "RASmusic — ${track.title}")
        putExtra(Intent.EXTRA_TEXT, message)
    }
    val chooser = Intent.createChooser(sendIntent, "Share ${track.title}")
    context.startActivity(chooser)
}

@Composable
fun CreatePlaylistDialog(
    initialTitle: String = "",
    initialDescription: String = "",
    dialogTitle: String = "New Playlist",
    confirmLabel: String = "Create",
    onDismiss: () -> Unit,
    onConfirm: (name: String, description: String) -> Unit
) {
    var name by remember { mutableStateOf(initialTitle) }
    var description by remember { mutableStateOf(initialDescription) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DeepSlateGlass,
        titleContentColor = PureWhite,
        textContentColor = PureWhite,
        title = { Text(dialogTitle, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 60) name = it },
                    label = { Text("Playlist Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("playlist_name_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= 200) description = it },
                    label = { Text("Description (optional)") },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("playlist_desc_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onConfirm(name.trim(), description.trim()) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("playlist_save_button")
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddToPlaylistSheet(
    track: MediaTrack,
    playlists: List<SyncedPlaylist>,
    onDismiss: () -> Unit,
    onToggleTrackInPlaylist: (SyncedPlaylist, MediaTrack) -> Unit,
    onCreateNewPlaylist: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = DeepSlateGlass,
        contentColor = PureWhite
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Add \"${track.title}\" to Playlist",
                style = MaterialTheme.typography.titleLarge,
                color = PureWhite
            )
            GlassCard(
                cornerRadius = 16.dp,
                onClick = onCreateNewPlaylist,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Create New Playlist", style = MaterialTheme.typography.titleMedium)
                }
            }

            if (playlists.isEmpty()) {
                Text(
                    text = "No playlists yet. Create one to organize your favorite tracks.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PureWhite.copy(alpha = 0.7f),
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                playlists.forEach { playlist ->
                    val contains = track.id in playlist.trackIds
                    GlassCard(
                        cornerRadius = 16.dp,
                        onClick = { onToggleTrackInPlaylist(playlist, track) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.QueueMusic,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column {
                                    Text(playlist.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${playlist.trackIds.size} tracks",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = PureWhite.copy(alpha = 0.65f)
                                    )
                                }
                            }
                            if (contains) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "In playlist",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GenrePreferencesSheet(
    selectedGenres: List<String>,
    onDismiss: () -> Unit,
    onSaveGenres: (List<String>) -> Unit
) {
    var working by remember(selectedGenres) { mutableStateOf(selectedGenres.toSet()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = DeepSlateGlass,
        contentColor = PureWhite
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Music & Video Preferences", style = MaterialTheme.typography.titleLarge)
            Text(
                "Pick your favorite genres to tune personalized recommendations.",
                style = MaterialTheme.typography.bodyMedium,
                color = PureWhite.copy(alpha = 0.72f)
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MediaCatalog.availableGenres.forEach { genre ->
                    val selected = genre in working
                    FilterChip(
                        selected = selected,
                        onClick = {
                            working = if (selected) working - genre else working + genre
                        },
                        label = { Text(genre) },
                        shape = RoundedCornerShape(16.dp)
                    )
                }
            }
            Button(
                onClick = {
                    onSaveGenres(working.toList())
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save Preferences")
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadFormatSheet(
    track: MediaTrack,
    accentColor: Color,
    onDismiss: () -> Unit,
    onSelectFormat: (DownloadFormat) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = DeepSlateGlass,
        contentColor = PureWhite
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Unduh ke Perangkat",
                style = MaterialTheme.typography.titleLarge,
                color = PureWhite
            )
            Text(
                text = "${track.title} • ${track.artist}",
                style = MaterialTheme.typography.bodyMedium,
                color = PureWhite.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            GlassCard(
                cornerRadius = 18.dp,
                tintColor = accentColor.copy(alpha = 0.16f),
                onClick = {
                    onSelectFormat(DownloadFormat.AUDIO_M4A)
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("download_format_audio_m4a")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.25f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Headphones, contentDescription = null, tint = accentColor)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Audio (M4A)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = PureWhite
                        )
                        Text(
                            text = "Ukuran ringan • Simpan ke folder Music/RASmusic",
                            style = MaterialTheme.typography.bodyMedium,
                            color = PureWhite.copy(alpha = 0.7f)
                        )
                    }
                }
            }

            if (track.hasVideo || track.isYouTube) {
                GlassCard(
                    cornerRadius = 18.dp,
                    tintColor = Color.White.copy(alpha = 0.08f),
                    onClick = {
                        onSelectFormat(DownloadFormat.VIDEO_MP4)
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("download_format_video_mp4")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Videocam, contentDescription = null, tint = PureWhite)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Video (MP4)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = PureWhite
                            )
                            Text(
                                text = "Video HD + Audio • Simpan ke folder Movies/RASmusic",
                                style = MaterialTheme.typography.bodyMedium,
                                color = PureWhite.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}


