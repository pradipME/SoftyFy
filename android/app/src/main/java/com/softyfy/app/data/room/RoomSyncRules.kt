package com.softyfy.app.data.room

import com.softyfy.app.data.api.RoomPlaybackDto
import com.softyfy.app.data.api.RoomPlaybackPayloadDto
import com.softyfy.app.data.api.RoomSongDto
import com.softyfy.app.data.api.RoomSongPayloadDto
import com.softyfy.app.data.model.Song
import kotlin.math.abs

data class RoomPlaybackSnapshot(
    val track: Song,
    val queue: List<Song>,
    val position: Double,
    val playing: Boolean,
)

/**
 * Same rules as the PWA room sync. Kept free of Android/Compose dependencies so
 * the echo/version behaviour can be unit tested.
 */
object RoomSyncRules {
    const val POLL_INTERVAL_MS = 9_000L // background 8–10s
    const val REMOTE_APPLY_GRACE_MS = 3_000L
    const val ECHO_POSITION_TOLERANCE_S = 3.0

    data class LocalEcho(
        val trackId: String,
        val playing: Boolean,
        val position: Double,
        val appliedAtMs: Long,
    )

    fun signature(trackId: String, queueIds: List<String>, playing: Boolean): String =
        listOf(trackId, queueIds.joinToString(","), playing).joinToString("|")

    fun expectedPosition(playback: RoomPlaybackDto, serverTimeMs: Long): Double {
        val elapsed = if (playback.playing && serverTimeMs > 0 && playback.updatedAt > 0) {
            maxOf(0L, serverTimeMs - playback.updatedAt) / 1_000.0
        } else {
            0.0
        }
        val position = playback.position + elapsed
        val limit = playback.track?.durationSec?.takeIf { it > 0 }
        return if (limit != null) minOf(position, limit) else position
    }

    fun shouldApply(
        playback: RoomPlaybackDto,
        memberId: String,
        lastAppliedVersion: Int,
        initial: Boolean,
    ): Boolean {
        if (playback.version <= lastAppliedVersion) return false
        // The device that made the change already has it locally; re-applying it
        // would restart loading or pause at a stale position. On first sync it
        // must still adopt the stored state.
        if (!initial && playback.actorId == memberId) return false
        return true
    }

    fun isEcho(
        echo: LocalEcho?,
        trackId: String,
        playing: Boolean,
        position: Double,
        nowMs: Long,
    ): Boolean {
        if (echo == null || nowMs - echo.appliedAtMs > REMOTE_APPLY_GRACE_MS) return false
        if (trackId != echo.trackId || playing != echo.playing) return false
        val expected = echo.position + if (echo.playing) {
            maxOf(0L, nowMs - echo.appliedAtMs) / 1_000.0
        } else {
            0.0
        }
        return abs(position - expected) <= ECHO_POSITION_TOLERANCE_S
    }

    fun normalizeCode(raw: String): String = raw.trim().filter { it.isDigit() }.take(5)
}

fun RoomSongDto.toSong(): Song = Song(
    id = id,
    videoId = videoId?.takeIf { it.isNotBlank() }
        ?: id.removePrefix("yt:").takeIf { it.isNotBlank() }
        ?: id,
    title = title,
    artist = artist,
    album = album?.takeIf { it.isNotBlank() },
    durationSec = durationSec.toInt(),
    coverUrl = coverSrc?.takeIf { it.isNotBlank() }
        ?: videoId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" },
)

fun Song.toRoomPayload(): RoomSongPayloadDto = RoomSongPayloadDto(
    id = id,
    title = title,
    artist = artist,
    album = album.orEmpty(),
    durationSec = durationSec,
    coverSrc = coverUrl.orEmpty(),
    videoId = videoId,
)

fun RoomPlaybackSnapshot.toPayload(memberId: String): RoomPlaybackPayloadDto =
    RoomPlaybackPayloadDto(
        track = track.toRoomPayload(),
        queue = queue.map { it.toRoomPayload() },
        position = position,
        playing = playing,
        actorId = memberId,
    )

fun RoomPlaybackDto.songs(): List<Song> = queue.map { it.toSong() }
