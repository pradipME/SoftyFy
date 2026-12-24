package com.softyfy.app.player

import com.softyfy.app.data.repository.StreamVariants

/**
 * Resolves a stream URL only when ExoPlayer actually opens the track.
 *
 * The fetch lambda is blocking on purpose: Media3 calls the resolver on its
 * loader thread. Cache hits and a single retry keep /get-stream calls low.
 */
class StreamResolver(
    private val fetch: (String) -> StreamVariants,
    private val cache: StreamUrlCache = StreamUrlCache(),
    private val preferLowProvider: () -> Boolean = { false },
) {
    fun resolvedUrl(videoId: String, preferLowOverride: Boolean? = null): String {
        val preferLow = preferLowOverride ?: preferLowProvider()
        val cacheKey = cache.key(videoId, preferLow)
        cache.get(cacheKey)?.let { return it }

        val variants = fetchWithRetry(videoId)
        val url = if (preferLow) variants.low else variants.high
        cache.put(cacheKey, url)
        return url
    }

    /** Safe to call from a background coroutine before the next track starts. */
    fun prefetch(videoId: String, preferLowOverride: Boolean? = null) {
        runCatching { resolvedUrl(videoId, preferLowOverride) }
    }

    fun cacheKey(videoId: String, preferLow: Boolean): String =
        cache.key(videoId, preferLow)

    fun invalidate(videoId: String) = cache.remove(videoId)

    fun clear() = cache.clear()

    private fun fetchWithRetry(videoId: String, allowRetry: Boolean = true): StreamVariants =
        try {
            fetch(videoId)
        } catch (e: Exception) {
            if (allowRetry) fetchWithRetry(videoId, allowRetry = false) else throw e
        }
}
