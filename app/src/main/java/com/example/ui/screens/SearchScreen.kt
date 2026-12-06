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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.OfflineTrackEntity
import com.example.model.MediaTrack
import com.example.model.SearchFilterType
import com.example.ui.components.AnimatedSoundwaveBars
import com.example.ui.components.GlassCard
import com.example.ui.components.TrackArtwork
import com.example.ui.components.formatDuration
import com.example.ui.components.shareTrackToSocial
import com.example.ui.theme.CoralHeart
import com.example.ui.theme.DeepSlateGlass
import com.example.ui.theme.EmeraldOffline
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SubtleGlassBorder

private data class SearchCategoryTile(
    val title: String,
    val query: String,
    val icon: ImageVector,
    val tint: Color
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    searchQuery: String,
    selectedFilter: SearchFilterType,
    searchSuggestions: List<String>,
    searchHistory: List<String>,
    searchResults: List<MediaTrack>,
    isSearching: Boolean,
    isLoadingMore: Boolean,
    hasNextPage: Boolean,
    hasActiveSearch: Boolean,
    searchError: String?,
    currentTrackId: String?,
    isPlaying: Boolean,
    favoriteIds: Set<String>,
    offlineMap: Map<String, OfflineTrackEntity>,
    accentColor: Color,
    onQueryChanged: (String) -> Unit,
    onSelectFilter: (SearchFilterType) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onLoadMore: () -> Unit,
    onClearSearch: () -> Unit,
    onRemoveHistoryItem: (String) -> Unit,
    onClearHistory: () -> Unit,
    onPlayTrack: (MediaTrack, List<MediaTrack>, Boolean) -> Unit,
    onPlayNext: (MediaTrack) -> Unit,
    onToggleFavorite: (MediaTrack) -> Unit,
    onToggleDownload: (MediaTrack) -> Unit,
    onAddToPlaylist: (MediaTrack) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val listState = rememberLazyListState()
    var actionSheetTrack by remember { mutableStateOf<MediaTrack?>(null) }

    val categoryTiles = remember {
        listOf(
            SearchCategoryTile("Pop Hits", "Pop Music Hits", Icons.Rounded.MusicNote, Color(0xFFFF3CAC)),
            SearchCategoryTile("Synthwave", "Synthwave Retrowave Mix", Icons.Rounded.GraphicEq, Color(0xFF00E5FF)),
            SearchCategoryTile("Rock & Indie", "Rock Anthems Live", Icons.Rounded.Headphones, Color(0xFFF97316)),
            SearchCategoryTile("Lo-Fi & Chill", "Lofi Hip Hop Beats", Icons.Rounded.MusicNote, Color(0xFF14B8A6)),
            SearchCategoryTile("Electronic", "Electronic Dance Mix", Icons.Rounded.GraphicEq, Color(0xFF8B5CF6)),
            SearchCategoryTile("Acoustic", "Acoustic Session Cover", Icons.Rounded.Person, Color(0xFF10B981)),
            SearchCategoryTile("Jazz Lounge", "Smooth Jazz Instrumental", Icons.Rounded.Album, Color(0xFFFACC15)),
            SearchCategoryTile("Music Videos", "Official Music Video 4K", Icons.Rounded.Videocam, Color(0xFF38BDF8))
        )
    }

    val shouldLoadMore by remember {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            hasActiveSearch && hasNextPage && !isSearching && !isLoadingMore && total > 3 && lastVisible >= total - 3
        }
    }

    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) {
            onLoadMore()
        }
    }

    actionSheetTrack?.let { target ->
        ModalBottomSheet(
            onDismissRequest = { actionSheetTrack = null },
            containerColor = DeepSlateGlass,
            contentColor = PureWhite
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(bottom = 6.dp)
                ) {
                    TrackArtwork(track = target, cornerRadius = 10.dp, modifier = Modifier.size(56.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(target.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(target.artist, style = MaterialTheme.typography.bodyMedium, color = PureWhite.copy(alpha = 0.7f), maxLines = 1)
                    }
                }

                SearchActionSheetItem(
                    icon = Icons.Rounded.Videocam,
                    label = "Putar dalam Mode Video",
                    tint = accentColor,
                    onClick = {
                        actionSheetTrack = null
                        onPlayTrack(target, searchResults, true)
                    }
                )
                SearchActionSheetItem(
                    icon = Icons.Rounded.Headphones,
                    label = "Putar Audio Saja",
                    tint = PureWhite,
                    onClick = {
                        actionSheetTrack = null
                        onPlayTrack(target, searchResults, false)
                    }
                )
                SearchActionSheetItem(
                    icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                    label = "Putar Berikutnya",
                    tint = accentColor,
                    onClick = {
                        actionSheetTrack = null
                        onPlayNext(target)
                    }
                )
                SearchActionSheetItem(
                    icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    label = "Tambahkan ke Playlist",
                    tint = PureWhite,
                    onClick = {
                        actionSheetTrack = null
                        onAddToPlaylist(target)
                    }
                )
                val isOffline = target.id in offlineMap
                SearchActionSheetItem(
                    icon = if (isOffline) Icons.Rounded.OfflinePin else Icons.Rounded.DownloadForOffline,
                    label = if (isOffline) "Hapus dari Offline" else "Simpan Offline",
                    tint = if (isOffline) EmeraldOffline else PureWhite,
                    onClick = {
                        actionSheetTrack = null
                        onToggleDownload(target)
                    }
                )
                val isFav = target.id in favoriteIds
                SearchActionSheetItem(
                    icon = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    label = if (isFav) "Hapus dari Favorit" else "Tandai Favorit",
                    tint = if (isFav) CoralHeart else PureWhite,
                    onClick = {
                        actionSheetTrack = null
                        onToggleFavorite(target)
                    }
                )
                SearchActionSheetItem(
                    icon = Icons.Rounded.Share,
                    label = "Bagikan ke Media Sosial",
                    tint = PureWhite,
                    onClick = {
                        actionSheetTrack = null
                        shareTrackToSocial(context, target)
                    }
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 152.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "Search",
                style = MaterialTheme.typography.displaySmall,
                color = PureWhite
            )
        }

        // Glass Search Field
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onQueryChanged,
                placeholder = {
                    Text(
                        text = "Cari lagu, video, artis, album...",
                        color = PureWhite.copy(alpha = 0.56f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search",
                        tint = accentColor,
                        modifier = Modifier.size(24.dp)
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    focusManager.clearFocus()
                                    onSubmitSearch(searchQuery)
                                },
                                modifier = Modifier.testTag("search_submit_button")
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Cari", tint = accentColor)
                            }
                            IconButton(
                                onClick = {
                                    focusManager.clearFocus()
                                    onClearSearch()
                                },
                                modifier = Modifier.testTag("search_clear_button")
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Hapus", tint = PureWhite.copy(alpha = 0.75f))
                            }
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(22.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        focusManager.clearFocus()
                        onSubmitSearch(searchQuery)
                    }
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = PureWhite,
                    unfocusedTextColor = PureWhite,
                    focusedContainerColor = Color.White.copy(alpha = 0.09f),
                    unfocusedContainerColor = Color.White.copy(alpha = 0.06f),
                    focusedBorderColor = accentColor.copy(alpha = 0.85f),
                    unfocusedBorderColor = SubtleGlassBorder,
                    cursorColor = accentColor
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("search_tab_input")
            )
        }

        // Horizontal Filter Tabs
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SearchFilterType.entries.forEach { filter ->
                    val selected = filter == selectedFilter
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
                            .clickable { onSelectFilter(filter) }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .testTag("search_filter_${filter.name.lowercase()}")
                    ) {
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) PureWhite else PureWhite.copy(alpha = 0.78f),
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }

        // Keyword Suggestions while typing
        if (searchSuggestions.isNotEmpty() && !hasActiveSearch) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
                    Column(modifier = Modifier.padding(vertical = 6.dp)) {
                        searchSuggestions.forEach { suggestion ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        focusManager.clearFocus()
                                        onSubmitSearch(suggestion)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = suggestion,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = PureWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!hasActiveSearch) {
            // Search History
            if (searchHistory.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Riwayat Pencarian",
                            style = MaterialTheme.typography.titleMedium,
                            color = PureWhite
                        )
                        Text(
                            text = "Hapus Semua",
                            style = MaterialTheme.typography.labelLarge,
                            color = accentColor,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(onClick = onClearHistory)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                items(searchHistory.take(6), key = { "hist_$it" }) { historyItem ->
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 16.dp,
                        onClick = {
                            focusManager.clearFocus()
                            onSubmitSearch(historyItem)
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = historyItem,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = PureWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { onRemoveHistoryItem(historyItem) },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove History",
                                    tint = PureWhite.copy(alpha = 0.65f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 2-Column Category / Genre Grid
            item {
                Text(
                    text = "Jelajahi Kategori & Genre",
                    style = MaterialTheme.typography.titleLarge,
                    color = PureWhite,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            items(categoryTiles.chunked(2)) { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    pair.forEach { tile ->
                        GlassCard(
                            modifier = Modifier
                                .weight(1f)
                                .height(86.dp)
                                .testTag("search_cat_${tile.title}"),
                            cornerRadius = 20.dp,
                            tintColor = tile.tint.copy(alpha = 0.22f),
                            onClick = {
                                focusManager.clearFocus()
                                onSubmitSearch(tile.query)
                            }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                tile.tint.copy(alpha = 0.26f),
                                                Color.Black.copy(alpha = 0.22f)
                                            )
                                        )
                                    )
                                    .padding(14.dp)
                            ) {
                                Text(
                                    text = tile.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = PureWhite,
                                    modifier = Modifier.align(Alignment.TopStart)
                                )
                                Icon(
                                    imageVector = tile.icon,
                                    contentDescription = null,
                                    tint = tile.tint,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .align(Alignment.BottomEnd)
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Search Results State
            if (isSearching) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(color = accentColor, modifier = Modifier.size(26.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("Mencari di YouTube...", style = MaterialTheme.typography.bodyLarge, color = PureWhite)
                        }
                    }
                }
            } else if (searchError != null && searchResults.isEmpty()) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(searchError, style = MaterialTheme.typography.bodyLarge, color = PureWhite.copy(alpha = 0.85f))
                            Text(
                                text = "Ketuk untuk coba lagi",
                                style = MaterialTheme.typography.labelLarge,
                                color = accentColor,
                                modifier = Modifier.clickable { onSubmitSearch(searchQuery) }
                            )
                        }
                    }
                }
            } else {
                items(searchResults, key = { "search_res_${it.id}_${it.itemCategory}" }) { track ->
                    val isActive = track.id == currentTrackId
                    DenseSearchResultRow(
                        track = track,
                        isActive = isActive,
                        isPlaying = isPlaying,
                        isOfflineReady = track.id in offlineMap,
                        accentColor = accentColor,
                        onClick = { onPlayTrack(track, searchResults, track.hasVideo) },
                        onMoreClick = { actionSheetTrack = track }
                    )
                }

                if (isLoadingMore) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = accentColor, modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DenseSearchResultRow(
    track: MediaTrack,
    isActive: Boolean,
    isPlaying: Boolean,
    isOfflineReady: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 76.dp)
            .testTag("search_result_row_${track.id}"),
        cornerRadius = 18.dp,
        tintColor = if (isActive) accentColor.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.07f),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 76.dp)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(contentAlignment = Alignment.Center) {
                TrackArtwork(
                    track = track,
                    cornerRadius = 10.dp,
                    modifier = Modifier.size(62.dp)
                )
                if (isActive) {
                    Box(
                        modifier = Modifier
                            .size(62.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black.copy(alpha = 0.56f)),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedSoundwaveBars(
                            accentColor = accentColor,
                            isPlaying = isPlaying
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (isActive) accentColor else PureWhite,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    when (track.itemCategory) {
                        "playlist", "album" -> Icon(
                            imageVector = Icons.Rounded.QueueMusic,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(15.dp)
                        )
                        "artist" -> Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(15.dp)
                        )
                        else -> if (track.hasVideo) {
                            Icon(
                                imageVector = Icons.Rounded.Videocam,
                                contentDescription = "Video",
                                tint = accentColor,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    if (isOfflineReady) {
                        Icon(
                            imageVector = Icons.Rounded.OfflinePin,
                            contentDescription = "Offline",
                            tint = EmeraldOffline,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Text(
                        text = buildString {
                            append(track.artist)
                            if (track.durationMs > 0L) {
                                append(" • ")
                                append(formatDuration(track.durationMs))
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = PureWhite.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = onMoreClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(48.dp)
                    .testTag("search_row_more_${track.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Opsi Lainnya",
                    tint = PureWhite.copy(alpha = 0.88f),
                    modifier = Modifier.size(27.dp)
                )
            }
        }
    }
}

@Composable
private fun SearchActionSheetItem(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
        Text(text = label, style = MaterialTheme.typography.titleMedium, color = PureWhite)
    }
}
