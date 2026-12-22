package com.softyfy.app.data.api

import com.softyfy.app.data.local.PersistedPlayback
import com.softyfy.app.data.model.Song
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class DtoParsingTest {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    @Test
    fun charts_accepts_string_view_count_and_ignores_unknown_fields() {
        val body = """
            {
              "topSongs": [
                {
                  "videoId": "v1",
                  "title": "Song",
                  "artist": "Artist",
                  "durationSec": 210,
                  "viewCount": "16M plays",
                  "thumbnail": "https://example.com/v1.jpg"
                }
              ],
              "topArtists": [],
              "trending": [],
              "viral": []
            }
        """.trimIndent()

        val dto = json.decodeFromString<ChartsDto>(body)

        assertEquals("v1", dto.topSongs.first().videoId)
        assertEquals(210.0, dto.topSongs.first().durationSec, 0.001)
    }

    @Test
    fun search_all_parses_all_four_groups() {
        val body = """
            {
              "songs": [{"videoId": "v2", "title": "T", "artist": "A"}],
              "artists": [{"browseId": "UC1", "name": "Artist"}],
              "albums": [{"browseId": "MPREb1", "title": "Album"}],
              "playlists": [{"browseId": "PL1", "title": "Playlist"}]
            }
        """.trimIndent()

        val dto = json.decodeFromString<SearchAllDto>(body)

        assertEquals("v2", dto.songs.first().videoId)
        assertEquals("UC1", dto.artists.first().stableId)
        assertEquals("MPREb1", dto.albums.first().stableId)
        assertEquals("PL1", dto.playlists.first().stableId)
    }

    @Test
    fun version_dto_parses_static_version_json() {
        val body = """
            {
              "versionCode": 2,
              "versionName": "0.2.0-native",
              "notes": "Signed release APK"
            }
        """.trimIndent()

        val dto = json.decodeFromString<VersionDto>(body)

        assertEquals(2, dto.versionCode)
        assertEquals("0.2.0-native", dto.versionName)
        assertEquals("Signed release APK", dto.notes)
    }

    @Test
    fun persisted_playback_round_trips_queue_and_position() {
        val state = PersistedPlayback(
            queue = listOf(
                Song(id = "yt:a", videoId = "a", title = "A", artist = "Artist"),
                Song(id = "yt:b", videoId = "b", title = "B", artist = "Artist"),
            ),
            index = 1,
            positionMs = 42_000L,
            playing = true,
            savedAtMs = 1_700_000_000_000L,
        )

        val decoded = json.decodeFromString<PersistedPlayback>(json.encodeToString(state))

        assertEquals(state, decoded)
    }

    @Test
    fun stream_response_accepts_float_bitrates_from_backend() {
        val body = """
            {
              "streamUrl": "https://example.com/high",
              "streamUrlLQ": "https://example.com/low",
              "format": "webm",
              "bitrate": 143.635,
              "bitrateLQ": 74.816,
              "duration": 150,
              "title": "L-O-V-E"
            }
        """.trimIndent()

        val dto = json.decodeFromString<StreamResponseDto>(body)

        assertEquals("https://example.com/high", dto.streamUrl)
        assertEquals("https://example.com/low", dto.streamUrlLQ)
        assertEquals(143.635, dto.bitrate ?: 0.0, 0.001)
        assertEquals(74.816, dto.bitrateLQ ?: 0.0, 0.001)
    }
}
