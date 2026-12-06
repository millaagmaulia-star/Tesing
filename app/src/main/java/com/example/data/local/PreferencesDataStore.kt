package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.EqPreset
import com.example.model.EqualizerDefaults
import com.example.model.EqualizerState
import com.example.model.SyncedPlaylist
import com.example.model.UserSyncPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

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
        val PLAYLISTS_JSON = stringPreferencesKey("local_playlists_json")
        val SEARCH_HISTORY_JSON = stringPreferencesKey("search_history_json")
        val EQ_STATE_JSON = stringPreferencesKey("equalizer_state_json")
        val EQ_CUSTOM_PRESETS_JSON = stringPreferencesKey("equalizer_custom_presets_json")
        val AUTO_PLAY_RADIO = booleanPreferencesKey("auto_play_radio_enabled")
    }

    val offlineModeEnabled: Flow<Boolean> = dataStore.data.map { it[Keys.OFFLINE_MODE] ?: false }
    val shuffleEnabled: Flow<Boolean> = dataStore.data.map { it[Keys.SHUFFLE_ENABLED] ?: false }
    val repeatMode: Flow<Int> = dataStore.data.map { it[Keys.REPEAT_MODE] ?: 0 }
    val lastTrackId: Flow<String?> = dataStore.data.map { it[Keys.LAST_TRACK_ID] }
    val hasPromptedPermissions: Flow<Boolean> = dataStore.data.map { it[Keys.PERMISSION_PROMPTED] ?: false }
    val autoPlayRadioEnabled: Flow<Boolean> = dataStore.data.map { it[Keys.AUTO_PLAY_RADIO] ?: true }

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

    val playlists: Flow<List<SyncedPlaylist>> = dataStore.data.map { prefs ->
        decodePlaylistsJson(prefs[Keys.PLAYLISTS_JSON])
    }

    val searchHistory: Flow<List<String>> = dataStore.data.map { prefs ->
        decodeStringListJson(prefs[Keys.SEARCH_HISTORY_JSON])
    }

    val equalizerState: Flow<EqualizerState> = dataStore.data.map { prefs ->
        val customPresets = decodeEqPresetsJson(prefs[Keys.EQ_CUSTOM_PRESETS_JSON])
        val allPresets = EqualizerDefaults.BUILT_IN_PRESETS + customPresets
        decodeEqStateJson(prefs[Keys.EQ_STATE_JSON], allPresets)
    }

    suspend fun setOfflineMode(enabled: Boolean) {
        dataStore.edit { it[Keys.OFFLINE_MODE] = enabled }
    }

    suspend fun setAutoPlayRadio(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_PLAY_RADIO] = enabled }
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

    suspend fun savePlaylists(list: List<SyncedPlaylist>) {
        val encoded = encodePlaylistsJson(list)
        dataStore.edit { prefs ->
            prefs[Keys.PLAYLISTS_JSON] = encoded
        }
    }

    suspend fun addSearchHistoryQuery(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        dataStore.edit { prefs ->
            val current = decodeStringListJson(prefs[Keys.SEARCH_HISTORY_JSON])
            val updated = (listOf(clean) + current.filterNot { it.equals(clean, ignoreCase = true) }).take(15)
            prefs[Keys.SEARCH_HISTORY_JSON] = encodeStringListJson(updated)
        }
    }

    suspend fun removeSearchHistoryQuery(query: String) {
        dataStore.edit { prefs ->
            val current = decodeStringListJson(prefs[Keys.SEARCH_HISTORY_JSON])
            val updated = current.filterNot { it.equals(query, ignoreCase = true) }
            prefs[Keys.SEARCH_HISTORY_JSON] = encodeStringListJson(updated)
        }
    }

    suspend fun clearSearchHistory() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.SEARCH_HISTORY_JSON)
        }
    }

    suspend fun saveEqualizerState(state: EqualizerState) {
        val obj = JSONObject().apply {
            put("isEnabled", state.isEnabled)
            put("subwooferPercent", state.subwooferPercent.toDouble())
            put("preAmpDb", state.preAmpDb.toDouble())
            put("activePresetId", state.activePresetId)
            put("activePresetName", state.activePresetName)
            val bandsArray = JSONArray()
            state.bandGainsDb.take(10).forEach { bandsArray.put(it.toDouble()) }
            put("bands", bandsArray)
        }
        dataStore.edit { prefs ->
            prefs[Keys.EQ_STATE_JSON] = obj.toString()
        }
    }

    suspend fun saveCustomEqPresets(presets: List<EqPreset>) {
        val customOnly = presets.filterNot { it.isBuiltIn }
        val encoded = encodeEqPresetsJson(customOnly)
        dataStore.edit { prefs ->
            prefs[Keys.EQ_CUSTOM_PRESETS_JSON] = encoded
        }
    }

    private fun encodeStringListJson(items: List<String>): String {
        val array = JSONArray()
        items.forEach { array.put(it) }
        return array.toString()
    }

    private fun decodeStringListJson(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val value = array.optString(i)
                    if (value.isNotBlank()) add(value)
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeEqPresetsJson(presets: List<EqPreset>): String {
        val array = JSONArray()
        presets.forEach { preset ->
            val bands = JSONArray()
            preset.bandGainsDb.take(10).forEach { bands.put(it.toDouble()) }
            val obj = JSONObject().apply {
                put("id", preset.id)
                put("name", preset.name)
                put("bands", bands)
                put("subwooferPercent", preset.subwooferPercent.toDouble())
                put("preAmpDb", preset.preAmpDb.toDouble())
            }
            array.put(obj)
        }
        return array.toString()
    }

    private fun decodeEqPresetsJson(raw: String?): List<EqPreset> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val bandsJson = obj.optJSONArray("bands")
                    val bands = List(10) { idx ->
                        bandsJson?.optDouble(idx, 0.0)?.toFloat()?.coerceIn(-12f, 12f) ?: 0f
                    }
                    val id = obj.optString("id")
                    val name = obj.optString("name")
                    if (id.isNotBlank() && name.isNotBlank()) {
                        add(
                            EqPreset(
                                id = id,
                                name = name,
                                bandGainsDb = bands,
                                subwooferPercent = obj.optDouble("subwooferPercent", 0.0).toFloat().coerceIn(0f, 100f),
                                preAmpDb = obj.optDouble("preAmpDb", 0.0).toFloat().coerceIn(-12f, 12f),
                                isBuiltIn = false
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun decodeEqStateJson(raw: String?, allPresets: List<EqPreset>): EqualizerState {
        if (raw.isNullOrBlank()) {
            return EqualizerState(savedPresets = allPresets)
        }
        return runCatching {
            val obj = JSONObject(raw)
            val bandsJson = obj.optJSONArray("bands")
            val bands = List(10) { idx ->
                bandsJson?.optDouble(idx, 0.0)?.toFloat()?.coerceIn(-12f, 12f) ?: 0f
            }
            EqualizerState(
                isEnabled = obj.optBoolean("isEnabled", true),
                bandGainsDb = bands,
                subwooferPercent = obj.optDouble("subwooferPercent", 20.0).toFloat().coerceIn(0f, 100f),
                preAmpDb = obj.optDouble("preAmpDb", 0.0).toFloat().coerceIn(-12f, 12f),
                activePresetId = obj.optString("activePresetId", "preset_flat"),
                activePresetName = obj.optString("activePresetName", "Flat"),
                savedPresets = allPresets
            )
        }.getOrDefault(EqualizerState(savedPresets = allPresets))
    }

    private fun encodePlaylistsJson(list: List<SyncedPlaylist>): String {
        val array = JSONArray()
        list.forEach { playlist ->
            val tracksArray = JSONArray()
            playlist.trackIds.forEach { tracksArray.put(it) }
            val obj = JSONObject().apply {
                put("id", playlist.id)
                put("name", playlist.name)
                put("description", playlist.description)
                put("trackIds", tracksArray)
                put("accentHex", playlist.accentHex)
                put("createdAtMs", playlist.createdAtMs)
                put("updatedAtMs", playlist.updatedAtMs)
            }
            array.put(obj)
        }
        return array.toString()
    }

    private fun decodePlaylistsJson(raw: String?): List<SyncedPlaylist> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val tracksJson = obj.optJSONArray("trackIds")
                    val trackIds = if (tracksJson != null) {
                        buildList(tracksJson.length()) {
                            for (j in 0 until tracksJson.length()) {
                                val id = tracksJson.optString(j)
                                if (id.isNotBlank()) add(id)
                            }
                        }
                    } else {
                        emptyList()
                    }
                    add(
                        SyncedPlaylist(
                            id = obj.optString("id"),
                            name = obj.optString("name"),
                            description = obj.optString("description"),
                            trackIds = trackIds,
                            accentHex = obj.optString("accentHex", "#00E5FF"),
                            createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                            updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis())
                        )
                    )
                }
            }.sortedByDescending { it.updatedAtMs }
        }.getOrDefault(emptyList())
    }
}
