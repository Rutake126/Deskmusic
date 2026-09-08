package com.deckmusic.app.util

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets

class AudioTagWriterTest {

    @TempDir
    lateinit var tempFolder: File

    @Test
    fun testWriteMp3Tags() {
        val mp3File = File(tempFolder, "test_song.mp3")
        // 创建模拟的 MP3 音频数据块（至少 200 字节）
        FileOutputStream(mp3File).use { fos ->
            val dummyAudio = ByteArray(500) { 0x55.toByte() }
            fos.write(dummyAudio)
        }

        val success = AudioTagWriter.writeTags(
            file = mp3File,
            title = "東南苦行山【抗戰勝利65周年音樂會】",
            artist = "殷正洋",
            album = "抗戰勝利音樂會",
        )
        assertTrue(success)

        // 验证文件开头存在 ID3v2 头部
        val bytes = mp3File.readBytes()
        assertEquals('I'.code.toByte(), bytes[0])
        assertEquals('D'.code.toByte(), bytes[1])
        assertEquals('3'.code.toByte(), bytes[2])
        assertEquals(3, bytes[3].toInt()) // ID3v2.3

        // 验证内容中包含 TIT2, TPE1, TALB
        val contentString = String(bytes, StandardCharsets.ISO_8859_1)
        assertTrue(contentString.contains("TIT2"))
        assertTrue(contentString.contains("TPE1"))
        assertTrue(contentString.contains("TALB"))

        // 验证末尾 128 字节包含 TAG
        val tail128 = bytes.sliceArray(bytes.size - 128 until bytes.size)
        assertEquals('T'.code.toByte(), tail128[0])
        assertEquals('A'.code.toByte(), tail128[1])
        assertEquals('G'.code.toByte(), tail128[2])

        // 再次写入不同内容，验证覆盖更新依然正确有效
        val updateSuccess = AudioTagWriter.writeTags(
            file = mp3File,
            title = "稻香",
            artist = "周杰伦",
        )
        assertTrue(updateSuccess)
        val updatedBytes = mp3File.readBytes()
        val updatedString = String(updatedBytes, StandardCharsets.ISO_8859_1)
        assertTrue(updatedString.contains("TIT2"))
        assertTrue(updatedString.contains("TPE1"))
    }
}
