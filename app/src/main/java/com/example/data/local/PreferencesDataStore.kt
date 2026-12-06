package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.UserSyncPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.auraPlayDataStore: DataStore<Preferences> by preferencesDataStore(name = "auraplay_prefs")

class PreferencesDataStore(context: Context) {
    private val dataStore = context.applicationContext.auraPlayDataStore

    private object Keys {
        val OFFLINE_MODE = booleanPreferencesKey("offline_mode_enabled")
        val SHUFFLE_ENABLED = booleanPreferencesKey("shuffle_enabled")
        val REPEAT_MODE = intPreferencesKey("repeat_mode")
        val LAST_TRACK_ID = stringPreferencesKey("last_track_id")
        val FAVORITE_IDS = stringPreferencesKey("favorite_track_ids")
        val PREFERRED_GENRES = stringPreferencesKey("preferred_genres")
        val RECENT_IDS = stringPreferencesKey("recent_track_ids")
        val PERMISSION_PROMPTED = booleanPreferencesKey("runtime_permission_prompted")
    }

    val offlineModeEnabled: Flow<Boolean> = dataStore.data.map { it[Keys.OFFLINE_MODE] ?: false }
    val shuffleEnabled: Flow<Boolean> = dataStore.data.map { it[Keys.SHUFFLE_ENABLED] ?: false }
    val repeatMode: Flow<Int> = dataStore.data.map { it[Keys.REPEAT_MODE] ?: 0 }
    val lastTrackId: Flow<String?> = dataStore.data.map { it[Keys.LAST_TRACK_ID] }
    val hasPromptedPermissions: Flow<Boolean> = dataStore.data.map { it[Keys.PERMISSION_PROMPTED] ?: false }

    val userPreferences: Flow<UserSyncPreferences> = dataStore.data.map { prefs ->
        val favs = prefs[Keys.FAVORITE_IDS]
            ?.split("|")
            ?.filter { it.isNotBlank() }
            .orEmpty()
        val genres = prefs[Keys.PREFERRED_GENRES]
            ?.split("|")
            ?.filter { it.isNotBlank() }
            ?: listOf("Synthwave", "Ambient")
        val recents = prefs[Keys.RECENT_IDS]
            ?.split("|")
            ?.filter { it.isNotBlank() }
            .orEmpty()
        UserSyncPreferences(
            favoriteTrackIds = favs,
            preferredGenres = genres,
            recentTrackIds = recents
        )
    }

    suspend fun setOfflineMode(enabled: Boolean) {
        dataStore.edit { it[Keys.OFFLINE_MODE] = enabled }
    }

    suspend fun setShuffle(enabled: Boolean) {
        dataStore.edit { it[Keys.SHUFFLE_ENABLED] = enabled }
    }

    suspend fun setRepeatMode(mode: Int) {
        dataStore.edit { it[Keys.REPEAT_MODE] = mode }
    }

    suspend fun setLastTrackId(trackId: String) {
        dataStore.edit { it[Keys.LAST_TRACK_ID] = trackId }
    }

    suspend fun markPermissionsPrompted() {
        dataStore.edit { it[Keys.PERMISSION_PROMPTED] = true }
    }

    suspend fun saveUserPreferences(
        favoriteTrackIds: List<String>,
        preferredGenres: List<String>,
        recentTrackIds: List<String>
    ) {
        dataStore.edit { prefs ->
            prefs[Keys.FAVORITE_IDS] = favoriteTrackIds.distinct().take(200).joinToString("|")
            prefs[Keys.PREFERRED_GENRES] = preferredGenres.distinct().take(20).joinToString("|")
            prefs[Keys.RECENT_IDS] = recentTrackIds.distinct().take(50).joinToString("|")
        }
    }
}
