package com.softyfy.app.data.local

import android.content.Context
import com.softyfy.app.data.api.AlbumRefDto
import com.softyfy.app.data.api.CategoriesDto
import com.softyfy.app.data.api.ChartsDto
import com.softyfy.app.data.api.NewReleasesDto
import com.softyfy.app.data.model.Song
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class HomeRecommendationCache(
    val eyebrow: String,
    val title: String,
    val tag: String,
    val songs: List<Song>,
)

@Serializable
data class HomeAlbumShelfCache(
    val eyebrow: String,
    val title: String,
    val tag: String,
    val albums: List<AlbumRefDto>,
)

@Serializable
data class HomeFeedSnapshot(
    val charts: ChartsDto? = null,
    val releases: NewReleasesDto? = null,
    val categories: CategoriesDto? = null,
    val recommendations: List<HomeRecommendationCache> = emptyList(),
    val albumShelves: List<HomeAlbumShelfCache> = emptyList(),
    val savedAtMs: Long = 0L,
)

/**
 * Disk snapshot of the Home feed so songs appear instantly on reopen and the
 * app does not hammer the Worker with ~10 cold searches on every launch.
 * Pull-to-refresh clears this file and fetches everything again.
 */
class HomeFeedCache(
    context: Context,
    private val ttlMs: Long = 30 * 60 * 1000L,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val file = File(context.filesDir, "home-feed.json")
    private val json = Json { ignoreUnknownKeys = true }

    fun loadFresh(): HomeFeedSnapshot? {
        val raw = runCatching { file.readText() }.getOrNull() ?: return null
        val snapshot = runCatching { json.decodeFromString<HomeFeedSnapshot>(raw) }.getOrNull() ?: return null
        return snapshot.takeIf {
            clock() - it.savedAtMs in 0..ttlMs &&
                (it.charts != null || it.recommendations.isNotEmpty())
        }
    }

    fun save(snapshot: HomeFeedSnapshot) {
        runCatching {
            file.writeText(json.encodeToString(snapshot.copy(savedAtMs = clock())))
        }
    }

    fun clear() {
        runCatching { if (file.exists()) file.delete() }
    }

    companion object {
        val jsonCodec: Json = Json { ignoreUnknownKeys = true }
    }
}
