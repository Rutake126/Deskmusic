package com.deckmusic.app.util

import android.util.Log
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets

object AudioTagWriter {
    private const val TAG = "AudioTagWriter"

    /**
     * 将歌名、歌手和专辑信息安全写入音频文件的内置元数据标签中。
     * 目前重点支持 MP3（ID3v2.3 UTF-16 Unicode 与 ID3v1 标签）。
     *
     * @return true 若成功写入，false 若不支持该格式或写入失败（原文件将保持完好）。
     */
    fun writeTags(
        file: File,
        title: String,
        artist: String,
        album: String? = null,
    ): Boolean {
        if (!file.exists() || !file.canWrite()) {
            logWarn("File cannot be written or does not exist: ${file.absolutePath}")
            return false
        }

        val ext = file.extension.lowercase()
        return when (ext) {
            "mp3" -> writeMp3Tags(file, title.trim(), artist.trim(), album?.trim().orEmpty())
            else -> {
                logDebug("Audio format .$ext does not support ID3 tag writer currently")
                false
            }
        }
    }

    private fun writeMp3Tags(
        file: File,
        title: String,
        artist: String,
        album: String,
    ): Boolean = runCatching {
        val originalLength = file.length()
        if (originalLength < 10) return false

        var audioStartOffset = 0L
        var audioEndOffset = originalLength

        // 1. 检测是否已有 ID3v2 头部
        FileInputStream(file).use { fis ->
            val header = ByteArray(10)
            val read = fis.read(header)
            if (read == 10 && header[0] == 'I'.code.toByte() && header[1] == 'D'.code.toByte() && header[2] == '3'.code.toByte()) {
                val size = ((header[6].toInt() and 0x7F) shl 21) or
                    ((header[7].toInt() and 0x7F) shl 14) or
                    ((header[8].toInt() and 0x7F) shl 7) or
                    (header[9].toInt() and 0x7F)
                audioStartOffset = 10L + size
            }
        }

        // 2. 检测末尾是否已有 128 字节的 ID3v1 标签
        if (originalLength >= audioStartOffset + 128) {
            FileInputStream(file).use { fis ->
                fis.channel.position(originalLength - 128)
                val tagBuf = ByteArray(3)
                if (fis.read(tagBuf) == 3 && tagBuf[0] == 'T'.code.toByte() && tagBuf[1] == 'A'.code.toByte() && tagBuf[2] == 'G'.code.toByte()) {
                    audioEndOffset = originalLength - 128
                }
            }
        }

        if (audioStartOffset >= audioEndOffset) {
            logWarn("Invalid audio offset bounds for MP3: start=$audioStartOffset, end=$audioEndOffset")
            return false
        }

        // 3. 构建新的 ID3v2.3 标签块
        val titleFrame = buildId3v2TextFrame("TIT2", title)
        val artistFrame = buildId3v2TextFrame("TPE1", artist)
        val albumFrame = if (album.isNotBlank()) buildId3v2TextFrame("TALB", album) else ByteArray(0)

        val paddingSize = 512
        val framesSize = titleFrame.size + artistFrame.size + albumFrame.size
        val totalContentSize = framesSize + paddingSize

        val id3v2Header = ByteArray(10).apply {
            this[0] = 'I'.code.toByte()
            this[1] = 'D'.code.toByte()
            this[2] = '3'.code.toByte()
            this[3] = 3 // ID3v2.3
            this[4] = 0 // Revision
            this[5] = 0 // Flags
            this[6] = ((totalContentSize shr 21) and 0x7F).toByte()
            this[7] = ((totalContentSize shr 14) and 0x7F).toByte()
            this[8] = ((totalContentSize shr 7) and 0x7F).toByte()
            this[9] = (totalContentSize and 0x7F).toByte()
        }

        // 4. 构建新的 ID3v1 标签块（128 字节）
        val id3v1Tag = buildId3v1Tag(title, artist, album)

        // 5. 写入临时文件
        val tempFile = File(file.parentFile, "${file.name}.${System.currentTimeMillis()}.id3tmp")
        try {
            FileOutputStream(tempFile).use { fos ->
                // A. 写入 ID3v2 头与帧
                fos.write(id3v2Header)
                fos.write(titleFrame)
                fos.write(artistFrame)
                if (albumFrame.isNotEmpty()) fos.write(albumFrame)
                fos.write(ByteArray(paddingSize)) // padding

                // B. 拷贝原音频数据流
                FileInputStream(file).use { fis ->
                    fis.channel.position(audioStartOffset)
                    val buffer = ByteArray(64 * 1024)
                    var bytesRemaining = audioEndOffset - audioStartOffset
                    while (bytesRemaining > 0) {
                        val toRead = minOf(buffer.size.toLong(), bytesRemaining).toInt()
                        val read = fis.read(buffer, 0, toRead)
                        if (read <= 0) break
                        fos.write(buffer, 0, read)
                        bytesRemaining -= read
                    }
                }

                // C. 写入 ID3v1 标签
                fos.write(id3v1Tag)
                fos.flush()
            }

            // 6. 原子替换
            if (tempFile.length() > 0) {
                val renamed = tempFile.renameTo(file)
                if (!renamed) {
                    file.delete()
                    tempFile.renameTo(file)
                }
                logInfo("Successfully wrote ID3v2.3/ID3v1 tags to ${file.name}")
                true
            } else {
                tempFile.delete()
                false
            }
        } catch (e: Exception) {
            tempFile.delete()
            logError("Failed to write MP3 tags: ${e.message}", e)
            false
        }
    }.getOrElse { e ->
        logError("writeMp3Tags error: ${e.message}", e)
        false
    }

    private fun buildId3v2TextFrame(frameId: String, text: String): ByteArray {
        if (text.isBlank()) return ByteArray(0)
        // ID3v2.3 规范：编码 1 为 UTF-16 with BOM (0xFF, 0xFE 小端序)
        val textBytes = text.toByteArray(StandardCharsets.UTF_16LE)
        val frameDataSize = 1 + 2 + textBytes.size // 1 字节编码 + 2 字节 BOM + 文本内容

        val frame = ByteArray(10 + frameDataSize)
        val idBytes = frameId.toByteArray(StandardCharsets.US_ASCII)
        idBytes.copyInto(frame, 0)

        // 4 字节标准大端序大小
        frame[4] = ((frameDataSize shr 24) and 0xFF).toByte()
        frame[5] = ((frameDataSize shr 16) and 0xFF).toByte()
        frame[6] = ((frameDataSize shr 8) and 0xFF).toByte()
        frame[7] = (frameDataSize and 0xFF).toByte()

        // 2 字节标志 flags = 0
        frame[8] = 0
        frame[9] = 0

        // 帧数据
        frame[10] = 1 // 编码: UTF-16 with BOM
        frame[11] = 0xFF.toByte() // BOM LE
        frame[12] = 0xFE.toByte()
        textBytes.copyInto(frame, 13)

        return frame
    }

    private fun buildId3v1Tag(title: String, artist: String, album: String): ByteArray {
        val tag = ByteArray(128)
        tag[0] = 'T'.code.toByte()
        tag[1] = 'A'.code.toByte()
        tag[2] = 'G'.code.toByte()

        fun writeFixedField(str: String, offset: Int, maxLen: Int) {
            val bytes = str.toByteArray(StandardCharsets.UTF_8)
            val len = minOf(bytes.size, maxLen)
            System.arraycopy(bytes, 0, tag, offset, len)
        }

        writeFixedField(title, 3, 30)
        writeFixedField(artist, 33, 30)
        writeFixedField(album, 63, 30)
        // year (4 bytes, offset 93)
        // comment (28 bytes, offset 97)
        // zero byte at 125
        tag[125] = 0
        tag[126] = 1 // track number
        tag[127] = 255.toByte() // genre unknown
        return tag
    }

    private fun logInfo(msg: String) {
        runCatching { android.util.Log.i(TAG, msg) }
    }

    private fun logWarn(msg: String) {
        runCatching { android.util.Log.w(TAG, msg) }
    }

    private fun logError(msg: String, t: Throwable? = null) {
        runCatching { android.util.Log.e(TAG, msg, t) }
    }

    private fun logDebug(msg: String) {
        runCatching { android.util.Log.d(TAG, msg) }
    }
}
