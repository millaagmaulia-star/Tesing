package com.example.data.remote

import android.content.Context
import com.example.data.local.PreferencesDataStore
import com.example.model.SyncedPlaylist
import com.example.model.UserSyncPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

class PlaylistRepository(
    private val prefsStore: PreferencesDataStore? = null
) {
    constructor(context: Context) : this(PreferencesDataStore(context.applicationContext))

    private val mutex = Mutex()
    private val inMemoryPlaylists = MutableStateFlow<List<SyncedPlaylist>>(emptyList())
    private val inMemoryPreferences = MutableStateFlow(UserSyncPreferences())

    fun observePlaylists(): Flow<List<SyncedPlaylist>> =
        prefsStore?.playlists ?: inMemoryPlaylists.asStateFlow()

    fun observePlaylists(uid: String): Flow<List<SyncedPlaylist>> = observePlaylists()

    fun observePreferences(): Flow<UserSyncPreferences> =
        prefsStore?.userPreferences ?: inMemoryPreferences.asStateFlow()

    fun observePreferences(uid: String): Flow<UserSyncPreferences> = observePreferences()

    suspend fun createPlaylist(
        name: String,
        description: String,
        initialTrackIds: List<String> = emptyList(),
        accentHex: String = "#00E5FF"
    ): Result<String> = runCatching {
        val cleanName = name.trim().take(60)
        require(cleanName.isNotEmpty()) { "Playlist name cannot be empty." }
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        val newPlaylist = SyncedPlaylist(
            id = id,
            name = cleanName,
            description = description.trim().take(200),
            trackIds = initialTrackIds.distinct().take(100),
            accentHex = accentHex,
            createdAtMs = now,
            updatedAtMs = now
        )
        mutex.withLock {
            val current = getCurrentPlaylistsLocked()
            val updated = (listOf(newPlaylist) + current).sortedByDescending { it.updatedAtMs }
            persistPlaylistsLocked(updated)
        }
        id
    }

    suspend fun createPlaylist(
        uid: String,
        name: String,
        description: String,
        initialTrackIds: List<String> = emptyList(),
        accentHex: String = "#00E5FF"
    ): Result<String> = createPlaylist(name, description, initialTrackIds, accentHex)

    suspend fun updatePlaylist(
        playlistId: String,
        name: String,
        description: String,
        trackIds: List<String>,
        accentHex: String = "#00E5FF"
    ): Result<Unit> = runCatching {
        val cleanName = name.trim().take(60)
        require(cleanName.isNotEmpty()) { "Playlist name cannot be empty." }
        val now = System.currentTimeMillis()
        mutex.withLock {
            val current = getCurrentPlaylistsLocked()
            val existing = current.firstOrNull { it.id == playlistId }
            val updatedItem = SyncedPlaylist(
                id = playlistId,
                name = cleanName,
                description = description.trim().take(200),
                trackIds = trackIds.distinct().take(100),
                accentHex = accentHex,
                createdAtMs = existing?.createdAtMs ?: now,
                updatedAtMs = now
            )
            val updated = (current.filterNot { it.id == playlistId } + updatedItem)
                .sortedByDescending { it.updatedAtMs }
            persistPlaylistsLocked(updated)
        }
    }

    suspend fun updatePlaylist(
        uid: String,
        playlistId: String,
        name: String,
        description: String,
        trackIds: List<String>,
        accentHex: String = "#00E5FF"
    ): Result<Unit> = updatePlaylist(playlistId, name, description, trackIds, accentHex)

    suspend fun deletePlaylist(playlistId: String): Result<Unit> = runCatching {
        mutex.withLock {
            val current = getCurrentPlaylistsLocked()
            val updated = current.filterNot { it.id == playlistId }
            persistPlaylistsLocked(updated)
        }
    }

    suspend fun deletePlaylist(uid: String, playlistId: String): Result<Unit> =
        deletePlaylist(playlistId)

    suspend fun savePreferences(
        favoriteTrackIds: List<String>,
        preferredGenres: List<String>,
        recentTrackIds: List<String>
    ): Result<Unit> = runCatching {
        val cleanFavs = favoriteTrackIds.distinct().take(200)
        val cleanGenres = preferredGenres.distinct().take(20)
        val cleanRecents = recentTrackIds.distinct().take(50)
        if (prefsStore != null) {
            prefsStore.saveUserPreferences(cleanFavs, cleanGenres, cleanRecents)
        } else {
            inMemoryPreferences.value = UserSyncPreferences(
                favoriteTrackIds = cleanFavs,
                preferredGenres = cleanGenres,
                recentTrackIds = cleanRecents
            )
        }
    }

    suspend fun savePreferences(
        uid: String,
        favoriteTrackIds: List<String>,
        preferredGenres: List<String>,
        recentTrackIds: List<String>
    ): Result<Unit> = savePreferences(favoriteTrackIds, preferredGenres, recentTrackIds)

    private suspend fun getCurrentPlaylistsLocked(): List<SyncedPlaylist> {
        return if (prefsStore != null) {
            prefsStore.playlists.first()
        } else {
            inMemoryPlaylists.value
        }
    }

    private suspend fun persistPlaylistsLocked(updated: List<SyncedPlaylist>) {
        if (prefsStore != null) {
            prefsStore.savePlaylists(updated)
        } else {
            inMemoryPlaylists.value = updated
        }
    }
}
