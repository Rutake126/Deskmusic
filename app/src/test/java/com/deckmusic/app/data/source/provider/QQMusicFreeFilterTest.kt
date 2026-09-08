package com.deckmusic.app.data.source.provider

import io.mockk.mockk
import org.json.JSONObject
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class QQMusicFreeFilterTest {

    private val qqMusicSource = QQMusicSource(
        accountManager = mockk(relaxed = true)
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
    fun `isFreeSong returns false for trial songs with non-zero trysize or trybegin`() {
        val trial = qqMusicSource.isFreeSong(
            payPlay = 0,
            payMonth = 0,
            trySize = 960887L,
            tryBegin = 65194L,
            tryEnd = 99506L,
            fee = 0,
            isOnly = 0,
        )
        assertFalse(trial)
    }

    @Test
    fun `isFreeSong returns false for exclusive or fee songs`() {
        val exclusive = qqMusicSource.isFreeSong(
            payPlay = 0,
            payMonth = 0,
            trySize = 0L,
            tryBegin = 0L,
            tryEnd = 0L,
            fee = 0,
            isOnly = 1,
        )
        assertFalse(exclusive)

        val feeTrack = qqMusicSource.isFreeSong(
            payPlay = 0,
            payMonth = 0,
            trySize = 0L,
            tryBegin = 0L,
            tryEnd = 0L,
            fee = 1,
            isOnly = 0,
        )
        assertFalse(feeTrack)
    }
}


