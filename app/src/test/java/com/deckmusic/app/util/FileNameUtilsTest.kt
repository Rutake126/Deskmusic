package com.deckmusic.app.util

import com.deckmusic.app.data.model.Song
import android.net.Uri
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FileNameUtilsTest {

    @Test
    fun testSanitizeFileName() {
        assertEquals("My_Song", FileNameUtils.sanitizeFileName("My/Song"))
        assertEquals("Track_Name", FileNameUtils.sanitizeFileName("Track:Name"))
        assertEquals("Song_Special", FileNameUtils.sanitizeFileName("Song*Special?\"<>|"))
        assertEquals("Normal Song", FileNameUtils.sanitizeFileName("  Normal Song  "))
        assertEquals("Song", FileNameUtils.sanitizeFileName("Song..."))
    }

    @Test
    fun testExtractFileNameAndExtension() {
        val (name1, ext1) = FileNameUtils.extractFileNameAndExtension("/storage/emulated/0/Music/Song.MP3")
        assertEquals("Song.MP3", name1)
        assertEquals("mp3", ext1)

        val (name2, ext2) = FileNameUtils.extractFileNameAndExtension("content://media/external/audio/123/Track.flac?query=1")
        assertEquals("Track.flac", name2)
        assertEquals("flac", ext2)

        val (name3, ext3) = FileNameUtils.extractFileNameAndExtension("/path/to/noext")
        assertEquals("noext", name3)
        assertEquals("", ext3)
    }

    @Test
    fun testComputeTargetFileName_standardTitle() {
        val result = FileNameUtils.computeTargetFileName(
            originalFileName = "晴天.mp3",
            title = "夜曲",
            artist = "周杰伦",
            extension = "mp3",
        )
        assertEquals("夜曲.mp3", result)
    }

    @Test
    fun testComputeTargetFileName_artistTitleFormat() {
        val result = FileNameUtils.computeTargetFileName(
            originalFileName = "周杰伦 - 晴天.mp3",
            title = "夜曲",
            artist = "周杰伦",
            extension = "mp3",
        )
        assertEquals("周杰伦 - 夜曲.mp3", result)
    }

    @Test
    fun testComputeTargetFileName_titleArtistFormat() {
        val result = FileNameUtils.computeTargetFileName(
            originalFileName = "晴天 - 周杰伦.flac",
            title = "夜曲",
            artist = "周杰伦",
            extension = "flac",
        )
        assertEquals("夜曲 - 周杰伦.flac", result)
    }

    @Test
    fun testComputeTargetFileName_enclosedHyphenFormat() {
        // 测试从 -殷正洋- 東南苦行山... 规范化为 殷正洋 - 東南苦行山...
        val result = FileNameUtils.computeTargetFileName(
            originalFileName = "-殷正洋- 東南苦行山【抗戰勝利65周年音樂會】.mp3",
            title = "東南苦行山【抗戰勝利65周年音樂會】",
            artist = "殷正洋",
            extension = "mp3",
        )
        assertEquals("殷正洋 - 東南苦行山【抗戰勝利65周年音樂會】.mp3", result)
    }

    @Test
    fun testComputeTargetFileName_illegalCharsSanitized() {
        val result = FileNameUtils.computeTargetFileName(
            originalFileName = "test.mp3",
            title = "AC/DC - Back",
            artist = "AC/DC",
            extension = "mp3",
        )
        assertEquals("AC_DC - Back.mp3", result)
    }

    @Test
    fun testComputeDefaultFileName_fromSong() {
        val song = Song(
            id = 1L,
            title = "七里香",
            artist = "周杰伦",
            album = "七里香",
            durationMs = 300000L,
            uri = io.mockk.mockk(relaxed = true),
            albumArtUri = null,
            sourcePath = "/storage/emulated/0/Music/周杰伦 - 七里香.mp3",
        )
        val defaultName = FileNameUtils.computeDefaultFileName(song, "稻香", "周杰伦")
        assertEquals("周杰伦 - 稻香.mp3", defaultName)
    }
}
