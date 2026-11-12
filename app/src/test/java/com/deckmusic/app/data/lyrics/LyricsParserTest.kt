package com.deckmusic.app.data.lyrics

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LyricsParserTest {

    @Test
    fun `parse standard LRC format lyrics`() {
        val lrc = """
            [ti:晴天]
            [ar:周杰伦]
            [al:叶惠美]
            [00:00.00]晴天 - 周杰伦 (Jay Chou)
            [00:02.25]词：周杰伦
            [00:04.50]曲：周杰伦
        """.trimIndent()

        val lines = LyricsParser.parseLyrics(lrc)
        assertEquals(3, lines.size)
        assertEquals(0L, lines[0].timeMs)
        assertEquals("晴天 - 周杰伦 (Jay Chou)", lines[0].text)
        assertEquals(2250L, lines[1].timeMs)
        assertEquals("词：周杰伦", lines[1].text)
        assertEquals(4500L, lines[2].timeMs)
        assertEquals("曲：周杰伦", lines[2].text)

        assertTrue(LyricsParser.hasTimedLyrics(lrc))
    }

    @OptIn(ExperimentalUnsignedTypes::class)
    @Test
    fun `decodeQqLyricPayload correctly decrypts 3DES encrypted uncompressed LRC`() {
        val originalLyric = "[00:00:00]此歌曲为没有填词的纯音乐，请您欣赏"
        val plainBytes = originalLyric.toByteArray(Charsets.UTF_8)
        val paddedSize = if (plainBytes.size % 8 == 0) plainBytes.size else plainBytes.size + (8 - plainBytes.size % 8)
        val paddedBytes = ByteArray(paddedSize)
        plainBytes.copyInto(paddedBytes)

        val key = "!@#)(*$%123ZXC!@!@#)(NHL".encodeToByteArray()
        val schedule = Array(3) { Array(16) { UByteArray(6) } }
        com.deckmusic.app.data.source.provider.codec.QQMusicQrcDes.tripleDESKeySetup(
            key, schedule, com.deckmusic.app.data.source.provider.codec.QQMusicQrcDes.ENCRYPT
        )

        val cipherBytes = ByteArray(paddedSize)
        val block = ByteArray(8)
        var offset = 0
        while (offset < paddedSize) {
            com.deckmusic.app.data.source.provider.codec.QQMusicQrcDes.tripleDESCrypt(
                paddedBytes.copyOfRange(offset, offset + 8), block, schedule
            )
            block.copyInto(cipherBytes, destinationOffset = offset)
            offset += 8
        }
        val encryptedHex = cipherBytes.joinToString("") { "%02X".format(it) }

        val decoded = com.deckmusic.app.data.source.provider.codec.QQMusicQrcCodec.decodeQqLyricPayload(encryptedHex)
        org.junit.jupiter.api.Assertions.assertNotNull(decoded)
        assertEquals(originalLyric, decoded)
    }

    @Test
    fun `decodeQqLyricPayload rejects invalid hex and does not leak ciphertext`() {
        val corruptedHex = "6523D74F97F5819307F22C086407DEFA7AD0701318A77B0EBB14AA766102FF88EAD2D3516B2E3E469C3AC06108BB991BBA2DE81BBC31D9CFBE9E5AC8178D67ED4535"
        val decoded = com.deckmusic.app.data.source.provider.codec.QQMusicQrcCodec.decodeQqLyricPayload(corruptedHex)
        org.junit.jupiter.api.Assertions.assertNull(decoded)
    }

    @Test
    fun `LyricsCleaningUtils correctly rejects raw unencrypted hex ciphertext`() {
        val hex = "6523D74F97F58193307F22C086407DEFA77AD0701318A77B0EBB14AA766102FF88EAD2D3516B2E3E469C3AC06108BB991BBA2DE81BBC31D9CFBE9E5AC8178D67ED45356B838CE5A0"
        assertFalse(com.deckmusic.app.data.lyrics.parser.LyricsCleaningUtils.isCleanLyricLine(hex))
        assertFalse(com.deckmusic.app.data.lyrics.parser.LyricsCleaningUtils.isMeaningfulLyrics(hex))
    }

    @Test
    fun `parse QRC with word timestamps into clean text and correct timeMs`() {
        val qrc = """
            [0,2250](0,2250,0)晴天 - 周杰伦 (Jay Chou)
            [2250,2250](2250,2250,0)词：周杰伦
            [29260,3450](29260,500,0)故(29760,400,0)事(30160,300,0)的(30460,600,0)小(31060,500,0)黄(31560,1150,0)花
        """.trimIndent()

        val lines = LyricsParser.parseLyrics(qrc)
        assertEquals(3, lines.size)
        assertEquals(0L, lines[0].timeMs)
        assertEquals("晴天 - 周杰伦 (Jay Chou)", lines[0].text)
        assertEquals(2250L, lines[1].timeMs)
        assertEquals("词：周杰伦", lines[1].text)
        assertEquals(29260L, lines[2].timeMs)
        assertEquals("故事的小黄花", lines[2].text)

        assertTrue(LyricsParser.hasTimedLyrics(qrc))
    }

    @Test
    fun `parse QRC into structured Lyrics with word level timings preserved`() {
        val qrc = """
            [29260,3450](29260,500,0)故(29760,400,0)事(30160,300,0)的(30460,600,0)小(31060,500,0)黄(31560,1150,0)花
        """.trimIndent()

        val lyrics = LyricsParser.parse(qrc)
        assertTrue(lyrics.isWordSynced)
        assertEquals(1, lyrics.lines.size)
        val line = lyrics.lines.first()
        assertEquals(29260L, line.startTimeMs)
        assertEquals(32710L, line.endTimeMs)
        assertEquals("故事的小黄花", line.text)
        assertEquals(6, line.words.size)
        assertEquals("故", line.words[0].text)
        assertEquals(29260L, line.words[0].startTimeMs)
        assertEquals(500L, line.words[0].durationMs)
        assertEquals("事", line.words[1].text)
        assertEquals(29760L, line.words[1].startTimeMs)
        assertEquals(400L, line.words[1].durationMs)
    }

    @Test
    fun `parse untimed lyrics falling back to plain intervals`() {
        val plain = """
            第一行歌词
            第二行歌词
            第三行歌词
        """.trimIndent()

        val lines = LyricsParser.parseLyrics(plain)
        assertEquals(3, lines.size)
        assertEquals(0L, lines[0].timeMs)
        assertEquals("第一行歌词", lines[0].text)
        assertEquals(4000L, lines[1].timeMs)
        assertEquals("第二行歌词", lines[1].text)
        assertEquals(8000L, lines[2].timeMs)
        assertEquals("第三行歌词", lines[2].text)

        assertFalse(LyricsParser.hasTimedLyrics(plain))
    }

    @Test
    fun `LyricsCleaningUtils filters out invalid payloads like 0, null, and garbled CIP markers`() {
        assertFalse(com.deckmusic.app.data.lyrics.parser.LyricsCleaningUtils.isValidLyricPayload(null))
        assertFalse(com.deckmusic.app.data.lyrics.parser.LyricsCleaningUtils.isValidLyricPayload(""))
        assertFalse(com.deckmusic.app.data.lyrics.parser.LyricsCleaningUtils.isValidLyricPayload("0"))
        assertFalse(com.deckmusic.app.data.lyrics.parser.LyricsCleaningUtils.isValidLyricPayload("null"))
        assertFalse(com.deckmusic.app.data.lyrics.parser.LyricsCleaningUtils.isValidLyricPayload("  0  "))
        assertFalse(com.deckmusic.app.data.lyrics.parser.LyricsCleaningUtils.isValidLyricPayload("%CIPT4\n=\n"))
        
        assertTrue(com.deckmusic.app.data.lyrics.parser.LyricsCleaningUtils.isValidLyricPayload("[00:01.00]正常歌词"))
        assertTrue(com.deckmusic.app.data.lyrics.parser.LyricsCleaningUtils.isValidLyricPayload("[0,1000](0,1000,0)正常歌词"))
    }

    @Test
    fun `LyricsCleaningUtils isLikelyBase64 does not misidentify Chinese text with English names as Base64`() {
        val chineseWithEnglish = "长生诀 - 西瓜JUN\n词：西瓜JUN\n曲：西瓜JUN"
        assertFalse(com.deckmusic.app.data.lyrics.parser.LyricsCleaningUtils.isLikelyBase64(chineseWithEnglish))

        val realBase64 = "WzAwOjAwLjAwXeaZtOWkqQ=="
        assertTrue(com.deckmusic.app.data.lyrics.parser.LyricsCleaningUtils.isLikelyBase64(realBase64))
    }

    @Test
    fun `LrcParser filters out 0, null, and garbled lines`() {
        val dirtyLrc = """
            [ti:长生诀]
            [00:00.00]0
            [00:02.00]null
            [00:04.00]%CIPT4
            [00:06.00]=
            [00:08.00]一剑霜寒十四州
            [00:10.00]null
            [00:12.00]
        """.trimIndent()

        val parsed = LyricsParser.parse(dirtyLrc)
        assertEquals(1, parsed.lines.size)
        assertEquals("一剑霜寒十四州", parsed.lines[0].text)
        assertEquals(8000L, parsed.lines[0].startTimeMs)
    }

    @Test
    fun `LyricsMatchScorer penalizes large duration mismatch`() {
        val targetSong = com.deckmusic.app.data.model.Song(
            id = 1,
            title = "长生诀",
            artist = "西瓜JUN",
            album = "长生诀",
            durationMs = 300_000L, // 5 minutes
            uri = io.mockk.mockk(relaxed = true),
            albumArtUri = null,
            sourcePath = "online://qq/001",
        )

        val fullScore = LyricsMatchScorer.score(
            song = targetSong,
            candidateTitle = "长生诀",
            candidateArtist = "西瓜JUN",
            candidateAlbum = "长生诀",
            candidateDurationMs = 301_000L, // ~5 minutes
        )

        val cutScore = LyricsMatchScorer.score(
            song = targetSong,
            candidateTitle = "长生诀",
            candidateArtist = "西瓜JUN",
            candidateAlbum = "长生诀",
            candidateDurationMs = 180_000L, // 3 minutes (short clip / radio version)
        )

        assertTrue(fullScore > cutScore)
        assertTrue(cutScore < 70, "Clip version score ($cutScore) should be penalized below threshold")
    }
}
