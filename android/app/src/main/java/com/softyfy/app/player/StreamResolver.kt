package com.softyfy.app.player

import com.softyfy.app.data.repository.StreamVariants
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Resolves a stream URL only when ExoPlayer actually opens the track.
 *
 * The fetch lambda is blocking on purpose: Media3 calls the resolver on its
 * loader thread. Cache hits and a single retry keep /get-stream calls low.
 * Concurrent callers for the same track (e.g. URL prefetch + secondary
 * crossfade player) share one in-flight request instead of duplicating a
 * potentially 55-second backend extraction.
 */
class StreamResolver(
    private val fetch: (String) -> StreamVariants,
    private val cache: StreamUrlCache = StreamUrlCache(),
    private val preferLowProvider: () -> Boolean = { false },
) {
    private val inFlight = ConcurrentHashMap<String, Any>()
    private val activeFetches = ConcurrentHashMap<String, AtomicInteger>()

    /** True while a /get-stream extraction is running for this video. */
    fun isResolving(videoId: String): Boolean = (activeFetches[videoId]?.get() ?: 0) > 0

    fun resolvedUrl(videoId: String, preferLowOverride: Boolean? = null): String {
        val preferLow = preferLowOverride ?: preferLowProvider()
        val cacheKey = cache.key(videoId, preferLow)
        cache.get(cacheKey)?.let { return it }

        val gate = inFlight.computeIfAbsent(videoId) { Any() }
        return synchronized(gate) {
            cache.get(cacheKey)?.let { return@synchronized it }
            val counter = activeFetches.computeIfAbsent(videoId) { AtomicInteger(0) }
            counter.incrementAndGet()
            try {
                val variants = fetchWithRetry(videoId)
                // Cache both variants from the same backend response so AUTO
                // fallback never triggers a second /get-stream extraction.
                cache.put(cache.key(videoId, false), variants.high)
                cache.put(cache.key(videoId, true), variants.low)
                if (preferLow) variants.low else variants.high
            } finally {
                if (counter.decrementAndGet() <= 0) activeFetches.remove(videoId, counter)
                inFlight.remove(videoId, gate)
            }
        }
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
