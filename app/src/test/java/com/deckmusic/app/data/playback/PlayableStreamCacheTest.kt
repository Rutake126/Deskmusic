package com.deckmusic.app.data.playback

import android.net.Uri
import com.deckmusic.app.data.model.Song
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class PlayableStreamCacheTest {

    private lateinit var cache: MemoryPlayableStreamCache
    private val mockUri = mockk<Uri>(relaxed = true)

    private val testSong = Song(
        id = 101L,
        title = "Test Song",
        artist = "Test Artist",
        album = "Test Album",
        durationMs = 180000L,
        uri = mockUri,
        albumArtUri = null,
        sourcePath = "online://kugou/101",
    )

    @BeforeEach
    fun setUp() {
        cache = MemoryPlayableStreamCache()
    }

    @Test
    fun get_returnsNullOnCacheMiss() = runTest {
        val result = cache.get(testSong)
        assertNull(result)
    }

    @Test
    fun putAndGet_returnsValidStreamWhenNotExpired() = runTest {
        val streamUri = mockk<Uri>(relaxed = true)
        val validStream = PlayableStream(
            songId = testSong.id,
            playableUri = streamUri,
            expiresAtMs = System.currentTimeMillis() + 60_000L,
            source = "kugou",
            isLocal = false,
        )

        cache.put(testSong, validStream)
        val result = cache.get(testSong)

        assertNotNull(result)
        assertEquals(validStream.songId, result?.songId)
        assertEquals(validStream.expiresAtMs, result?.expiresAtMs)
    }

    @Test
    fun get_returnsNullAndEvictsWhenExpired() = runTest {
        val streamUri = mockk<Uri>(relaxed = true)
        val expiredStream = PlayableStream(
            songId = testSong.id,
            playableUri = streamUri,
            expiresAtMs = System.currentTimeMillis() - 1000L, // 已过期
            source = "kugou",
            isLocal = false,
        )

        cache.put(testSong, expiredStream)
        val result = cache.get(testSong)

        assertNull(result)
    }

    @Test
    fun invalidate_removesItemFromCache() = runTest {
        val streamUri = mockk<Uri>(relaxed = true)
        val stream = PlayableStream(
            songId = testSong.id,
            playableUri = streamUri,
            expiresAtMs = System.currentTimeMillis() + 60_000L,
            source = "kugou",
        )
        cache.put(testSong, stream)
        cache.invalidate(testSong)

        assertNull(cache.get(testSong))
    }

    @Test
    fun localStream_neverExpires() = runTest {
        val localSong = testSong.copy(
            id = 202L,
            uri = mockUri,
            sourcePath = "",
        )
        val localStream = PlayableStream(
            songId = localSong.id,
            playableUri = localSong.uri,
            expiresAtMs = StreamExpiryPolicy.calculateExpiresAt("", isLocal = true),
            source = "local",
            isLocal = true,
        )

        cache.put(localSong, localStream)
        val result = cache.get(localSong)

        assertNotNull(result)
        assertEquals(false, result?.isExpired)
    }
}
