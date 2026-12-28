package com.softyfy.app.ui.home

import com.softyfy.app.data.local.HomeRefreshMemory
import com.softyfy.app.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeFeedLogicTest {

    private fun song(videoId: String, title: String = "Song $videoId", artist: String = "Artist") = Song(
        id = "yt:$videoId",
        videoId = videoId,
        title = title,
        artist = artist,
    )

    @Test
    fun clean_songs_drops_duplicates_blanks_and_bhojpuri() {
        val cleaned = HomeFeedLogic.cleanSongs(
            listOf(
                song("a"),
                song("a"),
                song("", "Blank id"),
                song("b", "Bhojpuri hits", "Pawan Singh"),
                song("c", " trending songs ", "Artist"),
            ),
        )

        assertEquals(listOf("a", "c"), cleaned.map { it.videoId })
    }

    @Test
    fun next_query_never_repeats_the_previous_query() {
        val choices = listOf("q1", "q2", "q3", "q4")
        val memory = HomeRefreshMemory()
        memory.queries["trending"] = mutableListOf("q1")
        repeat(30) {
            val next = HomeFeedLogic.nextQuery("trending", choices, memory)
            assertFalse(next in memory.queries["trending"].orEmpty().dropLast(1))
        }
    }

    @Test
    fun select_home_songs_deduplicates_across_shelves_and_prefers_fresh_tracks() {
        val memory = HomeRefreshMemory(
            sections = mutableMapOf("yt-charts" to listOf("old"), "bollywood" to listOf("old")),
        )
        val seen = mutableSetOf<String>()
        val charts = HomeFeedLogic.selectHomeSongs(
            "yt-charts", listOf(song("old"), song("new1"), song("new2")), memory, seen,
        )
        val bollywood = HomeFeedLogic.selectHomeSongs(
            "bollywood", listOf(song("new1"), song("old"), song("new3")), memory, seen,
        )

        assertEquals(listOf("new1", "new2", "old"), charts.map { it.videoId })
        assertEquals(listOf("new3"), bollywood.map { it.videoId })
        assertTrue(seen.containsAll(listOf("old", "new1", "new2", "new3")))
    }

    @Test
    fun interleave_mixes_genres_without_repeats() {
        val mixed = HomeFeedLogic.interleaveHomeSongs(
            listOf(listOf(song("a1"), song("a2")), listOf(song("b1"), song("b2"))),
            4,
        )
        assertEquals(listOf("a1", "b1", "a2", "b2"), mixed.map { it.videoId })
    }
}
