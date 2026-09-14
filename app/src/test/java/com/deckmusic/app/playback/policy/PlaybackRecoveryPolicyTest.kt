package com.deckmusic.app.playback.policy

import android.net.Uri
import com.deckmusic.app.data.model.Song
import com.deckmusic.app.playback.model.RecoveryAction
import com.deckmusic.app.playback.model.ResolveFailureCause
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

class PlaybackRecoveryPolicyTest {

    private fun createSong(id: Long, title: String = "Song $id"): Song {
        return Song(
            id = id,
            title = title,
            artist = "Artist",
            album = "Album",
            durationMs = 180_000L,
            uri = mockk<Uri>(relaxed = true),
            albumArtUri = null,
            sourcePath = "online://netease/$id",
        )
    }

    @Test
    fun `test 403 retries same source once then skips to next`() {
        val policy = PlaybackRecoveryPolicy(maxConsecutiveSkips = 5)
        val song = createSong(100)

        // 1st failure: retry same source
        val d1 = policy.evaluate(song, ResolveFailureCause.HttpForbidden)
        assertEquals(RecoveryAction.RETRY_SAME_SOURCE, d1.action)
        assertEquals(0, policy.currentSkips)

        // 2nd failure for same song: skip to next
        val d2 = policy.evaluate(song, ResolveFailureCause.HttpForbidden)
        assertEquals(RecoveryAction.SKIP_TO_NEXT, d2.action)
        assertEquals(1, policy.currentSkips)
    }

    @Test
    fun `test 404 switches provider once then skips to next`() {
        val policy = PlaybackRecoveryPolicy(maxConsecutiveSkips = 5)
        val song = createSong(101)

        val d1 = policy.evaluate(song, ResolveFailureCause.NotFound)
        assertEquals(RecoveryAction.SWITCH_PROVIDER, d1.action)
        assertEquals(0, policy.currentSkips)

        val d2 = policy.evaluate(song, ResolveFailureCause.NotFound)
        assertEquals(RecoveryAction.SKIP_TO_NEXT, d2.action)
        assertEquals(1, policy.currentSkips)
    }

    @Test
    fun `test consecutive 5 skips triggers circuit break`() {
        val policy = PlaybackRecoveryPolicy(maxConsecutiveSkips = 5)

        for (i in 1..4) {
            val song = createSong(i.toLong())
            val d1 = policy.evaluate(song, ResolveFailureCause.NotFound)
            assertEquals(RecoveryAction.SWITCH_PROVIDER, d1.action)
            val d2 = policy.evaluate(song, ResolveFailureCause.NotFound)
            assertEquals(RecoveryAction.SKIP_TO_NEXT, d2.action)
            assertEquals(i, policy.currentSkips)
        }

        // 5th failed song
        val song5 = createSong(5L)
        policy.evaluate(song5, ResolveFailureCause.NotFound)
        val dFinal = policy.evaluate(song5, ResolveFailureCause.NotFound)

        assertEquals(RecoveryAction.CIRCUIT_BREAK, dFinal.action)
        assertEquals(5, policy.currentSkips)
    }

    @Test
    fun `test success resets consecutive skips counter`() {
        val policy = PlaybackRecoveryPolicy(maxConsecutiveSkips = 5)
        val song1 = createSong(1)
        policy.evaluate(song1, ResolveFailureCause.NotFound)
        policy.evaluate(song1, ResolveFailureCause.NotFound)
        assertEquals(1, policy.currentSkips)

        // Now success occurs
        policy.onPlaybackSuccess(2)
        assertEquals(0, policy.currentSkips)
    }

    @Test
    fun `test PlaybackUnavailable switches provider once then skips with custom message not network error`() {
        val policy = PlaybackRecoveryPolicy(maxConsecutiveSkips = 5)
        val song = createSong(200, "十里平湖霜满天")

        val d1 = policy.evaluate(song, ResolveFailureCause.PlaybackUnavailable("All VKey candidates returned empty purl"))
        assertEquals(RecoveryAction.SWITCH_PROVIDER, d1.action)
        assertEquals(null, d1.hintMessage)
        assertEquals(0, policy.currentSkips)

        val d2 = policy.evaluate(song, ResolveFailureCause.PlaybackUnavailable("All VKey candidates returned empty purl"))
        assertEquals(RecoveryAction.SKIP_TO_NEXT, d2.action)
        assertEquals("《十里平湖霜满天》当前音源暂不可播，已为您跳过", d2.hintMessage)
        assertFalse(d2.hintMessage?.contains("网络连接异常") == true, "Must not report network error")
        assertEquals(1, policy.currentSkips)
    }
}
