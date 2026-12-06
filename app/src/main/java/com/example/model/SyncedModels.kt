package com.example.model

data class SyncedPlaylist(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val trackIds: List<String> = emptyList(),
    val accentHex: String = "#00E5FF",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class UserSyncPreferences(
    val favoriteTrackIds: List<String> = emptyList(),
    val preferredGenres: List<String> = listOf("Synthwave", "Ambient"),
    val recentTrackIds: List<String> = emptyList()
)
