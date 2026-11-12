package com.deckmusic.app.data.source.provider.codec

import com.deckmusic.app.data.lyrics.parser.LyricsCleaningUtils
import java.io.ByteArrayOutputStream
import java.util.zip.Inflater

/**
 * QQ 音乐 QRC / LRC 歌词解密器
 * 将 Hex 加密的 QRC 转换为标准或带逐字时间戳的歌词字符串。
 */
@OptIn(ExperimentalUnsignedTypes::class)
object QQMusicQrcCodec {
    private const val QQ_QRC_KEY = "!@#)(*$%123ZXC!@!@#)(NHL"
    private val qqEncryptedHexRegex = Regex("""^[0-9A-Fa-f]+$""")
    private val qrcLineHeaderRegex = Regex("""^\[\d+,\d+]""")
    private val qrcWordTimestampRegex = Regex("""\((\d+),(\d+)(?:,\d+)?\)""")
    private val qrcXmlLyricRegex = Regex("LyricContent=\"([^\"]*)\"")

    fun decodeQqLyricPayload(raw: String?): String? {
        if (!LyricsCleaningUtils.isValidLyricPayload(raw)) return null
        val value = raw!!.trim()
        val decoded = if (qqEncryptedHexRegex.matches(value) && value.length % 16 == 0) {
            decryptQqQrc(value) ?: return null
        } else {
            value
        }
        val normalized = normalizeQqLyricText(decoded)
        return if (LyricsCleaningUtils.isMeaningfulLyrics(normalized)) normalized else null
    }

    private fun decryptQqQrc(encrypted: String): String? = runCatching {
        val cipherBytes = encrypted.hexToByteArrayOrNull() ?: return@runCatching null
        if (cipherBytes.isEmpty() || cipherBytes.size % 8 != 0) return@runCatching null

        val key = QQ_QRC_KEY.encodeToByteArray()
        val schedule = Array(3) { Array(16) { UByteArray(6) } }
        QQMusicQrcDes.tripleDESKeySetup(key, schedule, QQMusicQrcDes.DECRYPT)
        val plain = ByteArray(cipherBytes.size)
        val output = ByteArray(8)
        var offset = 0
        while (offset < cipherBytes.size) {
            QQMusicQrcDes.tripleDESCrypt(cipherBytes.copyOfRange(offset, offset + 8), output, schedule)
            output.copyInto(plain, destinationOffset = offset)
            offset += 8
        }
        // 优先尝试作为经过 zlib 压缩的 QRC 解压
        val inflated = qrcInflate(plain)?.decodeToString()
        if (!inflated.isNullOrBlank() && !inflated.contains('\uFFFD')) {
            return@runCatching inflated
        }

        // 若不是 zlib 压缩包，检查是否为以 '[' 或 '<?xml' 开头的直接歌词文本（如纯音乐或普通 LRC）
        val directText = plain.decodeToString().trimEnd('\u0000', '\r', '\n', ' ')
        if (!directText.contains('\uFFFD') &&
            (directText.startsWith('[') || directText.startsWith('<')) &&
            LyricsCleaningUtils.isMeaningfulLyrics(directText)
        ) {
            return@runCatching directText
        }
        null
    }.getOrNull()

    private fun normalizeQqLyricText(raw: String): String {
        val lyric = extractQrcXmlLyric(raw) ?: raw
        return lyric.lineSequence().joinToString("\n", transform = ::normalizeQrcLine).trim()
    }

    private fun normalizeQrcLine(originalLine: String): String {
        val line = originalLine.trim()
        val headerMatch = qrcLineHeaderRegex.find(line) ?: return originalLine
        val header = headerMatch.value
        val body = line.substring(headerMatch.range.last + 1)
        val timestamps = qrcWordTimestampRegex.findAll(body).toList()
        if (timestamps.isEmpty()) return line

        if (timestamps.first().range.first > 0) {
            return buildString {
                append(header)
                var textStart = 0
                timestamps.forEach { timestamp ->
                    val text = body.substring(textStart, timestamp.range.first)
                    append('(')
                    append(timestamp.groupValues[1])
                    append(',')
                    append(timestamp.groupValues[2])
                    append(",0)")
                    append(text)
                    textStart = timestamp.range.last + 1
                }
                if (textStart < body.length) {
                    append(body.substring(textStart))
                }
            }
        }

        return header + qrcWordTimestampRegex.replace(body) { match ->
            "(${match.groupValues[1]},${match.groupValues[2]},0)"
        }
    }

    private fun extractQrcXmlLyric(raw: String): String? {
        val match = qrcXmlLyricRegex.find(raw) ?: return null
        return decodeXmlEntities(match.groupValues[1])
    }

    private fun decodeXmlEntities(value: String): String = value
        .replace("&#13;", "\r")
        .replace("&#10;", "\n")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&amp;", "&")

    private fun qrcInflate(data: ByteArray): ByteArray? = runCatching {
        val inflater = Inflater()
        try {
            inflater.setInput(data)
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(4 * 1024)
            while (!inflater.finished()) {
                val count = inflater.inflate(buffer)
                if (count > 0) {
                    output.write(buffer, 0, count)
                } else if (inflater.needsInput() || inflater.needsDictionary()) {
                    break
                } else {
                    error("QQ QRC zlib stream made no progress")
                }
            }
            output.toByteArray().takeIf { it.isNotEmpty() }
        } finally {
            inflater.end()
        }
    }.getOrNull()

    private fun String.hexToByteArrayOrNull(): ByteArray? {
        if (length % 2 != 0) return null
        val result = ByteArray(length / 2)
        var index = 0
        while (index < length) {
            val high = this[index].digitToIntOrNull(16) ?: return null
            val low = this[index + 1].digitToIntOrNull(16) ?: return null
            result[index / 2] = ((high shl 4) or low).toByte()
            index += 2
        }
        return result
    }
}
