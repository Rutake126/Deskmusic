package com.deckmusic.app.data.source.provider

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BilibiliWbiTest {

    @Test
    fun `mixinKeyCalculation generates valid 32-char shuffled hash key`() {
        val imgKey = "ea1db124c00f425a8371eb26ba62f860"
        val subKey = "aec9514e9f344e40986819ea1da6666b"
        val raw = imgKey + subKey

        val mixin = BilibiliSource.mixinKey(raw)
        assertEquals(32, mixin.length)

        val expectedFirstChars = buildString {
            append(raw[BilibiliSource.mixinKeyTable[0]])
            append(raw[BilibiliSource.mixinKeyTable[1]])
            append(raw[BilibiliSource.mixinKeyTable[2]])
        }
        assertEquals(expectedFirstChars, mixin.substring(0, 3))
    }

    @Test
    fun `signedQueryUrl appends wts timestamp and w_rid md5 signature`() {
        val biliSource = BilibiliSource()
        val dummyMixinKey = "ea1db124c00f425a8371eb26ba62f860"

        val params = mapOf(
            "bvid" to "BV1xx411c7mD",
            "cid" to "123456",
            "fnval" to "16",
        )

        val signedUrl = biliSource.signedQueryUrl(
            base = "https://api.bilibili.com/x/player/wbi/playurl",
            params = params,
            overrideKey = dummyMixinKey,
        )

        assertTrue(signedUrl.startsWith("https://api.bilibili.com/x/player/wbi/playurl?"))
        assertTrue(signedUrl.contains("bvid=BV1xx411c7mD"))
        assertTrue(signedUrl.contains("cid=123456"))
        assertTrue(signedUrl.contains("fnval=16"))
        assertTrue(signedUrl.contains("wts="))
        assertTrue(signedUrl.contains("&w_rid="))

        val wRid = signedUrl.substringAfter("&w_rid=")
        assertEquals(32, wRid.length)
        assertTrue(wRid.all { it in '0'..'9' || it in 'a'..'f' })
    }
}
