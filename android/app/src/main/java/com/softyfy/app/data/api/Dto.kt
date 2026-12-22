package com.softyfy.app.data.api

import kotlinx.serialization.Serializable

@Serializable
data class HealthDto(
    val status: String? = null,
    val service: String? = null,
    val version: String? = null,
)

@Serializable
data class SearchResponseDto(
    val songs: List<YtSongDto> = emptyList(),
    val error: String? = null,
)

@Serializable
data class RadioResponseDto(
    val videoId: String? = null,
    val tracks: List<YtSongDto> = emptyList(),
    val error: String? = null,
)

@Serializable
data class YtSongDto(
    val videoId: String,
    val title: String,
    val artist: String,
    val album: String? = null,
    val duration: String? = null,
    // Backend may return either an integer or a float here.
    val durationSec: Double = 0.0,
    val thumbnail: String? = null,
)

@Serializable
data class VersionDto(
    val versionCode: Int = 0,
    val versionName: String? = null,
    val notes: String? = null,
    val apkUrl: String? = null,
)

@Serializable
data class StreamResponseDto(
    val streamUrl: String? = null,
    val streamUrlLQ: String? = null,
    val format: String? = null,
    val bitrate: Double? = null,
    val bitrateLQ: Double? = null,
    val title: String? = null,
    val duration: Double? = null,
    val error: String? = null,
)

@Serializable
data class ThumbnailDto(
    val url: String? = null,
)

fun List<ThumbnailDto>.firstUrl(): String? =
    firstNotNullOfOrNull { it.url?.takeIf { url -> url.isNotBlank() } }

@Serializable
data class ArtistRefDto(
    val browseId: String? = null,
    val id: String? = null,
    val name: String? = null,
    val subscribers: String? = null,
    val thumbnails: List<ThumbnailDto> = emptyList(),
) {
    val stableId: String?
        get() = browseId?.takeIf { it.isNotBlank() } ?: id?.takeIf { it.isNotBlank() }

    val displayName: String
        get() = name?.takeIf { it.isNotBlank() } ?: "Unknown Artist"
}

@Serializable
data class AlbumRefDto(
    val browseId: String? = null,
    val title: String = "Unknown Album",
    val artists: List<ArtistRefDto> = emptyList(),
    val year: String? = null,
    val type: String? = null,
    val thumbnails: List<ThumbnailDto> = emptyList(),
    val coverUrl: String? = null,
) {
    val stableId: String? get() = browseId?.takeIf { it.isNotBlank() }

    val cover: String?
        get() = coverUrl?.takeIf { it.isNotBlank() } ?: thumbnails.firstUrl()
}

@Serializable
data class PlaylistRefDto(
    val browseId: String? = null,
    val title: String = "Unknown Playlist",
    val thumbnails: List<ThumbnailDto> = emptyList(),
    val coverUrl: String? = null,
) {
    val stableId: String? get() = browseId?.takeIf { it.isNotBlank() }

    val cover: String?
        get() = coverUrl?.takeIf { it.isNotBlank() } ?: thumbnails.firstUrl()
}

@Serializable
data class CategoryDto(
    val params: String? = null,
    val title: String = "Unknown Category",
    val thumbnails: List<ThumbnailDto> = emptyList(),
    val playlists: List<PlaylistRefDto> = emptyList(),
) {
    val cover: String? get() = thumbnails.firstUrl()
}

@Serializable
data class ChartsDto(
    val topSongs: List<YtSongDto> = emptyList(),
    val topArtists: List<ArtistRefDto> = emptyList(),
    val trending: List<YtSongDto> = emptyList(),
    val viral: List<YtSongDto> = emptyList(),
    val error: String? = null,
)

@Serializable
data class CategoriesDto(
    val categories: List<CategoryDto> = emptyList(),
    val error: String? = null,
)

@Serializable
data class NewReleasesDto(
    val albums: List<AlbumRefDto> = emptyList(),
    val error: String? = null,
)

@Serializable
data class SearchAllDto(
    val songs: List<YtSongDto> = emptyList(),
    val artists: List<ArtistRefDto> = emptyList(),
    val albums: List<AlbumRefDto> = emptyList(),
    val playlists: List<PlaylistRefDto> = emptyList(),
    val error: String? = null,
)

@Serializable
data class ArtistDto(
    val browseId: String? = null,
    val name: String = "Unknown Artist",
    val description: String? = null,
    val subscribers: String? = null,
    val avatar: String? = null,
    val thumbnails: List<ThumbnailDto> = emptyList(),
    val topSongs: List<YtSongDto> = emptyList(),
    val albums: List<AlbumRefDto> = emptyList(),
    val singles: List<AlbumRefDto> = emptyList(),
    val relatedArtists: List<ArtistRefDto> = emptyList(),
    val error: String? = null,
) {
    val cover: String?
        get() = avatar?.takeIf { it.isNotBlank() } ?: thumbnails.firstUrl()
}

@Serializable
data class AlbumDto(
    val browseId: String? = null,
    val title: String = "Unknown Album",
    val artists: List<ArtistRefDto> = emptyList(),
    val year: String? = null,
    val type: String? = null,
    val duration: String? = null,
    val description: String? = null,
    val thumbnails: List<ThumbnailDto> = emptyList(),
    val coverUrl: String? = null,
    val tracks: List<YtSongDto> = emptyList(),
    val error: String? = null,
) {
    val cover: String?
        get() = coverUrl?.takeIf { it.isNotBlank() } ?: thumbnails.firstUrl()

    val artistText: String
        get() = artists.mapNotNull { it.name?.takeIf { name -> name.isNotBlank() } }
            .distinct()
            .joinToString(", ")
            .ifBlank { "Unknown Artist" }
}

@Serializable
data class PlaylistDto(
    val browseId: String? = null,
    val title: String = "Unknown Playlist",
    val description: String? = null,
    val duration: String? = null,
    val thumbnails: List<ThumbnailDto> = emptyList(),
    val coverUrl: String? = null,
    val tracks: List<YtSongDto> = emptyList(),
    val error: String? = null,
) {
    val cover: String?
        get() = coverUrl?.takeIf { it.isNotBlank() } ?: thumbnails.firstUrl()
}
