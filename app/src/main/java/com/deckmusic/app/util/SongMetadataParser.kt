package com.deckmusic.app.util

data class ParsedSongMetadata(
    val title: String,
    val artist: String,
)

object SongMetadataParser {
    const val UNKNOWN_ARTIST_LABEL = "未知艺术家"

    private val UNKNOWN_ARTIST_KEYWORDS = setOf(
        "未知艺术家",
        "未知歌手",
        "<unknown>",
        "unknown",
        "unknown artist",
    )

    private val VERSION_NOISE_REGEX = Regex(
        """(?i)(live|mv|remix|cover|official|audio|video|320k|flac|无损|伴奏|高品质|纯音乐|原声|演唱会|音乐会)""",
    )

    /**
     * 判断歌手字符串是否属于未知状态。
     */
    fun isUnknownArtist(artist: String?): Boolean {
        if (artist.isNullOrBlank()) return true
        val clean = artist.trim().lowercase()
        return clean in UNKNOWN_ARTIST_KEYWORDS || clean == "<unknown>"
    }

    /**
     * 智能解析歌曲标题与歌手。
     *
     * @param rawTitle 媒体库/检索器提取出的原始标题
     * @param rawArtist 媒体库/检索器提取出的原始歌手
     * @param displayName 文件名（可含后缀）
     */
    fun parse(
        rawTitle: String?,
        rawArtist: String?,
        displayName: String? = null,
    ): ParsedSongMetadata {
        val cleanTitle = rawTitle?.trim().orEmpty()
        val cleanArtist = rawArtist?.trim().orEmpty()

        // 1. 如果歌手本身已知且有效，则保留
        if (!isUnknownArtist(cleanArtist)) {
            return ParsedSongMetadata(
                title = cleanTitle.ifBlank {
                    displayName?.substringBeforeLast('.')?.trim()?.ifBlank { "本地音频" } ?: "本地音频"
                },
                artist = cleanArtist,
            )
        }

        // 2. 歌手为未知，依次尝试从 rawTitle 与 displayName 解析
        val fileNameWithoutExt = displayName
            ?.substringBeforeLast('.')
            ?.trim()
            .orEmpty()

        // 优先从 rawTitle 解析，如果 rawTitle 没有有效分隔，再尝试从文件名解析
        val candidates = listOf(cleanTitle, fileNameWithoutExt)
            .filter { it.isNotBlank() }
            .distinct()

        for (candidate in candidates) {
            val parsed = parseCandidate(candidate)
            if (parsed != null && !isUnknownArtist(parsed.artist)) {
                return parsed
            }
        }

        // 无法识别出歌手时，返回原标题或文件名，歌手仍为未知艺术家
        val finalTitle = cleanTitle.ifBlank { fileNameWithoutExt.ifBlank { "本地音频" } }
        return ParsedSongMetadata(
            title = finalTitle,
            artist = UNKNOWN_ARTIST_LABEL,
        )
    }

    private fun parseCandidate(text: String): ParsedSongMetadata? {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return null

        // 模式 1：前后包围连字符，如 "-殷正洋- 東南苦行山【抗戰勝利65周年音樂會】"
        val enclosedHyphenRegex = Regex("""^[-_~]+\s*([^-_\s~][^-_~]*?[^-_\s~])\s*[-_~]+\s*(.+)$""")
        enclosedHyphenRegex.matchEntire(trimmed)?.let { match ->
            val artistPart = match.groupValues[1].trim()
            val titlePart = match.groupValues[2].trim()
            if (artistPart.isNotBlank() && titlePart.isNotBlank()) {
                return ParsedSongMetadata(title = titlePart, artist = artistPart)
            }
        }

        // 模式 2：前置括号歌手，如 "【殷正洋】東南苦行山【抗戰勝利65周年音樂會】" 或 "[周杰伦] 稻香"
        val frontBracketRegex = Regex("""^[【\[\(（]([^\s】\]\)）]+)[】\]\)）]\s*[-_]?\s*(.+)$""")
        frontBracketRegex.matchEntire(trimmed)?.let { match ->
            val artistPart = match.groupValues[1].trim()
            val titlePart = match.groupValues[2].trim()
            // 确保括号内的不是单纯的音质/版本标签（例如 [FLAC] 或 [无损]）
            if (artistPart.isNotBlank() && titlePart.isNotBlank() && !isPureNoiseTag(artistPart)) {
                return ParsedSongMetadata(title = titlePart, artist = artistPart)
            }
        }

        // 模式 3：标准分隔符，如 "東南苦行山 - 殷正洋【抗戰勝利65周年音樂會】" 或 "周杰伦 - 稻香"
        if (trimmed.contains(" - ") || trimmed.contains(" – ")) {
            val delimiter = if (trimmed.contains(" - ")) " - " else " – "
            val parts = trimmed.split(delimiter, limit = 2)
            if (parts.size == 2) {
                val part1 = parts[0].trim()
                val part2 = parts[1].trim()

                // 情况 3A：part2 带有演唱/翻唱提示，如 "東南苦行山 - 殷正洋 演唱"
                val singingRegex = Regex("""^(.+?)\s*(演唱|翻唱|主唱|Cover|feat\.|ft\.)$""", RegexOption.IGNORE_CASE)
                singingRegex.matchEntire(part2)?.let { match ->
                    val singer = match.groupValues[1].trim()
                    if (singer.isNotBlank()) {
                        return ParsedSongMetadata(title = part1, artist = singer)
                    }
                }

                // 情况 3B：part1 包含版本/演出标签，part2 为纯歌手，如 "東南苦行山【抗戰勝利65周年音樂會】 - 殷正洋"
                if (hasTrailingBracket(part1) && !hasTrailingBracket(part2) && !isPureNoiseTag(part2)) {
                    return ParsedSongMetadata(title = part1, artist = part2)
                }

                // 情况 3C：part2 包含 歌手 + 演出标签，且 part1 较长（通常为歌名），如 "東南苦行山 - 殷正洋【抗戰勝利65周年音樂會】"
                val part2TagMatch = Regex("""^([^\s【\[\(（]+)\s*([【\[\(（].+[】\]\)）])$""").matchEntire(part2)
                if (part2TagMatch != null) {
                    val candidateArtist = part2TagMatch.groupValues[1].trim()
                    val tag = part2TagMatch.groupValues[2].trim()
                    // 若 part1 较长(>4)且 candidateArtist 是典型 2-4 字人名，说明是 "歌名 - 歌手【演出】"
                    if (part1.length > 4 && candidateArtist.length in 2..4 && !isPureNoiseTag(candidateArtist)) {
                        val fullTitle = if (part1.contains(tag)) part1 else "$part1$tag"
                        return ParsedSongMetadata(title = fullTitle, artist = candidateArtist)
                    }
                }

                // 情况 3D：标准 "歌手 - 歌名" 惯例（如 "周杰伦 - 稻香", "殷正洋 - 東南苦行山【抗戰勝利65周年音樂會】"）
                if (part1.isNotBlank() && part2.isNotBlank()) {
                    return ParsedSongMetadata(title = part2, artist = part1)
                }
            }
        }

        // 模式 4：尾随括号标注歌手，如 "東南苦行山 (殷正洋)"，且括号内不是单纯的版本标签
        val trailingBracketRegex = Regex("""^(.+?)\s*[（\(]([^\s）\)]+)[）\)]$""")
        trailingBracketRegex.matchEntire(trimmed)?.let { match ->
            val titlePart = match.groupValues[1].trim()
            val artistPart = match.groupValues[2].trim()
            if (titlePart.isNotBlank() && artistPart.isNotBlank() && !isPureNoiseTag(artistPart)) {
                return ParsedSongMetadata(title = titlePart, artist = artistPart)
            }
        }

        return null
    }

    private fun isPureNoiseTag(tag: String): Boolean {
        val clean = tag.trim().lowercase()
        return clean in setOf("flac", "ape", "wav", "mp3", "320k", "无损", "高品质", "伴奏", "live", "mv", "remix") ||
            VERSION_NOISE_REGEX.matches(clean)
    }

    private fun hasTrailingBracket(text: String): Boolean {
        return text.endsWith("】") || text.endsWith("]") || text.endsWith(")") || text.endsWith("）")
    }
}
