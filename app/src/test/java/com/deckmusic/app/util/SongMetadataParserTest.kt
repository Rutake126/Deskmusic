package com.deckmusic.app.util

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SongMetadataParserTest {

    @Test
    fun testIsUnknownArtist() {
        assertTrue(SongMetadataParser.isUnknownArtist(null))
        assertTrue(SongMetadataParser.isUnknownArtist(""))
        assertTrue(SongMetadataParser.isUnknownArtist("   "))
        assertTrue(SongMetadataParser.isUnknownArtist("未知艺术家"))
        assertTrue(SongMetadataParser.isUnknownArtist("<unknown>"))
        assertTrue(SongMetadataParser.isUnknownArtist("Unknown"))
        assertTrue(SongMetadataParser.isUnknownArtist("Unknown Artist"))

        assertFalse(SongMetadataParser.isUnknownArtist("殷正洋"))
        assertFalse(SongMetadataParser.isUnknownArtist("周杰伦"))
    }

    @Test
    fun testParse_enclosedHyphens() {
        // 用户反馈的案例：-殷正洋- 東南苦行山【抗戰勝利65周年音樂會】
        val result = SongMetadataParser.parse(
            rawTitle = "-殷正洋- 東南苦行山【抗戰勝利65周年音樂會】",
            rawArtist = "未知艺术家",
            displayName = "-殷正洋- 東南苦行山【抗戰勝利65周年音樂會】.mp3",
        )
        assertEquals("殷正洋", result.artist)
        assertEquals("東南苦行山【抗戰勝利65周年音樂會】", result.title)
    }

    @Test
    fun testParse_titleWithArtistAndConcertTag() {
        // 用户反馈的案例：東南苦行山 - 殷正洋【抗戰勝利65周年音樂會】
        val result = SongMetadataParser.parse(
            rawTitle = "東南苦行山 - 殷正洋【抗戰勝利65周年音樂會】",
            rawArtist = "",
            displayName = "東南苦行山 - 殷正洋【抗戰勝利65周年音樂會】.mp3",
        )
        assertEquals("殷正洋", result.artist)
        assertEquals("東南苦行山【抗戰勝利65周年音樂會】", result.title)
    }

    @Test
    fun testParse_standardArtistDashTitle() {
        val result = SongMetadataParser.parse(
            rawTitle = "殷正洋 - 東南苦行山【抗戰勝利65周年音樂會】",
            rawArtist = "<unknown>",
            displayName = "殷正洋 - 東南苦行山【抗戰勝利65周年音樂會】.flac",
        )
        assertEquals("殷正洋", result.artist)
        assertEquals("東南苦行山【抗戰勝利65周年音樂會】", result.title)
    }

    @Test
    fun testParse_standardArtistDashTitleSimple() {
        val result = SongMetadataParser.parse(
            rawTitle = "周杰伦 - 稻香",
            rawArtist = null,
            displayName = "周杰伦 - 稻香.mp3",
        )
        assertEquals("周杰伦", result.artist)
        assertEquals("稻香", result.title)
    }

    @Test
    fun testParse_frontBrackets() {
        val result1 = SongMetadataParser.parse(
            rawTitle = "【殷正洋】東南苦行山【抗戰勝利65周年音樂會】",
            rawArtist = "未知艺术家",
        )
        assertEquals("殷正洋", result1.artist)
        assertEquals("東南苦行山【抗戰勝利65周年音樂會】", result1.title)

        val result2 = SongMetadataParser.parse(
            rawTitle = "[周杰伦] 稻香",
            rawArtist = "",
        )
        assertEquals("周杰伦", result2.artist)
        assertEquals("稻香", result2.title)
    }

    @Test
    fun testParse_trailingParentheses() {
        val result = SongMetadataParser.parse(
            rawTitle = "東南苦行山 (殷正洋)",
            rawArtist = null,
        )
        assertEquals("殷正洋", result.artist)
        assertEquals("東南苦行山", result.title)
    }

    @Test
    fun testParse_fromDisplayNameWhenTitleHasNoArtist() {
        val result = SongMetadataParser.parse(
            rawTitle = "本地音频",
            rawArtist = "未知艺术家",
            displayName = "-殷正洋- 東南苦行山【抗戰勝利65周年音樂會】.mp3",
        )
        assertEquals("殷正洋", result.artist)
        assertEquals("東南苦行山【抗戰勝利65周年音樂會】", result.title)
    }

    @Test
    fun testParse_knownArtistRetained() {
        val result = SongMetadataParser.parse(
            rawTitle = "東南苦行山",
            rawArtist = "殷正洋",
            displayName = "track.mp3",
        )
        assertEquals("殷正洋", result.artist)
        assertEquals("東南苦行山", result.title)
    }
}
