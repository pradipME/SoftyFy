package com.softyfy.app.data.repository

import android.net.Uri
import com.softyfy.app.data.api.AlbumDto
import com.softyfy.app.data.api.ApiClient
import com.softyfy.app.data.api.ArtistDto
import com.softyfy.app.data.api.CategoriesDto
import com.softyfy.app.data.api.ChartsDto
import com.softyfy.app.data.api.HealthDto
import com.softyfy.app.data.api.ListeningRoomDto
import com.softyfy.app.data.api.NewReleasesDto
import com.softyfy.app.data.api.RadioResponseDto
import com.softyfy.app.data.api.PlaylistDto
import com.softyfy.app.data.api.RoomMemberPayloadDto
import com.softyfy.app.data.api.RoomResponseDto
import com.softyfy.app.data.api.SearchAllDto
import com.softyfy.app.data.api.SearchResponseDto
import com.softyfy.app.data.api.StreamResponseDto
import com.softyfy.app.data.api.VersionDto
import com.softyfy.app.data.model.Song
import com.softyfy.app.util.Constants.VERSION_URL
import com.softyfy.app.data.room.RoomPlaybackSnapshot
import com.softyfy.app.data.room.toPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.util.concurrent.ConcurrentHashMap

data class StreamVariants(val high: String, val low: String)

class MusicRepository {
    fun clearMemoryCache() { MemoryApiCache.values.clear() }
    /** PWA-like process cache: tab switches recreate Compose screens, not their data. */
    private suspend fun <T : Any> cached(key: String, load: suspend () -> T): T {
        val now = System.currentTimeMillis()
        MemoryApiCache.values[key]?.let { entry ->
            if (now - entry.createdAt < CACHE_TTL_MS) {
                @Suppress("UNCHECKED_CAST")
                return entry.value as T
            }
        }
        return load().also { MemoryApiCache.values[key] = MemoryApiCache.Entry(now, it) }
    }

    suspend fun health(): HealthDto = withContext(Dispatchers.IO) {
        ApiClient.json.decodeFromString(ApiClient.get("/health"))
    }

    suspend fun search(query: String, limit: Int = 20): List<Song> = cached("search:${query.trim().lowercase()}:$limit") { withContext(Dispatchers.IO) {
        val body = ApiClient.get(
            "/search",
            mapOf("q" to query, "limit" to limit.toString()),
        )
        val dto = ApiClient.json.decodeFromString<SearchResponseDto>(body)
        checkError(dto.error)
        dto.songs.map(Song::from)
    } }

    suspend fun checkVersion(): VersionDto = withContext(Dispatchers.IO) {
        // raw.githubusercontent.com can serve a cached version.json; a coarse
        // cache-buster keeps the check fresh without losing CDN caching.
        val separator = if ("?" in VERSION_URL) "&" else "?"
        val freshUrl = "$VERSION_URL${separator}t=${System.currentTimeMillis() / 60_000L}"
        ApiClient.json.decodeFromString<VersionDto>(ApiClient.getAbsolute(freshUrl))
    }

    suspend fun charts(): ChartsDto = cached("charts") { withContext(Dispatchers.IO) {
        ApiClient.json.decodeFromString<ChartsDto>(ApiClient.get("/charts"))
            .also { checkError(it.error) }
    } }

    suspend fun categories(): CategoriesDto = cached("categories") { withContext(Dispatchers.IO) {
        ApiClient.json.decodeFromString<CategoriesDto>(ApiClient.get("/categories"))
            .also { checkError(it.error) }
    } }

    suspend fun newReleases(): NewReleasesDto = cached("new-releases") { withContext(Dispatchers.IO) {
        ApiClient.json.decodeFromString<NewReleasesDto>(ApiClient.get("/new-releases"))
            .also { checkError(it.error) }
    } }

    suspend fun searchAll(query: String, limit: Int = 10): SearchAllDto = cached("search-all:${query.trim().lowercase()}:$limit") {
        withContext(Dispatchers.IO) {
            val body = ApiClient.get(
                "/search-all",
                mapOf("q" to query, "limit" to limit.toString()),
            )
            ApiClient.json.decodeFromString<SearchAllDto>(body)
                .also { checkError(it.error) }
        }
    }

    suspend fun radio(videoId: String): List<Song> = withContext(Dispatchers.IO) {
        val dto = ApiClient.json.decodeFromString<RadioResponseDto>(ApiClient.get("/radio/${Uri.encode(videoId)}"))
        checkError(dto.error)
        dto.tracks.map(Song::from)
    }

    suspend fun artist(browseId: String): ArtistDto = cached("artist:$browseId") { withContext(Dispatchers.IO) {
        ApiClient.json.decodeFromString<ArtistDto>(
            ApiClient.get("/artist/${Uri.encode(browseId)}"),
        ).also { checkError(it.error) }
    } }

    suspend fun album(browseId: String): AlbumDto = cached("album:$browseId") { withContext(Dispatchers.IO) {
        ApiClient.json.decodeFromString<AlbumDto>(
            ApiClient.get("/album/${Uri.encode(browseId)}"),
        ).also { checkError(it.error) }
    } }

    suspend fun playlist(browseId: String): PlaylistDto = cached("playlist:$browseId") { withContext(Dispatchers.IO) {
        ApiClient.json.decodeFromString<PlaylistDto>(
            ApiClient.get("/playlist/${Uri.encode(browseId)}"),
        ).also { checkError(it.error) }
    } }

    suspend fun createRoom(memberId: String): ListeningRoomDto = withContext(Dispatchers.IO) {
        roomBody(
            ApiClient.post(
                "/rooms",
                ApiClient.json.encodeToString(RoomMemberPayloadDto(memberId)),
            ),
        )
    }

    suspend fun joinRoom(code: String, memberId: String): ListeningRoomDto = withContext(Dispatchers.IO) {
        roomBody(
            ApiClient.post(
                "/rooms/${Uri.encode(code)}/join",
                ApiClient.json.encodeToString(RoomMemberPayloadDto(memberId)),
            ),
        )
    }

    suspend fun fetchRoom(code: String, memberId: String): ListeningRoomDto = withContext(Dispatchers.IO) {
        roomBody(ApiClient.get("/rooms/${Uri.encode(code)}", mapOf("memberId" to memberId)))
    }

    suspend fun publishRoomPlayback(
        code: String,
        memberId: String,
        snapshot: RoomPlaybackSnapshot,
    ): ListeningRoomDto = withContext(Dispatchers.IO) {
        roomBody(
            ApiClient.post(
                "/rooms/${Uri.encode(code)}/playback",
                ApiClient.json.encodeToString(snapshot.toPayload(memberId)),
            ),
        )
    }

    suspend fun leaveRoom(code: String, memberId: String) = withContext(Dispatchers.IO) {
        ApiClient.delete("/rooms/${Uri.encode(code)}", mapOf("memberId" to memberId))
        Unit
    }

    private fun roomBody(body: String): ListeningRoomDto {
        val response = ApiClient.json.decodeFromString<RoomResponseDto>(body)
        checkError(response.error)
        return response.room
    }

    suspend fun resolveStream(videoId: String): StreamVariants = withContext(Dispatchers.IO) {
        resolveStreamBlocking(videoId)
    }

    /**
     * Blocking by design: called from Media3's ResolvingDataSource on the loader
     * thread, never from the main thread.
     */
    fun resolveStreamBlocking(videoId: String): StreamVariants {
        val body = ApiClient.get("/get-stream", mapOf("id" to videoId))
        val dto = ApiClient.json.decodeFromString<StreamResponseDto>(body)
        checkError(dto.error)

        val high = dto.streamUrl?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Backend returned an empty stream URL")
        val low = dto.streamUrlLQ?.takeIf { it.isNotBlank() } ?: high
        return StreamVariants(high, low)
    }

    private fun checkError(error: String?) {
        if (!error.isNullOrBlank()) throw IllegalStateException(error)
    }
}

private const val CACHE_TTL_MS = 20 * 60 * 1000L

private object MemoryApiCache {
    data class Entry(val createdAt: Long, val value: Any)
    val values = ConcurrentHashMap<String, Entry>()
}
