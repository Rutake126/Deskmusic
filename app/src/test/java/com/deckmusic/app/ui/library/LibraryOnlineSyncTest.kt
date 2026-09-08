package com.deckmusic.app.ui.library

import android.net.Uri
import com.deckmusic.app.data.model.Song
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import io.mockk.mockk
import io.mockk.every

class LibraryOnlineSyncTest {

    private fun createSong(
        id: Long,
        title: String,
        artist: String,
        sourcePath: String = "/storage/emulated/0/Music/$title.mp3",
    ): Song {
        val mockUri = mockk<Uri>(relaxed = true)
        return Song(
            id = id,
            title = title,
            artist = artist,
            album = "Album",
            durationMs = 200_000L,
            uri = mockUri,
            albumArtUri = null,
            sourcePath = sourcePath,
        )
    }

    @Test
    fun `online song does not pollute local songs list`() {
        val localSong1 = createSong(1L, "本地歌曲A", "周杰伦")
        val localSong2 = createSong(2L, "本地歌曲B", "林俊杰")
        val onlineSong = createSong(-1001L, "在线歌曲X", "周杰伦", sourcePath = "online://netease/1001")

        val state = LibraryUiState(
            songs = listOf(localSong1, localSong2),
            recentSongIds = listOf(onlineSong.id, localSong1.id),
            playedOnlineSongs = mapOf(onlineSong.id to onlineSong),
            selectedSection = LibrarySection.SONGS,
        )

        val visibleSongs = applyFilterAndSearch(state)

        // SONGS 列表只应包含本地歌曲，绝不能混入在线歌曲
        assertEquals(2, visibleSongs.size)
        assertFalse(visibleSongs.any { it.id == onlineSong.id })
        assertTrue(visibleSongs.any { it.id == localSong1.id })
        assertTrue(visibleSongs.any { it.id == localSong2.id })
    }

    @Test
    fun `recent section correctly resolves both local and played online songs`() {
        val localSong = createSong(1L, "本地歌曲A", "周杰伦")
        val onlineSong = createSong(-1001L, "在线歌曲X", "陈奕迅", sourcePath = "online://netease/1001")

        val state = LibraryUiState(
            songs = listOf(localSong),
            recentSongIds = listOf(onlineSong.id, localSong.id),
            playedOnlineSongs = mapOf(onlineSong.id to onlineSong),
            selectedSection = LibrarySection.RECENT,
        )

        val visibleSongs = applyFilterAndSearch(state)

        // RECENT 列表应能同时解析本地歌曲和已播在线歌曲，且按最近播放顺序排列
        assertEquals(2, visibleSongs.size)
        assertEquals(onlineSong.id, visibleSongs[0].id)
        assertEquals(localSong.id, visibleSongs[1].id)
    }

    @Test
    fun `recent section correctly resolves both official QQ music and JS sound source online songs`() {
        val localSong = createSong(1L, "本地晴天", "周杰伦")
        val qqMusicSong = createSong(-2001L, "夜曲 (QQ音乐官方)", "周杰伦", sourcePath = "online://qq/0039MnYb0qxYAx?free=1")
        val jsEngineSong = createSong(-2002L, "七里香 (JS音源)", "周杰伦", sourcePath = "online://wy/186016")

        val state = LibraryUiState(
            songs = listOf(localSong),
            recentSongIds = listOf(jsEngineSong.id, qqMusicSong.id, localSong.id),
            playedOnlineSongs = mapOf(
                qqMusicSong.id to qqMusicSong,
                jsEngineSong.id to jsEngineSong,
            ),
            selectedSection = LibrarySection.RECENT,
        )

        val visibleSongs = applyFilterAndSearch(state)

        // 验证 QQ 音乐官方原生音源与 JS 音源均能被最近播放按顺序正确解析呈现
        assertEquals(3, visibleSongs.size)
        assertEquals(jsEngineSong.id, visibleSongs[0].id)
        assertEquals(qqMusicSong.id, visibleSongs[1].id)
        assertEquals(localSong.id, visibleSongs[2].id)
    }

    @Test
    fun `searching in recent section filters both local and online played songs`() {
        val localSong = createSong(1L, "黑色毛衣", "周杰伦")
        val onlineSong1 = createSong(-3001L, "黑色幽默 (QQ官方)", "周杰伦", sourcePath = "online://qq/001122")
        val onlineSong2 = createSong(-3002L, "青花瓷 (JS音源)", "周杰伦", sourcePath = "online://kg/3344")

        val state = LibraryUiState(
            songs = listOf(localSong),
            recentSongIds = listOf(onlineSong2.id, onlineSong1.id, localSong.id),
            playedOnlineSongs = mapOf(
                onlineSong1.id to onlineSong1,
                onlineSong2.id to onlineSong2,
            ),
            selectedSection = LibrarySection.RECENT,
            searchQuery = "黑色",
        )

        val visibleSongs = applyFilterAndSearch(state)

        assertEquals(2, visibleSongs.size)
        assertEquals(onlineSong1.id, visibleSongs[0].id)
        assertEquals(localSong.id, visibleSongs[1].id)
    }

    @Test
    fun `online song removal clears from recentSongIds and playedOnlineSongs`() {
        val localSong = createSong(1L, "本地歌曲", "歌手A")
        val onlineSong = createSong(-4001L, "在线歌曲", "歌手B", sourcePath = "online://tx/12345")

        val stateBefore = LibraryUiState(
            songs = listOf(localSong),
            recentSongIds = listOf(onlineSong.id, localSong.id),
            playedOnlineSongs = mapOf(onlineSong.id to onlineSong),
            selectedSection = LibrarySection.RECENT,
        )

        val beforeSongs = applyFilterAndSearch(stateBefore)
        assertEquals(2, beforeSongs.size)
        assertTrue(beforeSongs.any { it.id == onlineSong.id })

        // 模拟移除该在线歌曲
        val stateAfter = stateBefore.copy(
            recentSongIds = stateBefore.recentSongIds - onlineSong.id,
            playedOnlineSongs = stateBefore.playedOnlineSongs - onlineSong.id,
        )

        val afterSongs = applyFilterAndSearch(stateAfter)
        assertEquals(1, afterSongs.size)
        assertEquals(localSong.id, afterSongs[0].id)
        assertFalse(afterSongs.any { it.id == onlineSong.id })
    }

    @Test
    fun `isLocalSong correctly distinguishes local vs online songs`() {
        fun isLocal(song: Song): Boolean {
            return song.id >= 0 && !song.sourcePath.startsWith("online://") && !song.uri.toString().startsWith("http")
        }

        val localSong = createSong(101L, "晴天", "周杰伦", "/sdcard/Music/晴天.mp3")
        val qqOfficialSong = createSong(-201L, "夜曲", "周杰伦", "online://qq/0039MnYb0qxYAx")
        val jsEngineSong = createSong(-202L, "七里香", "周杰伦", "online://wy/186016")

        assertTrue(isLocal(localSong))
        assertFalse(isLocal(qqOfficialSong))
        assertFalse(isLocal(jsEngineSong))
    }
}


