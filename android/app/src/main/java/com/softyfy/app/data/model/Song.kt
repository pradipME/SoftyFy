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
            title = cleanText(dto.title),
            artist = cleanText(dto.artist),
            album = dto.album?.takeIf { it.isNotBlank() }?.let(::cleanText),
            durationSec = durationSeconds(dto.durationSec, dto.duration),
            coverUrl = dto.thumbnail?.takeIf { it.isNotBlank() }
                ?: "https://i.ytimg.com/vi/${dto.videoId}/hqdefault.jpg",
        )

        /**
         * ytmusicapi/backend occasionally mangles emoji into "??" in chart
         * titles. Strip those and tidy spacing without touching normal text.
         */
        fun cleanText(raw: String): String = raw
            .replace("??", "")
            .replace(Regex("\\s+"), " ")
            .replace(Regex("\\s*\\|\\s*"), " | ")
            .replace(Regex("\\s+([)\\],.!?])"), "$1")
            .replace(Regex("([(\\[])\\s+"), "$1")
            .trim(' ', '|')

        /** Fall back to the "m:ss" / "h:mm:ss" text when durationSec is 0 (charts). */
        fun durationSeconds(durationSec: Double, duration: String?): Int {
            if (durationSec > 0) return durationSec.toInt()
            val parts = duration?.trim()?.split(':') ?: return 0
            if (parts.isEmpty() || parts.any { it.isBlank() }) return 0
            return runCatching {
                parts.fold(0) { acc, part -> acc * 60 + part.toInt() }
            }.getOrDefault(0)
        }
    }
}
