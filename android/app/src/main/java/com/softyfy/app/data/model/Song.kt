package com.softyfy.app.data.model

import com.softyfy.app.data.api.YtSongDto
import kotlinx.serialization.Serializable

@Serializable
data class Song(
    val id: String,
    val videoId: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationSec: Int = 0,
    val coverUrl: String? = null,
    val highUrl: String? = null,
    val lowUrl: String? = null,
) {
    companion object {
        fun from(dto: YtSongDto) = Song(
            id = "yt:${dto.videoId}",
            videoId = dto.videoId,
            title = dto.title,
            artist = dto.artist,
            album = dto.album?.takeIf { it.isNotBlank() },
            durationSec = dto.durationSec.toInt(),
            coverUrl = dto.thumbnail?.takeIf { it.isNotBlank() }
                ?: "https://i.ytimg.com/vi/${dto.videoId}/hqdefault.jpg",
        )
    }
}
