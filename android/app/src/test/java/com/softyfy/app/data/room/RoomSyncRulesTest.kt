package com.softyfy.app.data.room

import com.softyfy.app.data.api.RoomPlaybackDto
import com.softyfy.app.data.api.RoomSongDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomSyncRulesTest {

    private fun playback(
        version: Int = 1,
        actorId: String? = "peer",
        position: Double = 100.0,
        playing: Boolean = true,
        updatedAt: Long = 1_000L,
        durationSec: Double = 600.0,
    ) = RoomPlaybackDto(
        track = RoomSongDto(id = "yt:abc123", title = "Song", artist = "Artist", durationSec = durationSec),
        queue = listOf(RoomSongDto(id = "yt:abc123", title = "Song", artist = "Artist", durationSec = durationSec)),
        position = position,
        playing = playing,
        updatedAt = updatedAt,
        version = version,
        actorId = actorId,
    )

    @Test
    fun expected_position_advances_only_while_playing_and_clamps_to_duration() {
        val pb = playback()
        assertEquals(105.0, RoomSyncRules.expectedPosition(pb, 6_000L), 0.001)

        val paused = pb.copy(playing = false)
        assertEquals(100.0, RoomSyncRules.expectedPosition(paused, 6_000L), 0.001)

        val nearEnd = pb.copy(position = 599.0)
        assertEquals(600.0, RoomSyncRules.expectedPosition(nearEnd, 20_000L), 0.001)
    }

    @Test
    fun should_apply_skips_stale_own_publish_and_accepts_initial_state() {
        assertFalse(RoomSyncRules.shouldApply(playback(version = 2), "me", 3, initial = false))
        assertFalse(RoomSyncRules.shouldApply(playback(actorId = "me"), "me", 0, initial = false))
        assertTrue(RoomSyncRules.shouldApply(playback(actorId = "me"), "me", 0, initial = true))
        assertTrue(RoomSyncRules.shouldApply(playback(version = 4), "me", 3, initial = false))
    }

    @Test
    fun echo_detection_ignores_unrelated_and_expired_changes() {
        val echo = RoomSyncRules.LocalEcho(
            trackId = "yt:abc123",
            playing = true,
            position = 100.0,
            appliedAtMs = 1_000L,
        )

        assertTrue(RoomSyncRules.isEcho(echo, "yt:abc123", true, 101.5, 2_000L))
        assertFalse(RoomSyncRules.isEcho(echo, "yt:other1", true, 101.5, 2_000L))
        assertFalse(RoomSyncRules.isEcho(echo, "yt:abc123", false, 101.5, 2_000L))
        assertFalse(RoomSyncRules.isEcho(echo, "yt:abc123", true, 101.5, 6_000L))
    }

    @Test
    fun room_code_is_normalised_to_five_digits() {
        assertEquals("12345", RoomSyncRules.normalizeCode(" 12-345 "))
        assertEquals("12345", RoomSyncRules.normalizeCode("123456"))
    }
}
