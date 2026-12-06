package com.example.data.local

import com.example.model.SyncedPlaylist
import com.example.model.UserSyncPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class LocalPlaylistRepository(
    private val playlistDao: PlaylistDao,
    private val prefsStore: PreferencesDataStore
) {
    fun observePlaylists(): Flow<List<SyncedPlaylist>> =
        playlistDao.observeAll().map { entities ->
            entities.map { entity ->
                SyncedPlaylist(
                    id = entity.id,
                    name = entity.name,
                    description = entity.description,
                    trackIds = entity.trackIdsJoined.split("|").filter { it.isNotBlank() },
                    accentHex = entity.accentHex,
                    createdAtMs = entity.createdAtMs,
                    updatedAtMs = entity.updatedAtMs
                )
            }
        }

    fun observePreferences(): Flow<UserSyncPreferences> = prefsStore.userPreferences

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
        playlistDao.upsert(
            PlaylistEntity(
                id = id,
                name = cleanName,
                description = description.trim().take(200),
                trackIdsJoined = initialTrackIds.distinct().take(100).joinToString("|"),
                accentHex = accentHex,
                createdAtMs = now,
                updatedAtMs = now
            )
        )
        id
    }

    suspend fun updatePlaylist(
        playlistId: String,
        name: String,
        description: String,
        trackIds: List<String>,
        accentHex: String = "#00E5FF"
    ): Result<Unit> = runCatching {
        val existing = playlistDao.getById(playlistId)
        val cleanName = name.trim().take(60)
        require(cleanName.isNotEmpty()) { "Playlist name cannot be empty." }
        val now = System.currentTimeMillis()
        playlistDao.upsert(
            PlaylistEntity(
                id = playlistId,
                name = cleanName,
                description = description.trim().take(200),
                trackIdsJoined = trackIds.distinct().take(100).joinToString("|"),
                accentHex = accentHex,
                createdAtMs = existing?.createdAtMs ?: now,
                updatedAtMs = now
            )
        )
    }

    suspend fun deletePlaylist(playlistId: String): Result<Unit> = runCatching {
        playlistDao.deleteById(playlistId)
    }

    suspend fun savePreferences(
        favoriteTrackIds: List<String>,
        preferredGenres: List<String>,
        recentTrackIds: List<String>
    ): Result<Unit> = runCatching {
        prefsStore.saveUserPreferences(favoriteTrackIds, preferredGenres, recentTrackIds)
    }
}
