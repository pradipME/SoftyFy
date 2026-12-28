package com.softyfy.app.player

import com.softyfy.app.data.model.Song

class QueueManager {
    enum class RepeatMode { OFF, ALL, ONE }

    private var items: List<Song> = emptyList()
    private var original: List<Song> = emptyList()

    var currentIndex: Int = -1
        private set

    var shuffle: Boolean = false
        private set

    var repeat: RepeatMode = RepeatMode.OFF
        private set

    var recommendationQueue: Boolean = false
        private set

    fun setModes(shuffleEnabled: Boolean, repeatMode: RepeatMode) {
        shuffle = shuffleEnabled
        repeat = repeatMode
    }

    fun setQueue(songs: List<Song>, startIndex: Int = 0, recommendationQueue: Boolean = false) {
        this.recommendationQueue = recommendationQueue
        original = songs.toList()
        val selected = original.getOrNull(startIndex)
        // Shuffled album starts with the exact song the user tapped, then plays
        // the rest in random order (Spotify / Apple Music behaviour).
        items = if (shuffle && selected != null) {
            val start = startIndex.coerceIn(0, original.lastIndex)
            listOf(selected) + original.indices.filter { it != start }.shuffled().map { original[it] }
        } else if (shuffle) {
            original.shuffled()
        } else {
            original.toList()
        }
        currentIndex = if (items.isEmpty()) -1 else {
            (if (shuffle && selected != null) 0 else startIndex).coerceIn(0, items.lastIndex)
        }
    }

    fun current(): Song? = items.getOrNull(currentIndex)

    fun snapshot(): List<Song> = items.toList()

    fun appendUnique(songs: List<Song>, limit: Int = 40): Int {
        val existing = items.mapTo(mutableSetOf()) { it.videoId }
        val added = songs.filter { it.videoId.isNotBlank() && existing.add(it.videoId) }.take(limit)
        if (added.isNotEmpty()) {
            items = items + added
            original = original + added
        }
        return added.size
    }

    fun moveTo(index: Int) {
        currentIndex = if (items.isEmpty()) -1 else index.coerceIn(0, items.lastIndex)
    }

    /** Reorders the queue while keeping [currentIndex] pointing at the same song. */
    fun move(from: Int, to: Int): Boolean {
        if (from == to || from !in items.indices || to !in items.indices) return false

        val movedId = items[from].id
        val targetId = items[to].id
        items = reorder(items, from, to)
        original = reorderById(original, movedId, targetId)

        currentIndex = when (currentIndex) {
            from -> to
            in (from + 1)..to -> currentIndex - 1
            in to..(from - 1) -> currentIndex + 1
            else -> currentIndex
        }
        return true
    }

    private fun reorder(list: List<Song>, from: Int, to: Int): List<Song> =
        list.toMutableList().apply { add(to, removeAt(from)) }.toList()

    private fun reorderById(list: List<Song>, movedId: String, targetId: String): List<Song> {
        val from = list.indexOfFirst { it.id == movedId }
        val to = list.indexOfFirst { it.id == targetId }
        return if (from >= 0 && to >= 0 && from != to) reorder(list, from, to) else list
    }

    /**
     * [userInitiated] separates the two cases that repeat ONE must treat differently:
     * - track ending naturally -> replay the same track
     * - explicit NEXT button -> move to the next track (wrap at the end)
     */
    fun nextIndex(userInitiated: Boolean = false): Int? {
        if (items.isEmpty()) return null

        if (repeat == RepeatMode.ONE && !userInitiated) {
            return currentIndex.takeIf { it >= 0 }
        }

        if (currentIndex >= items.lastIndex) {
            return when {
                repeat == RepeatMode.ALL -> 0
                userInitiated && repeat == RepeatMode.ONE -> 0
                else -> null
            }
        }
        return currentIndex + 1
    }

    fun previousIndex(): Int? {
        if (items.isEmpty()) return null
        if (currentIndex <= 0) {
            return if (repeat == RepeatMode.ALL) items.lastIndex else 0
        }
        return currentIndex - 1
    }

    /** Next song to pre-buffer; repeat ONE replays the current song instead. */
    fun nextPreloadIndex(): Int? {
        if (repeat == RepeatMode.ONE) return null
        return nextIndex(userInitiated = true)
    }

    fun toggleShuffle() {
        val currentSong = current()
        shuffle = !shuffle
        items = if (shuffle && currentSong != null) {
            listOf(currentSong) + original.filterNot { it.id == currentSong.id }.shuffled()
        } else if (shuffle) {
            original.shuffled()
        } else {
            original.toList()
        }
        currentIndex = currentSong
            ?.let { song -> items.indexOfFirst { it.id == song.id } }
            ?: -1
    }

    fun cycleRepeat() {
        repeat = when (repeat) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
    }
}
