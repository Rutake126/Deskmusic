package com.deckmusic.app.playback.queue

import android.net.Uri
import com.deckmusic.app.data.model.Song
import com.deckmusic.app.ui.player.PlayMode
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class PlaybackQueuePlayableTest {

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
    fun `test next skips single unplayable song`() {
        // 队列: 1(可用), 2(不可用), 3(可用)
        val songs = listOf(createSong(1), createSong(2), createSong(3))
        val queue = PlaybackQueue()
        queue.setQueue(songs, 0) // current = 1

        val playableFilter: (Song) -> Boolean = { it.id != 2L }

        // next() 应该直接跳过 2，定位到 3
        val next = queue.next(filter = playableFilter)
        assertEquals(3L, next?.id)
        assertEquals(2, queue.currentIndex)
    }

    @Test
    fun `test next skips multiple consecutive unplayable songs seamlessly`() {
        // 队列: 1(可用), 2(无音源), 3(无音源), 4(无音源), 5(可用)
        val songs = (1L..5L).map { createSong(it) }
        val queue = PlaybackQueue()
        queue.setQueue(songs, 0) // current = 1

        val unplayableIds = setOf(2L, 3L, 4L)
        val playableFilter: (Song) -> Boolean = { it.id !in unplayableIds }

        // next() 应该一次性跨过 2, 3, 4，直接返回 5
        val next = queue.next(filter = playableFilter)
        assertEquals(5L, next?.id)
        assertEquals(4, queue.currentIndex)
    }

    @Test
    fun `test previous skips unplayable songs and navigates backward`() {
        // 队列: 1(可用), 2(无音源), 3(可用)
        val songs = listOf(createSong(1), createSong(2), createSong(3))
        val queue = PlaybackQueue()
        queue.setQueue(songs, 2) // current = 3

        val playableFilter: (Song) -> Boolean = { it.id != 2L }

        // previous() 应该越过 2，回到 1
        val prev = queue.previous(filter = playableFilter)
        assertEquals(1L, prev?.id)
        assertEquals(0, queue.currentIndex)
    }

    @Test
    fun `test peekNext returns next playable candidate without advancing currentIndex`() {
        // 队列: 1(可用), 2(无音源), 3(可用)
        val songs = listOf(createSong(1), createSong(2), createSong(3))
        val queue = PlaybackQueue()
        queue.setQueue(songs, 0) // current = 1

        val playableFilter: (Song) -> Boolean = { it.id != 2L }

        val peeked = queue.peekNext(filter = playableFilter)
        assertEquals(3L, peeked?.id)
        assertEquals(0, queue.currentIndex) // 指针未发生变化
    }

    @Test
    fun `test all songs unplayable returns null safely without infinite loop`() {
        val songs = listOf(createSong(1), createSong(2), createSong(3))
        val queue = PlaybackQueue()
        queue.setQueue(songs, 0)

        val next = queue.next(filter = { false })
        assertNull(next)
        assertEquals(0, queue.currentIndex)
    }

    @Test
    fun `test single mode stays on current if playable but advances if current becomes unplayable`() {
        val songs = listOf(createSong(1), createSong(2))
        val queue = PlaybackQueue()
        queue.setQueue(songs, 0)
        queue.setPlayMode(PlayMode.SINGLE)

        // 1 可播时，留在 1
        val next1 = queue.next(filter = { true })
        assertEquals(1L, next1?.id)

        // 1 变为不可播时，自动前移至 2
        val next2 = queue.next(filter = { it.id != 1L })
        assertEquals(2L, next2?.id)
        assertEquals(1, queue.currentIndex)
    }
}
