package com.deckmusic.app.data.playback

import android.net.Uri
import com.deckmusic.app.data.model.Song
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class OnlinePrefetchManagerTest {

    private val testDispatcher = kotlinx.coroutines.test.StandardTestDispatcher()
    private val resolver = mockk<PlayableMediaItemResolver>(relaxed = true)
    private lateinit var manager: OnlinePrefetchManager

    @BeforeEach
    fun setUp() {
        mockkStatic(android.util.Log::class)
        every { android.util.Log.d(any<String>(), any<String>()) } returns 0
        every { android.util.Log.i(any<String>(), any<String>()) } returns 0
        every { android.util.Log.w(any<String>(), any<String>()) } returns 0
        every { android.util.Log.e(any<String>(), any<String>()) } returns 0
        manager = OnlinePrefetchManager(resolver, testDispatcher)
    }

    private fun createSong(id: Long, isOnline: Boolean): Song {
        return Song(
            id = id,
            title = "Song $id",
            artist = "Artist",
            album = "Album",
            durationMs = 180000L,
            uri = mockk(relaxed = true),
            albumArtUri = null,
            sourcePath = if (isOnline) "online://kugou/$id" else "/storage/music/$id.mp3",
        )
    }

    @Test
    fun prefetchNext_skipsLocalSong() = runTest {
        val song1 = createSong(1L, isOnline = false)
        val song2 = createSong(2L, isOnline = false)
        val queue = listOf(song1, song2)

        manager.prefetchNext(queue, currentIndex = 0, generation = 1L)

        delay(50)
        coVerify(exactly = 0) { resolver.resolveStream(any(), any(), any()) }
    }

    @Test
    fun prefetchNext_resolvesOnlineSong() = runTest {
        val song1 = createSong(1L, isOnline = false)
        val song2 = createSong(2L, isOnline = true)
        val queue = listOf(song1, song2)

        val streamUri = mockk<Uri>(relaxed = true)
        every { streamUri.toString() } returns "https://real.stream.com/song2.mp3"
        coEvery { resolver.resolveStream(song2, any(), any()) } returns PlayableStream(
            songId = 2L,
            playableUri = streamUri,
            expiresAtMs = System.currentTimeMillis() + 60_000L,
            source = "kugou",
            isLocal = false,
        )

        manager.prefetchNext(queue, currentIndex = 0, generation = 1L)

        testDispatcher.scheduler.advanceUntilIdle()
        coVerify(atLeast = 1) { resolver.resolveStream(song2, any(), any()) }
    }

    @Test
    fun cancel_stopsPrefetch() = runTest {
        val song1 = createSong(1L, isOnline = true)
        val song2 = createSong(2L, isOnline = true)
        val queue = listOf(song1, song2)

        coEvery { resolver.resolveStream(song2, any(), any()) } coAnswers {
            delay(500)
            null
        }

        manager.prefetchNext(queue, currentIndex = 0, generation = 1L)
        manager.cancel()

        testDispatcher.scheduler.advanceUntilIdle()
        // 被取消后不应继续完成处理
    }
}
