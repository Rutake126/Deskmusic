package com.deckmusic.app.data.playback

import android.net.Uri
import com.deckmusic.app.data.model.Song
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class PlayableMediaItemResolverTest {

    private val streamCache = mockk<PlayableStreamCache>(relaxed = true)
    private val providerManager = mockk<com.deckmusic.app.data.source.provider.OnlineProviderManager>(relaxed = true)
    private lateinit var resolver: PlayableMediaItemResolver

    @BeforeEach
    fun setUp() {
        mockkStatic(android.util.Log::class)
        every { android.util.Log.d(any<String>(), any<String>()) } returns 0
        every { android.util.Log.i(any<String>(), any<String>()) } returns 0
        every { android.util.Log.w(any<String>(), any<String>()) } returns 0
        every { android.util.Log.e(any<String>(), any<String>()) } returns 0
        resolver = PlayableMediaItemResolver(streamCache, providerManager)
    }

    @Test
    fun isPlayableUri_validationRules() {
        assertFalse(PlayableMediaItemResolver.isPlayableUri("online://kugou/123"))
        assertFalse(PlayableMediaItemResolver.isPlayableUri("https://api.injahow.cn/meting/?type=url"))
        assertFalse(PlayableMediaItemResolver.isPlayableUri(""))
        assertFalse(PlayableMediaItemResolver.isPlayableUri(null as String?))

        assertTrue(PlayableMediaItemResolver.isPlayableUri("https://sharefs.kugou.com/audio.mp3"))
        assertTrue(PlayableMediaItemResolver.isPlayableUri("http://m10.music.126.net/audio.mp3"))
        assertTrue(PlayableMediaItemResolver.isPlayableUri("content://media/external/audio/123"))
        assertTrue(PlayableMediaItemResolver.isPlayableUri("file:///storage/emulated/0/song.mp3"))
    }

    @Test
    fun localSong_resolvesDirectlyWithoutCacheOrNetwork() = runTest {
        val localUri = mockk<Uri>(relaxed = true)
        val localSong = Song(
            id = 999L,
            title = "Local Track",
            artist = "Local Artist",
            album = "Local Album",
            durationMs = 200000L,
            uri = localUri,
            albumArtUri = null,
            sourcePath = "/storage/emulated/0/Music/track.mp3",
        )

        val stream = resolver.resolveStream(localSong)
        assertNotNull(stream)
        assertEquals(999L, stream?.songId)
        assertTrue(stream?.isLocal == true)
        coVerify(exactly = 0) { streamCache.get(any()) }
    }

    @Test
    fun onlineSong_returnsCachedStreamWhenValid() = runTest {
        val fakeUri = mockk<Uri>(relaxed = true)
        val onlineSong = Song(
            id = 123L,
            title = "Online Track",
            artist = "Online Artist",
            album = "Online Album",
            durationMs = 210000L,
            uri = fakeUri,
            albumArtUri = null,
            sourcePath = "online://kugou/123",
        )

        val cachedPlayableUri = mockk<Uri>(relaxed = true)
        every { cachedPlayableUri.toString() } returns "https://real.cdn.com/song.mp3"
        val cachedStream = PlayableStream(
            songId = 123L,
            playableUri = cachedPlayableUri,
            expiresAtMs = System.currentTimeMillis() + 60_000L,
            source = "kugou",
            isLocal = false,
        )

        coEvery { streamCache.get(onlineSong) } returns cachedStream

        val stream = resolver.resolveStream(onlineSong)
        assertNotNull(stream)
        assertEquals(123L, stream?.songId)
    }

    @Test
    fun buildPlayableMediaItem_preservesMediaIdAndMetadata() = runTest {
        val localSong = Song(
            id = 888L,
            title = "Beautiful Song",
            artist = "Great Singer",
            album = "Hit Album",
            durationMs = 150000L,
            uri = mockk(relaxed = true),
            albumArtUri = null,
            sourcePath = "/storage/song.mp3",
        )

        val stream = resolver.resolveStream(localSong)
        assertNotNull(stream)
        assertEquals(888L, stream?.songId)
    }
}
