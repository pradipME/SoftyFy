package com.softyfy.app.player

import com.softyfy.app.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueManagerTest {
    private fun song(id: String) = Song(
        id = "yt:$id",
        videoId = id,
        title = id.uppercase(),
        artist = "Artist",
    )

    private val songs = listOf(song("a"), song("b"), song("c"))

    @Test
    fun next_moves_forward_then_stops_when_repeat_off() {
        val queue = QueueManager()
        queue.setQueue(songs)

        assertEquals(1, queue.nextIndex())
        queue.moveTo(1)
        assertEquals(2, queue.nextIndex())
        queue.moveTo(2)
        assertEquals(null, queue.nextIndex())
    }

    @Test
    fun repeat_one_auto_end_replays_same_track() {
        val queue = QueueManager()
        queue.setQueue(songs)

        queue.cycleRepeat() // OFF -> ALL
        queue.cycleRepeat() // ALL -> ONE

        assertEquals(QueueManager.RepeatMode.ONE, queue.repeat)
        assertEquals(0, queue.nextIndex())
        queue.moveTo(2)
        assertEquals(2, queue.nextIndex())
    }

    @Test
    fun repeat_one_explicit_next_advances_and_wraps() {
        val queue = QueueManager()
        queue.setQueue(songs)

        queue.cycleRepeat() // OFF -> ALL
        queue.cycleRepeat() // ALL -> ONE

        assertEquals(1, queue.nextIndex(userInitiated = true))
        queue.moveTo(2)
        assertEquals(0, queue.nextIndex(userInitiated = true))
    }

    @Test
    fun repeat_all_wraps_to_first_track() {
        val queue = QueueManager()
        queue.setQueue(songs)

        queue.cycleRepeat() // OFF -> ALL
        queue.moveTo(2)

        assertEquals(0, queue.nextIndex())
    }

    @Test
    fun move_reorders_queue_and_keeps_current_song_selected() {
        val queue = QueueManager()
        queue.setQueue(songs, 0)

        assertTrue(queue.move(0, 2))

        assertEquals(listOf("yt:b", "yt:c", "yt:a"), queue.snapshot().map { it.id })
        assertEquals("yt:a", queue.current()?.id)
        assertEquals(2, queue.currentIndex)
    }

    @Test
    fun shuffle_keeps_the_current_song_selected() {
        val queue = QueueManager()
        queue.setQueue(songs)
        queue.moveTo(1)
        val current = queue.current()

        queue.toggleShuffle()

        assertTrue(queue.shuffle)
        assertEquals(current?.id, queue.current()?.id)
        assertEquals(current?.id, queue.snapshot().first().id)
    }

    @Test
    fun set_queue_with_shuffle_starts_with_tapped_song() {
        val queue = QueueManager()
        queue.setModes(true, QueueManager.RepeatMode.ALL)
        queue.setQueue(songs, 2)

        assertEquals("yt:c", queue.current()?.id)
        assertEquals(0, queue.currentIndex)
        assertEquals(setOf("yt:a", "yt:b", "yt:c"), queue.snapshot().map { it.id }.toSet())
        assertEquals(1, queue.nextIndex())
    }

    @Test
    fun next_preload_index_ignores_repeat_one() {
        val queue = QueueManager()
        queue.setModes(false, QueueManager.RepeatMode.ONE)
        queue.setQueue(songs, 1)

        assertEquals(null, queue.nextPreloadIndex())

        queue.setModes(false, QueueManager.RepeatMode.ALL)
        assertEquals(2, queue.nextPreloadIndex())

        queue.moveTo(2)
        assertEquals(0, queue.nextPreloadIndex())
    }
}
