package com.softyfy.app.data.api

import kotlinx.serialization.Serializable

/** Song shape accepted/returned by the backend /rooms endpoints. */
@Serializable
data class RoomSongDto(
    val id: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String? = null,
    // Backend normalises durationSec with float(), so it arrives as a JSON number.
    val durationSec: Double = 0.0,
    val coverSrc: String? = null,
    val videoId: String? = null,
    val source: String? = null,
)

@Serializable
data class RoomSongPayloadDto(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationSec: Int = 0,
    val coverSrc: String = "",
    val videoId: String,
    val source: String = "youtube",
)

@Serializable
data class RoomPlaybackDto(
    val track: RoomSongDto? = null,
    val queue: List<RoomSongDto> = emptyList(),
    val position: Double = 0.0,
    val playing: Boolean = false,
    val updatedAt: Long = 0L,
    val version: Int = 0,
    // Set by the backend from the request member. Used to skip re-applying our own publish.
    val actorId: String? = null,
)

@Serializable
data class ListeningRoomDto(
    val code: String = "",
    val hostId: String = "",
    val members: List<String> = emptyList(),
    val capacity: Int = 2,
    val playback: RoomPlaybackDto? = null,
    val serverTime: Long = 0L,
)

@Serializable
data class RoomResponseDto(
    val room: ListeningRoomDto = ListeningRoomDto(),
    val error: String? = null,
)

@Serializable
data class RoomMemberPayloadDto(
    val memberId: String,
)

@Serializable
data class RoomPlaybackPayloadDto(
    val track: RoomSongPayloadDto,
    val queue: List<RoomSongPayloadDto>,
    val position: Double,
    val playing: Boolean,
    val actorId: String,
)
