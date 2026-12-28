package com.softyfy.app.ui.home

import com.softyfy.app.data.local.HomeRefreshMemory
import com.softyfy.app.data.model.Song
import kotlin.random.Random

/**
 * PWA-equivalent Home feed selection: rotate search queries on every refresh,
 * drop duplicates across every shelf, filter out Bhojpuri tracks, and prefer
 * songs that were not shown on the previous load.
 *
 * Query rotation matters because both the Flask backend and the Cloudflare
 * Worker cache /search by exact query for 5 minutes — repeating one query
 * would make refresh return the exact same songs.
 */
object HomeFeedLogic {
    val TOPIC_QUERIES: Map<String, List<String>> = mapOf(
        "trending" to listOf(
            "top trending songs India 2026",
            "viral Hindi songs India 2026",
            "popular Indian songs this week",
            "trending Bollywood and Punjabi songs",
        ),
        "bollywood" to listOf(
            "latest Bollywood film songs 2026",
            "new Hindi movie soundtrack songs",
            "popular Bollywood songs 2025 2026",
            "latest Hindi film music India",
        ),
        "new" to listOf(
            "new music releases India 2026 songs",
            "new Hindi songs released this week",
            "latest Indian pop releases 2026",
            "new Punjabi songs 2026 official audio",
        ),
        "dhh" to listOf(
            "Indian hip hop songs 2026",
            "new Desi hip hop releases",
            "top Indian rap songs 2026",
            "Hindi rap hits India",
        ),
        "english" to listOf(
            "global English pop hits 2026",
            "trending international pop songs",
            "popular English songs worldwide 2026",
            "new global pop releases 2026",
        ),
        "lofi" to listOf(
            "Hindi lofi songs chill",
            "Indian lofi hits Hindi",
            "Hindi lofi mix popular songs",
            "relaxing Bollywood lofi songs",
        ),
    )

    val ALBUM_TOPIC_QUERIES: Map<String, List<String>> = mapOf(
        "albums-hindi" to listOf(
            "popular Hindi film albums Bollywood",
            "best Hindi movie albums",
            "classic and popular Bollywood albums",
        ),
        "albums-lofi" to listOf(
            "Hindi lofi albums chill beats",
            "Indian lofi music albums",
            "Hindi lo-fi chill album",
        ),
        "albums-rap" to listOf(
            "Indian hip hop rap albums",
            "popular Hindi rap albums",
            "Desi hip hop albums India",
        ),
    )

    private val BHOJPURI_KEYWORDS = listOf(
        "bhojpuri", "भोजपुरी", "pawan singh", "khesari", "shilpi raj", "arvind akela",
    )

    fun songKey(song: Song): String = song.videoId.ifBlank { song.id }

    fun isBhojpuriSong(song: Song): Boolean {
        val text = "${song.title} ${song.artist} ${song.album.orEmpty()}".lowercase()
        return BHOJPURI_KEYWORDS.any { it in text }
    }

    fun cleanSongs(songs: List<Song>): List<Song> =
        songs.filter { it.videoId.isNotBlank() && it.title.isNotBlank() }
            .distinctBy(::songKey)
            .filterNot(::isBhojpuriSong)

    /** Avoids recently used queries so Cloudflare's 5-minute cache never repeats a shelf. */
    fun nextQuery(topic: String, choices: List<String>, memory: HomeRefreshMemory): String {
        if (choices.isEmpty()) return ""
        val recent = memory.queries[topic].orEmpty().takeLast((choices.size - 1).coerceAtLeast(0))
        val pool = choices.filterNot { it in recent }.ifEmpty { choices }
        val query = pool[Random.nextInt(pool.size)]
        memory.queries[topic] = (recent + query).takeLast(choices.size)
        return query
    }

    /** Picks up to [limit] songs, preferring tracks absent from the previous load. */
    fun selectHomeSongs(
        sectionId: String,
        songs: List<Song>,
        memory: HomeRefreshMemory,
        seen: MutableSet<String>,
        limit: Int = 18,
    ): List<Song> {
        val unique = cleanSongs(songs).filterNot { songKey(it) in seen }
        val previousIds = memory.sections[sectionId].orEmpty().toSet()
        val fresh = unique.filterNot { songKey(it) in previousIds }
        val returning = unique.filter { songKey(it) in previousIds }
        val selected = (fresh + returning).take(limit)
        selected.forEach { seen.add(songKey(it)) }
        if (selected.isNotEmpty()) {
            memory.sections[sectionId] = selected.map(::songKey)
        }
        return selected
    }

    /** Round-robin pooling so Quick picks mixes genres instead of one shelf. */
    fun interleaveHomeSongs(pools: List<List<Song>>, limit: Int): List<Song> {
        val selected = mutableListOf<Song>()
        val seen = mutableSetOf<String>()
        val cursors = MutableList(pools.size) { 0 }

        while (selected.size < limit) {
            var added = false
            for (poolIndex in pools.indices) {
                if (selected.size >= limit) break
                val pool = pools[poolIndex]
                var cursor = cursors[poolIndex]
                while (cursor < pool.size) {
                    val song = pool[cursor]
                    cursor++
                    val key = songKey(song)
                    if (key in seen) continue
                    seen.add(key)
                    selected.add(song)
                    added = true
                    break
                }
                cursors[poolIndex] = cursor
            }
            if (!added) break
        }
        return selected
    }
}
