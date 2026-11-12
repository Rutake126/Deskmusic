package com.deckmusic.app.data.lyrics.parser

import android.util.Base64

/**
 * 歌词文本清洗、校验与安全解码工具
 */
object LyricsCleaningUtils {

    private val INVALID_STRINGS = setOf(
        "0",
        "null",
        "undefined",
        "{}",
        "[]",
        "=",
        "--",
        "...",
        "暂无歌词",
        "纯音乐，请欣赏",
    )

    private val CIP_GARBAGE_REGEX = Regex("""^%CIP.*""", RegexOption.IGNORE_CASE)
    private val BASE64_CHAR_REGEX = Regex("""^[A-Za-z0-9+/=\r\n\s]+$""")
    private val CJK_REGEX = Regex("""[\u4e00-\u9fa5]""")
    private val ENCRYPTED_HEX_REGEX = Regex("""^[0-9A-Fa-f]{32,}$""")

    /**
     * 判断接口返回的原始歌词载荷是否有效（排除 0, null, 空白及无意义占位）
     */
    fun isValidLyricPayload(raw: String?): Boolean {
        if (raw == null) return false
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        val lower = trimmed.lowercase()
        if (lower in INVALID_STRINGS) return false
        if (trimmed.startsWith("%CIP", ignoreCase = true)) return false
        return true
    }

    /**
     * 判断单行歌词文本是否为有效可展示内容（严格排除未解密的 Hex 密文、CIP 垃圾字符等）
     */
    fun isCleanLyricLine(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        val lower = trimmed.lowercase()
        if (lower in INVALID_STRINGS) return false
        if (trimmed.startsWith("%CIP", ignoreCase = true)) return false
        // 排除未解密的超长 Hex 密文
        if (ENCRYPTED_HEX_REGEX.matches(trimmed)) return false
        // 排除包含乱码替换字符 \uFFFD 或不可见控制字符的行
        if (trimmed.contains('\uFFFD')) return false
        val controlCharCount = trimmed.count { it.code in 0..8 || it.code in 14..31 }
        if (controlCharCount > 0) return false
        // 单个标点符号或纯等号/下划线过滤
        if (trimmed.length <= 2 && trimmed.all { !it.isLetterOrDigit() }) return false
        return true
    }

    /**
     * 判断一段完整歌词内容是否具有实际意义（至少包含一条干净歌词行，且自身绝不能是纯 Hex 密文）
     */
    fun isMeaningfulLyrics(content: String?): Boolean {
        if (!isValidLyricPayload(content)) return false
        val trimmedAll = content!!.trim()
        if (ENCRYPTED_HEX_REGEX.matches(trimmedAll)) return false
        val lines = content.lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.startsWith('[') && !it.startsWith('{') }
            .toList()
        if (lines.isEmpty()) {
            // 如果含有带时间戳的行，检查剥离时间戳后的文本
            val timestampedLines = content.lineSequence()
                .map { line ->
                    line.replace(Regex("""\[\d+[:,\.]\d+.*?\]"""), "")
                        .replace(Regex("""\(\d+,\d+.*?\)|\[\d+,\d+\]"""), "")
                        .trim()
                }
                .filter { isCleanLyricLine(it) }
                .toList()
            return timestampedLines.isNotEmpty()
        }
        return lines.any { isCleanLyricLine(it) }
    }

    /**
     * 判定字符串是否极可能为 Base64 编码字符串：
     * 1. 不包含 CJK 中文字符
     * 2. 不包含 LRC 时间轴标志 '['
     * 3. 仅含 Base64 字母表字符且长度 >= 4
     */
    fun isLikelyBase64(raw: String?): Boolean {
        if (raw == null) return false
        val trimmed = raw.trim()
        if (trimmed.length < 4) return false
        if (CJK_REGEX.containsMatchIn(trimmed)) return false
        if (trimmed.contains('[')) return false
        return BASE64_CHAR_REGEX.matches(trimmed)
    }

    /**
     * 安全的 Base64 解码，若解码结果包含乱码（\uFFFD 或不可见控制字符）则返回 null，避免损坏原文
     */
    fun decodeBase64Safe(raw: String?): String? {
        if (!isLikelyBase64(raw)) return null
        return runCatching {
            val bytes = Base64.decode(raw!!.trim(), Base64.DEFAULT)
            if (bytes.isEmpty()) return@runCatching null
            val decoded = String(bytes, Charsets.UTF_8)
            // 校验解码结果：若包含乱码字符 \uFFFD 或过多非文本控制符，说明不是有效 UTF-8 文本
            if (decoded.contains('\uFFFD')) return@runCatching null
            val controlCharCount = decoded.count { it.code in 0..8 || it.code in 14..31 }
            if (controlCharCount > 0) return@runCatching null
            decoded.takeIf(::isMeaningfulLyrics)
        }.getOrNull()
    }
}
