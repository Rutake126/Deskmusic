package com.deckmusic.app.ui.explore

import android.net.Uri
import com.deckmusic.app.data.model.Song
import com.deckmusic.app.data.model.isVipSong
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ExploreVipFilterTest {

    private fun createSong(sourcePath: String): Song {
        return Song(
            id = 1L,
            title = "Test Song",
            artist = "Artist",
            album = "Album",
            durationMs = 180000L,
            uri = mockk(relaxed = true),
            albumArtUri = null,
            sourcePath = sourcePath,
        )
    }

    @Test
    fun `isVipSong returns false for local songs`() {
        val song = createSong("/storage/emulated/0/Music/song.mp3")
        assertFalse(song.isVipSong())
    }

    @Test
    fun `isVipSong returns false for online songs with free=1`() {
        val song = createSong("online://qq/003abc?media_mid=003abc&free=1")
        assertFalse(song.isVipSong())
    }

    @Test
    fun `isVipSong returns true for online songs with vip=1`() {
        val song = createSong("online://qq/003abc?media_mid=003abc&vip=1")
        assertTrue(song.isVipSong())
    }

    @Test
    fun `isVipSong returns false for qq online songs without vip=1`() {
        val song = createSong("online://qq/003abc?media_mid=003abc")
        assertFalse(song.isVipSong())
    }

    @Test
    fun `search filtering hides vip songs by default for non-vip users`() {
        val freeSong1 = createSong("online://qq/free1?free=1")
        val freeSong2 = createSong("online://qq/free2?free=1")
        val vipSong1 = createSong("online://qq/vip1?vip=1")
        val vipSong2 = createSong("online://qq/vip2?vip=1")

        val allResults = listOf(freeSong1, vipSong1, freeSong2, vipSong2)

        val isUserVip = false
        val hideVipSongs = true

        val displayedResults = if (!isUserVip && hideVipSongs) {
            allResults.filter { !it.isVipSong() }
        } else {
            allResults
        }

        assertEquals(2, displayedResults.size)
        assertEquals(listOf(freeSong1, freeSong2), displayedResults)
    }

    @Test
    fun `search filtering shows all songs when user is vip`() {
        val freeSong = createSong("online://qq/free1?free=1")
        val vipSong = createSong("online://qq/vip1?vip=1")

        val allResults = listOf(freeSong, vipSong)

        val isUserVip = true
        val hideVipSongs = true

        val displayedResults = if (!isUserVip && hideVipSongs) {
            allResults.filter { !it.isVipSong() }
        } else {
            allResults
        }

        assertEquals(2, displayedResults.size)
    }

    @Test
    fun `search filtering shows all songs when hideVipSongs is toggled off`() {
        val freeSong = createSong("online://qq/free1?free=1")
        val vipSong = createSong("online://qq/vip1?vip=1")

        val allResults = listOf(freeSong, vipSong)

        val isUserVip = false
        val hideVipSongs = false

        val displayedResults = if (!isUserVip && hideVipSongs) {
            allResults.filter { !it.isVipSong() }
        } else {
            allResults
        }

        assertEquals(2, displayedResults.size)
    }
}
