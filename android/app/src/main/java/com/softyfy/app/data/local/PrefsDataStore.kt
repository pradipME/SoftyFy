package com.softyfy.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.softyfy.app.data.model.Song
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.dataStore by preferencesDataStore("softyfy_prefs")

enum class StreamingQuality { AUTO, HIGH, LOW }

@Serializable
data class PersistedPlayback(
    val queue: List<Song> = emptyList(),
    val index: Int = -1,
    val positionMs: Long = 0L,
    val playing: Boolean = false,
    val savedAtMs: Long = 0L,
)

/** Remembers the previous Home queries and song IDs so each refresh brings new music. */
@Serializable
data class HomeRefreshMemory(
    val sections: MutableMap<String, List<String>> = mutableMapOf(),
    val queries: MutableMap<String, List<String>> = mutableMapOf(),
)

class PrefsDataStore(private val context: Context) {
    companion object {
        private val MEMBER_ID = stringPreferencesKey("member_id")
        private val PREFER_LOW = booleanPreferencesKey("prefer_low_quality")
        private val STREAMING_QUALITY = stringPreferencesKey("streaming_quality")
        private val MUSIC_HAPTICS = booleanPreferencesKey("music_haptics")
        private val FAVORITES = stringPreferencesKey("favorite_songs")
        private val HISTORY = stringPreferencesKey("history_songs")
        private val LAST_PLAYBACK = stringPreferencesKey("last_playback")
        private val ACTIVE_ROOM_CODE = stringPreferencesKey("active_room_code")
        private val HOME_REFRESH_MEMORY = stringPreferencesKey("home_refresh_memory")
        private val SHUFFLE_ENABLED = booleanPreferencesKey("shuffle_enabled")
        private val REPEAT_MODE = stringPreferencesKey("repeat_mode")

        private const val HISTORY_LIMIT = 50
        private const val FAVORITE_LIMIT = 200
    }

    private val json = Json { ignoreUnknownKeys = true }

    val streamingQuality: Flow<StreamingQuality> = context.dataStore.data
        .map { preferences ->
            preferences[STREAMING_QUALITY]?.let { runCatching { StreamingQuality.valueOf(it) }.getOrNull() }
                ?: if (preferences[PREFER_LOW] == true) StreamingQuality.LOW else StreamingQuality.AUTO
        }

    val musicHapticsEnabled: Flow<Boolean> = context.dataStore.data
        .map { it[MUSIC_HAPTICS] ?: false }

    val favoriteSongs: Flow<List<Song>> = context.dataStore.data
        .map { preferences ->
            runCatching { json.decodeFromString<List<Song>>(preferences[FAVORITES].orEmpty()) }
                .getOrDefault(emptyList())
        }

    val history: Flow<List<Song>> = context.dataStore.data
        .map { preferences ->
            runCatching { json.decodeFromString<List<Song>>(preferences[HISTORY].orEmpty()) }
                .getOrDefault(emptyList())
        }

    val lastPlayback: Flow<PersistedPlayback?> = context.dataStore.data
        .map { preferences ->
            val raw = preferences[LAST_PLAYBACK].orEmpty()
            if (raw.isBlank()) null
            else runCatching { json.decodeFromString<PersistedPlayback>(raw) }.getOrNull()
        }

    suspend fun getOrCreateMemberId(): String {
        val existing = context.dataStore.data.first()[MEMBER_ID]
        if (!existing.isNullOrBlank()) return existing

        val id = UUID.randomUUID().toString()
        context.dataStore.edit { it[MEMBER_ID] = id }
        return id
    }

    suspend fun getActiveRoomCode(): String? = context.dataStore.data.first()[ACTIVE_ROOM_CODE]

    suspend fun setActiveRoomCode(code: String?) {
        context.dataStore.edit { preferences ->
            if (code.isNullOrBlank()) preferences.remove(ACTIVE_ROOM_CODE)
            else preferences[ACTIVE_ROOM_CODE] = code
        }
    }

    suspend fun setPreferLowQuality(value: Boolean) {
        setStreamingQuality(if (value) StreamingQuality.LOW else StreamingQuality.AUTO)
    }

    suspend fun setStreamingQuality(value: StreamingQuality) {
        context.dataStore.edit {
            it[STREAMING_QUALITY] = value.name
            it[PREFER_LOW] = value == StreamingQuality.LOW
        }
    }

    suspend fun setMusicHapticsEnabled(value: Boolean) {
        context.dataStore.edit { it[MUSIC_HAPTICS] = value }
    }

    suspend fun toggleFavorite(song: Song) {
        context.dataStore.edit { preferences ->
            val current = runCatching {
                json.decodeFromString<List<Song>>(preferences[FAVORITES].orEmpty())
            }.getOrDefault(emptyList()).toMutableList()

            val existing = current.indexOfFirst { it.id == song.id }
            if (existing >= 0) current.removeAt(existing)
            else current.add(0, song)

            preferences[FAVORITES] = json.encodeToString(current.take(FAVORITE_LIMIT))
        }
    }

    suspend fun recordPlay(song: Song) {
        context.dataStore.edit { preferences ->
            val current = runCatching {
                json.decodeFromString<List<Song>>(preferences[HISTORY].orEmpty())
            }.getOrDefault(emptyList()).toMutableList()

            current.removeAll { it.id == song.id }
            current.add(0, song)
            preferences[HISTORY] = json.encodeToString(current.take(HISTORY_LIMIT))
        }
    }

    suspend fun clearHistory() {
        context.dataStore.edit { it.remove(HISTORY) }
    }

    suspend fun savePlayback(playback: PersistedPlayback) {
        context.dataStore.edit { it[LAST_PLAYBACK] = json.encodeToString(playback) }
    }

    suspend fun getHomeRefreshMemory(): HomeRefreshMemory = context.dataStore.data.first()
        .let { preferences ->
            val raw = preferences[HOME_REFRESH_MEMORY].orEmpty()
            if (raw.isBlank()) HomeRefreshMemory()
            else runCatching { json.decodeFromString<HomeRefreshMemory>(raw) }.getOrDefault(HomeRefreshMemory())
        }

    suspend fun saveHomeRefreshMemory(memory: HomeRefreshMemory) {
        context.dataStore.edit { it[HOME_REFRESH_MEMORY] = json.encodeToString(memory) }
    }

    val shuffleEnabled: Flow<Boolean> = context.dataStore.data
        .map { it[SHUFFLE_ENABLED] == true }

    val repeatModeName: Flow<String?> = context.dataStore.data
        .map { it[REPEAT_MODE] }

    suspend fun savePlaybackModes(shuffle: Boolean, repeatModeName: String) {
        context.dataStore.edit {
            it[SHUFFLE_ENABLED] = shuffle
            it[REPEAT_MODE] = repeatModeName
        }
    }
}
