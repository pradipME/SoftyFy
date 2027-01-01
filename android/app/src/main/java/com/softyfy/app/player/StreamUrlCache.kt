package com.softyfy.app.player

/**
 * Very small in-memory cache for just-resolved stream URLs.
 * TTL stays short because signed URLs expire; it only exists to avoid a second
 * /get-stream call for pre-resolved next tracks and immediate retries.
 */
class StreamUrlCache(
    // googlevideo signed URLs last ~6 hours; keep them long enough for a full
    // song + manual skips, but refresh before they actually expire.
    private val ttlMs: Long = 30 * 60_000L,
) {
    private data class Entry(val url: String, val expiresAtMs: Long)

    private val lock = Any()
    private val entries = mutableMapOf<String, Entry>()

    fun key(videoId: String, preferLow: Boolean): String =
        "$videoId:${if (preferLow) "low" else "high"}"

    fun get(key: String): String? = synchronized(lock) {
        val entry = entries[key] ?: return@synchronized null
        if (entry.expiresAtMs <= System.currentTimeMillis()) {
            entries.remove(key)
            null
        } else {
            entry.url
        }
    }

    fun put(key: String, url: String) {
        synchronized(lock) {
            entries[key] = Entry(url, System.currentTimeMillis() + ttlMs)
        }
    }

    fun remove(videoId: String) {
        synchronized(lock) {
            entries.keys.removeAll { it == key(videoId, true) || it == key(videoId, false) }
        }
    }

    fun clear() {
        synchronized(lock) { entries.clear() }
    }
}
