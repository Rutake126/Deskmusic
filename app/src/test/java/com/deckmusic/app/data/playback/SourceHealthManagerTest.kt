package com.deckmusic.app.data.playback

import android.net.Uri
import com.deckmusic.app.data.model.Song
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SourceHealthManagerTest {

    private val testDispatcher = StandardTestDispatcher()
    private val playableResolver = mockk<PlayableMediaItemResolver>(relaxed = true)

    private fun createSong(
        id: Long,
        title: String = "Song $id",
        isLocal: Boolean = false,
    ): Song {
        return Song(
            id = id,
            title = title,
            artist = "Artist",
            album = "Album",
            durationMs = 180_000L,
            uri = mockk<Uri>(relaxed = true),
            albumArtUri = null,
            sourcePath = if (isLocal) "/storage/music/$id.mp3" else "online://tx/$id",
        )
    }

    @Test
    fun `test local song is immediately available without probing`() {
        val manager = SourceHealthManager(playableResolver, testDispatcher)
        val localSong = createSong(1, isLocal = true)

        assertEquals(SourceStatus.AVAILABLE, manager.getStatus(localSong))
        assertTrue(manager.isPlayable(localSong))
    }

    @Test
    fun `test unprobed online song defaults to UNKNOWN and allows initial playback attempt`() {
        val manager = SourceHealthManager(playableResolver, testDispatcher)
        val onlineSong = createSong(2, isLocal = false)

        assertEquals(SourceStatus.UNKNOWN, manager.getStatus(onlineSong))
        assertTrue(manager.isPlayable(onlineSong))
    }

    @Test
    fun `test successful probe marks AVAILABLE and makes song playable`() = runTest(testDispatcher) {
        val manager = SourceHealthManager(playableResolver, testDispatcher)
        val onlineSong = createSong(3, isLocal = false)

        val mockUri = mockk<Uri>(relaxed = true)
        io.mockk.every { mockUri.toString() } returns "https://stream.example.com/3.mp3"

        val stream = PlayableStream(
            songId = 3L,
            playableUri = mockUri,
            expiresAtMs = System.currentTimeMillis() + 3600_000L,
            source = "tx",
            isLocal = false,
        )
        coEvery { playableResolver.resolveStreamResult(onlineSong, any(), any()) } returns ResolveResult.Success(stream)

        val status = manager.probeSong(onlineSong)
        assertEquals(SourceStatus.AVAILABLE, status)
        assertEquals(SourceStatus.AVAILABLE, manager.getStatus(onlineSong))
        assertTrue(manager.isPlayable(onlineSong))
    }

    @Test
    fun `test failed probe marks TEMPORARY_ERROR and allows playback attempt`() = runTest(testDispatcher) {
        val manager = SourceHealthManager(playableResolver, testDispatcher)
        val onlineSong = createSong(4, isLocal = false)

        coEvery { playableResolver.resolveStreamResult(onlineSong, any(), any()) } returns ResolveResult.NoSource("No playable stream")

        val status = manager.probeSong(onlineSong)
        assertEquals(SourceStatus.TEMPORARY_ERROR, status)
        assertEquals(SourceStatus.TEMPORARY_ERROR, manager.getStatus(onlineSong))
        // 核心准则：后台探测失败绝不拉黑，必须允许后续播放尝试
        assertTrue(manager.isPlayable(onlineSong))
    }

    @Test
    fun `test markPermissionDenied enters short-term record without permanent lockout`() = runTest(testDispatcher) {
        val manager = SourceHealthManager(playableResolver, testDispatcher)
        val onlineSong = createSong(7, isLocal = false)

        manager.markPermissionDenied(onlineSong.id, "104003 Permission Denied")
        assertEquals(SourceStatus.PERMISSION_DENIED, manager.getStatus(onlineSong))
        // PERMISSION_DENIED 不在 isKnownUnavailable 中拉黑（仅 CONFIRMED_NO_SOURCE/UNAVAILABLE 才会判定为 known unavailable）
        assertFalse(manager.isKnownUnavailable(onlineSong))
        assertTrue(manager.canAttemptPlayback(onlineSong))
    }

    @Test
    fun `test markUnavailable and resetStatus lifecycle`() = runTest(testDispatcher) {
        val manager = SourceHealthManager(playableResolver, testDispatcher)
        val onlineSong = createSong(5, isLocal = false)

        manager.markUnavailable(onlineSong.id, "Http 404")
        advanceUntilIdle()

        assertEquals(SourceStatus.UNAVAILABLE, manager.getStatus(onlineSong))
        assertFalse(manager.isPlayable(onlineSong))

        // Reset allows re-probing
        manager.resetStatus(onlineSong.id)
        assertEquals(SourceStatus.UNKNOWN, manager.getStatus(onlineSong))
        assertTrue(manager.isPlayable(onlineSong))
    }

    @Test
    fun `test expired unavailable song recovers to playable after cooldown`() {
        // 模拟超过 30 分钟冷却期的 SongSourceInfo
        val info = SongSourceInfo(
            songId = 6L,
            status = SourceStatus.UNAVAILABLE,
            checkedAt = System.currentTimeMillis() - (40 * 60 * 1000L), // 40分钟前
            failReason = "Timeout",
            isLocal = false,
        )

        assertTrue(info.isExpired(cooldownMs = 30 * 60 * 1000L))
        assertTrue(info.isPlayable()) // 冷却期过后恢复可重试状态
    }
}
