package com.deckmusic.app.data.cover.util

import java.util.Locale

object MusicMetadataNormalizer {

    private val NOISE_PATTERNS = listOf(
        Regex("""(?i)\s*\[(official\s*(audio|video|mv|music\s*video)|flac|320k|无损|高品质|纯音乐|伴奏|动态歌词)\]"""),
        Regex("""(?i)\s*\((official\s*(audio|video|mv|music\s*video)|flac|320k|无损|高品质|纯音乐|伴奏|动态歌词)\)"""),
        Regex("""(?i)\s*【(official\s*(audio|video|mv|music\s*video)|flac|320k|无损|高品质|纯音乐|伴奏|动态歌词)】"""),
        Regex("""(?i)\s*-\s*(official\s*(audio|video|mv|music\s*video))"""),
    )

    fun normalizeTitle(title: String?): String {
        if (title.isNullOrBlank()) return ""
        var result = toHalfWidth(title.trim())
        for (pattern in NOISE_PATTERNS) {
            result = result.replace(pattern, "")
        }
        return result.replace(Regex("""\s+"""), " ").trim()
    }

    fun normalizeArtist(artist: String?): String {
        if (artist.isNullOrBlank() || artist.equals("未知艺术家", ignoreCase = true) || artist.equals("<unknown>", ignoreCase = true)) {
            return ""
        }
        val half = toHalfWidth(artist.trim())
        // 清理 feat. / ft. 附加人名，以便进行核心歌手主键匹配
        val mainArtist = half.split(Regex("""(?i)\s+(feat\.|ft\.|&|/)\s+""")).firstOrNull() ?: half
        return mainArtist.replace(Regex("""\s+"""), " ").trim()
    }

    fun normalizeAlbum(album: String?): String {
        if (album.isNullOrBlank() || album.equals("未知专辑", ignoreCase = true) || album.equals("<unknown>", ignoreCase = true)) {
            return ""
        }
        val half = toHalfWidth(album.trim())
        var result = half
        for (pattern in NOISE_PATTERNS) {
            result = result.replace(pattern, "")
        }
        return result.replace(Regex("""\s+"""), " ").trim()
    }

    private fun toHalfWidth(input: String): String {
        val chars = input.toCharArray()
        for (i in chars.indices) {
            val c = chars[i]
            if (c == '\u3000') {
                chars[i] = ' '
            } else if (c in '\uFF01'..'\uFF5E') {
                chars[i] = (c.code - 0xFEE0).toChar()
            }
        }
        return String(chars)
    }
}
