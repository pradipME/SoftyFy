package com.softyfy.app.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Downloads the beginning (or all) of the next song's audio into SimpleCache
 * using the same stable customCacheKey as playback. When ExoPlayer switches to
 * that MediaItem, CacheDataSource serves the pre-buffered bytes immediately
 * instead of starting from an empty network stream.
 *
 * Must run on Dispatchers.IO, never on the main thread.
 */
class AudioPrefetcher(
    private val cacheDataSourceFactory: CacheDataSource.Factory,
    private val placeholderUri: (String) -> Uri,
    private val cacheKey: (String, Boolean) -> String,
    private val preferLow: (String) -> Boolean,
) {
    suspend fun prefetch(videoId: String, maxBytes: Long = DEFAULT_MAX_BYTES): Boolean =
        withContext(Dispatchers.IO) {
            if (videoId.isBlank()) return@withContext false
            val source = cacheDataSourceFactory.createDataSource()
            try {
                val spec = DataSpec.Builder()
                    .setUri(placeholderUri(videoId))
                    .setKey(cacheKey(videoId, preferLow(videoId)))
                    .build()
                source.open(spec)
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (isActive && total < maxBytes) {
                    val read = source.read(buffer, 0, buffer.size)
                    if (read == C.RESULT_END_OF_INPUT || read <= 0) break
                    total += read
                }
                total > 0
            } catch (_: IOException) {
                // Prefetch is best-effort; real playback handles errors/retries.
                false
            } catch (_: Exception) {
                false
            } finally {
                runCatching { source.close() }
            }
        }

    companion object {
        // Enough for a full 128 kbps / 64 kbps WebM song, capped to protect data
        // usage and the 300 MB LRU cache.
        const val DEFAULT_MAX_BYTES = 24L * 1024L * 1024L
    }
}
