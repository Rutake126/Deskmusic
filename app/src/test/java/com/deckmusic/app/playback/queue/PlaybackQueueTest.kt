package com.deckmusic.app.playback.queue

import android.net.Uri
import com.deckmusic.app.data.model.Song
import com.deckmusic.app.ui.player.PlayMode
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PlaybackQueueTest {

    private fun createSong(id: Long, title: String = "Song $id"): Song {
        return Song(
            id = id,
            title = title,
            artist = "Artist",
            album = "Album",
            durationMs = 180_000L,
            uri = mockk<Uri>(relaxed = true),
            albumArtUri = null,
            sourcePath = "/storage/music/$id.mp3",
        )
    }

    @Test
    fun `test initial empty queue`() {
        val queue = PlaybackQueue()
        assertTrue(queue.isEmpty)
        assertEquals(0, queue.size)
        assertNull(queue.currentSong)
        assertEquals(-1, queue.currentIndex)
    }

    @Test
    fun `test setQueue and normal sequential loop navigation`() {
        val songs = listOf(createSong(1), createSong(2), createSong(3))
        val queue = PlaybackQueue()
        queue.setQueue(songs, 0)

        assertEquals(3, queue.size)
        assertEquals(1L, queue.currentSong?.id)
        assertEquals(0, queue.currentIndex)

        val next1 = queue.next()
        assertEquals(2L, next1?.id)
        assertEquals(1, queue.currentIndex)

        val next2 = queue.next()
        assertEquals(3L, next2?.id)
        assertEquals(2, queue.currentIndex)

        // Loop back to index 0
        val next3 = queue.next()
        assertEquals(1L, next3?.id)
        assertEquals(0, queue.currentIndex)
    }

    @Test
    fun `test shuffle navigation records history and previous steps backward accurately`() {
        val songs = (1L..5L).map { createSong(it) }
        val queue = PlaybackQueue()
        queue.setQueue(songs, 0)
        queue.setPlayMode(PlayMode.SHUFFLE)

        // Navigate forward 3 times
        val s1 = queue.currentSong
        val s2 = queue.next()
        val s3 = queue.next()
        val s4 = queue.next()

        assertNotNull(s1)
        assertNotNull(s2)
        assertNotNull(s3)
        assertNotNull(s4)

        // Navigating back should recall the exact songs in reverse order
        val backToS3 = queue.previous()
        assertEquals(s3?.id, backToS3?.id)

        val backToS2 = queue.previous()
        assertEquals(s2?.id, backToS2?.id)

        val backToS1 = queue.previous()
        assertEquals(s1?.id, backToS1?.id)
    }

    @Test
    fun `test history stack bound to maximum 200 items`() {
        val songs = (1L..10L).map { createSong(it) }
        val queue = PlaybackQueue(maxHistorySize = 200)
        queue.setQueue(songs, 0)

        for (i in 1..300) {
            queue.next()
        }

        assertTrue(queue.navigationHistory.size <= 200)
    }

    @Test
    fun `test addToQueue playNext places song immediately after current`() {
        val songs = mutableListOf(createSong(1), createSong(2), createSong(3))
        val queue = PlaybackQueue()
        queue.setQueue(songs, 0) // current is 1

        val newSong = createSong(99, "PlayNextSong")
        queue.addToQueue(newSong, playNext = true)

        assertEquals(4, queue.size)
        assertEquals(1L, queue.currentSong?.id)
        assertEquals(99L, queue.peekNext()?.id)
        assertEquals(99L, queue.next()?.id)
    }

    @Test
    fun `test removeFromQueue updates currentIndex correctly`() {
        val songs = listOf(createSong(1), createSong(2), createSong(3))
        val queue = PlaybackQueue()
        queue.setQueue(songs, 1) // current is 2

        // Remove song 1 (before current)
        queue.removeFromQueue(1L)
        assertEquals(2, queue.size)
        assertEquals(2L, queue.currentSong?.id)
        assertEquals(0, queue.currentIndex)

        // Remove song 2 (current)
        queue.removeFromQueue(2L)
        assertEquals(1, queue.size)
        assertEquals(3L, queue.currentSong?.id)
        assertEquals(0, queue.currentIndex)
    }

    @Test
    fun `test reorder keeps currentSong reference intact`() {
        val songs = listOf(createSong(1), createSong(2), createSong(3), createSong(4))
        val queue = PlaybackQueue()
        queue.setQueue(songs, 1) // current is 2 at index 1

        // Move song 2 from index 1 to index 3
        queue.reorder(1, 3)
        assertEquals(3, queue.currentIndex)
        assertEquals(2L, queue.currentSong?.id)
    }

    @Test
    fun `test single play mode stays on current item`() {
        val songs = listOf(createSong(1), createSong(2))
        val queue = PlaybackQueue()
        queue.setQueue(songs, 0)
        queue.setPlayMode(PlayMode.SINGLE)

        val next = queue.next()
        assertEquals(1L, next?.id)
        assertEquals(0, queue.currentIndex)
    }
}
