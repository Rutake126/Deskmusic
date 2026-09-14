package com.deckmusic.app.data.source.provider

import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class QQMusicFreeFilterTest {

    private val qqMusicSource = QQMusicSource(
        accountManager = mockk(relaxed = true),
        guidProvider = mockk(relaxed = true),
        signProvider = mockk(relaxed = true),
    )

    @Test
    fun `isFreeSong returns true for completely free full songs`() {
        val free = qqMusicSource.isFreeSong(
            payPlay = 0,
            payMonth = 0,
            trySize = 0L,
            tryBegin = 0L,
            tryEnd = 0L,
            fee = 0,
            isOnly = 0,
        )
        assertTrue(free)
    }

    @Test
    fun `isFreeSong returns false for VIP payplay songs`() {
        val vip = qqMusicSource.isFreeSong(
            payPlay = 1,
            payMonth = 1,
            trySize = 960887L,
            tryBegin = 74592L,
            tryEnd = 99047L,
            fee = 1,
            isOnly = 0,
        )
        assertFalse(vip)
    }

    @Test
    fun `isFreeSong returns true for songs with payPlay=0 even if chorus tryBegin or tryEnd are present`() {
        // file.try_begin 与 file.try_end 为歌曲高潮副歌时间戳（如黄诗扶《九万字》、西瓜JUN《长生诀》），payPlay=0 且 fee=0 属于免费歌曲
        val freeTrack = qqMusicSource.isFreeSong(
            payPlay = 0,
            payMonth = 0,
            trySize = 960887L,
            tryBegin = 65194L,
            tryEnd = 99506L,
            fee = 0,
            isOnly = 0,
        )
        assertTrue(freeTrack)
    }

    @Test
    fun `isFreeSong returns true for exclusive and HQ-download-only songs`() {
        // QQ exclusive release (isOnly=1) is completely free on QQ Music
        val exclusive = qqMusicSource.isFreeSong(
            payPlay = 0,
            payMonth = 0,
            trySize = 0L,
            tryBegin = 0L,
            tryEnd = 0L,
            fee = 0,
            isOnly = 1,
        )
        assertTrue(exclusive)

        // fee=8 (HQ paid, standard free) and green diamond download (payMonth=1)
        val fee8HQOnly = qqMusicSource.isFreeSong(
            payPlay = 0,
            payMonth = 1,
            trySize = 960887L,
            tryBegin = 0L,
            tryEnd = 0L,
            fee = 8,
            isOnly = 1,
        )
        assertTrue(fee8HQOnly)
    }

    @Test
    fun `isFreeSong returns false for fee VIP or paid album songs`() {
        val fee1Track = qqMusicSource.isFreeSong(
            payPlay = 0,
            payMonth = 0,
            trySize = 0L,
            tryBegin = 0L,
            tryEnd = 0L,
            fee = 1,
            isOnly = 0,
        )
        assertFalse(fee1Track)

        val fee4Album = qqMusicSource.isFreeSong(
            payPlay = 0,
            payMonth = 0,
            trySize = 0L,
            tryBegin = 0L,
            tryEnd = 0L,
            fee = 4,
            isOnly = 0,
        )
        assertFalse(fee4Album)
    }
}
