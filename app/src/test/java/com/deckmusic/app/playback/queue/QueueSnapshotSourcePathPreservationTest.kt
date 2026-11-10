package com.deckmusic.app.playback.queue

import android.net.Uri
import com.deckmusic.app.data.model.Song
import com.deckmusic.app.playback.model.QueueItemSnapshot
import com.deckmusic.app.playback.model.toSnapshotItem
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import io.mockk.mockk

class QueueSnapshotSourcePathPreservationTest {

    @Test
    fun `Song toSnapshotItem preserves sourcePath with query parameters`() {
        val song = Song(
            id = -1407733559L,
            title = "长生诀",
            artist = "西瓜JUN",
            album = "长生诀",
            durationMs = 240000L,
            uri = mockk(relaxed = true),
            albumArtUri = null,
            sourcePath = "online://qq/001mhTL141HU8K?media_mid=003ktGda2vZnKS&free=1",
        )

        val snapshotItem = song.toSnapshotItem()

        assertEquals("ONLINE_QQ", snapshotItem.sourceType)
        assertEquals("online://qq/001mhTL141HU8K?media_mid=003ktGda2vZnKS&free=1", snapshotItem.sourcePath)
        assertEquals(-1407733559L, snapshotItem.songId)
    }

    @Test
    fun `resolveOrHealSourcePath returns valid uncorrupted sourcePath directly`() {
        val validSourcePath = "online://qq/001mhTL141HU8K?media_mid=003ktGda2vZnKS&free=1"
        val parsedUri = mockk<Uri>(relaxed = true)

        val result = QueueSnapshotStorage.resolveOrHealSourcePath(
            rawSourcePath = validSourcePath,
            sourceType = "ONLINE_QQ",
            songId = -1407733559L,
            uriStr = "https://y.qq.com/n/ryqq/songDetail/001mhTL141HU8K",
            parsedUri = parsedUri,
            title = "长生诀",
        )

        assertEquals(validSourcePath, result)
    }

    @Test
    fun `resolveOrHealSourcePath heals corrupted negative songId in sourcePath from uri`() {
        val corruptedSourcePath = "online://qq/-1407733559?media_mid=003ktGda2vZnKS&free=1"
        val parsedUri = mockk<Uri>(relaxed = true)

        val result = QueueSnapshotStorage.resolveOrHealSourcePath(
            rawSourcePath = corruptedSourcePath,
            sourceType = "ONLINE_QQ",
            songId = -1407733559L,
            uriStr = "https://y.qq.com/n/ryqq/songDetail/001mhTL141HU8K",
            parsedUri = parsedUri,
            title = "长生诀",
        )

        // 必须自愈修复为真实 mid，且保留 query 参数
        assertEquals("online://qq/001mhTL141HU8K?media_mid=003ktGda2vZnKS&free=1", result)
        assertFalse(result.contains("-1407733559"))
    }

    @Test
    fun `resolveOrHealSourcePath heals null or missing sourcePath from uri`() {
        val parsedUri = mockk<Uri>(relaxed = true)

        val result = QueueSnapshotStorage.resolveOrHealSourcePath(
            rawSourcePath = null,
            sourceType = "ONLINE_QQ",
            songId = -1407733559L,
            uriStr = "https://y.qq.com/n/ryqq/songDetail/001mhTL141HU8K",
            parsedUri = parsedUri,
            title = "长生诀",
        )

        assertEquals("online://qq/001mhTL141HU8K", result)
    }

    @Test
    fun `resolveOrHealSourcePath heals bilibili and ytmusic when corrupted`() {
        val parsedUri = mockk<Uri>(relaxed = true)

        val biliResult = QueueSnapshotStorage.resolveOrHealSourcePath(
            rawSourcePath = "online://bilibili/-998877",
            sourceType = "ONLINE_BILIBILI",
            songId = -998877L,
            uriStr = "https://www.bilibili.com/video/BV1xx411c7mD",
            parsedUri = parsedUri,
            title = "Bili Video",
        )
        assertEquals("online://bilibili/BV1xx411c7mD", biliResult)

        val ytResult = QueueSnapshotStorage.resolveOrHealSourcePath(
            rawSourcePath = "online://ytmusic/-554433",
            sourceType = "ONLINE_YTMUSIC",
            songId = -554433L,
            uriStr = "https://music.youtube.com/watch?v=dQw4w9WgXcQ",
            parsedUri = parsedUri,
            title = "YT Video",
        )
        assertEquals("online://ytmusic/dQw4w9WgXcQ", ytResult)
    }
}
