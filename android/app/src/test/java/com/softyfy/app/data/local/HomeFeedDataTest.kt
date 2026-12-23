package com.softyfy.app.data.local

import com.softyfy.app.data.api.ChartsDto
import com.softyfy.app.data.api.YtSongDto
import com.softyfy.app.data.model.Song
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeFeedDataTest {

    @Test
    fun song_from_cleans_mangled_emoji_and_uses_duration_text_fallback() {
        val song = Song.from(
            YtSongDto(
                videoId = "abc123",
                title = "Moresson - Casino (Original Mix ??) | BASS BOOSTED ??",
                artist = "Moresson",
                duration = "8:27",
                durationSec = 0.0,
            ),
        )

        assertEquals("Moresson - Casino (Original Mix) | BASS BOOSTED", song.title)
        assertEquals(507, song.durationSec)
        assertEquals("yt:abc123", song.id)
    }

    @Test
    fun home_feed_snapshot_round_trips_songs_and_charts() {
        val snapshot = HomeFeedSnapshot(
            charts = ChartsDto(
                topSongs = listOf(
                    YtSongDto(videoId = "v1", title = "Song A", artist = "Artist A", durationSec = 200.0),
                ),
            ),
            recommendations = listOf(
                HomeRecommendationCache(
                    eyebrow = "Trending now",
                    title = "Trending in India",
                    tag = "trending",
                    songs = listOf(Song(id = "yt:v1", videoId = "v1", title = "Song A", artist = "Artist A")),
                ),
            ),
            savedAtMs = 1_700_000_000_000L,
        )

        val decoded = HomeFeedCache.jsonCodec.decodeFromString<HomeFeedSnapshot>(
            HomeFeedCache.jsonCodec.encodeToString(snapshot),
        )

        assertEquals(snapshot, decoded)
        assertEquals("v1", decoded.charts?.topSongs?.first()?.videoId)
        assertEquals("Song A", decoded.recommendations.first().songs.first().title)
    }
}
