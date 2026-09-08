package com.deckmusic.app.data.lyrics.parser

import com.deckmusic.app.data.model.LyricLine
import com.deckmusic.app.data.model.LyricTrack
import com.deckmusic.app.data.model.Lyrics
import com.deckmusic.app.data.model.LyricsMetadata
import com.deckmusic.app.data.model.LyricsSource

/**
 * 标准 LRC 及多轨/双语扩展 LRC 解析器
 */
class LrcParser : LyricsParser {

    override fun canParse(content: String): Boolean {
        if (content.isBlank()) return false
        return LRC_TIME_REGEX.containsMatchIn(content)
    }

    override fun parse(content: String): Lyrics {
        if (content.isBlank()) return Lyrics.EMPTY

        val translationSection = content.substringAfter(FUO_TRANSLATION_SEP, "").trim()
        val primaryContent = content.substringBefore(FUO_TRANSLATION_SEP)

        val mainLines = mutableListOf<LyricLine>()
        val transLines = mutableListOf<LyricLine>()
        var metaTitle: String? = null
        var metaArtist: String? = null
        var metaAlbum: String? = null
        var metaBy: String? = null
        var metaOffsetMs = 0L

        // 临时记录各时间戳出现次数，用于判定同时间戳出现的翻译行
        val timestampOccurrences = mutableMapOf<Long, Int>()

        primaryContent.lineSequence().forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isBlank() || trimmed.startsWith('{')) return@forEach

            // 提取元数据标签 [ti:xxx], [ar:xxx], [al:xxx], [offset:xxx]
            META_TAG_REGEX.matchEntire(trimmed)?.let { match ->
                val key = match.groupValues[1].lowercase()
                val value = match.groupValues[2].trim()
                when (key) {
                    "ti" -> metaTitle = value
                    "ar" -> metaArtist = value
                    "al" -> metaAlbum = value
                    "by" -> metaBy = value
                    "offset" -> metaOffsetMs = value.toLongOrNull() ?: 0L
                }
                return@forEach
            }

            val lrcMatches = LRC_TIME_REGEX.findAll(trimmed).toList()
            if (lrcMatches.isNotEmpty()) {
                val cleanText = trimmed.replace(LRC_TIME_REGEX, "").trim()
                if (LyricsCleaningUtils.isCleanLyricLine(cleanText)) {
                    lrcMatches.forEach matchLoop@{ match ->
                        val timeMs = parseLrcTime(match) ?: return@matchLoop
                        val count = timestampOccurrences.getOrDefault(timeMs, 0)
                        timestampOccurrences[timeMs] = count + 1

                        // 如果同一时间戳出现第二次，且主行已有相同时间戳的内容，视作双语翻译行
                        if (count >= 1) {
                            transLines += LyricLine(timeMs = timeMs, text = cleanText)
                        } else {
                            mainLines += LyricLine(timeMs = timeMs, text = cleanText)
                        }
                    }
                }
            }
        }

        // 解析独立翻译段
        if (translationSection.isNotBlank()) {
            translationSection.lineSequence().forEach { rawLine ->
                val trimmed = rawLine.trim()
                val match = LRC_TIME_REGEX.find(trimmed)
                if (match != null) {
                    val timeMs = parseLrcTime(match)
                    val text = trimmed.replace(LRC_TIME_REGEX, "").trim()
                    if (timeMs != null && LyricsCleaningUtils.isCleanLyricLine(text)) {
                        transLines += LyricLine(timeMs = timeMs, text = text)
                    }
                }
            }
        }

        if (mainLines.isNotEmpty()) {
            val sortedMain = mainLines.sortedBy { it.timeMs }
            // 自动推导每行 endTimeMs 为下一行起始时间
            val withEndTimes = sortedMain.mapIndexed { index, line ->
                val nextStart = sortedMain.getOrNull(index + 1)?.timeMs ?: (line.timeMs + 5_000L)
                line.copy(endTimeMs = nextStart)
            }
            return Lyrics(
                mainTrack = LyricTrack(withEndTimes),
                translationTrack = if (transLines.isNotEmpty()) LyricTrack(transLines.sortedBy { it.timeMs }) else null,
                metadata = LyricsMetadata(
                    title = metaTitle,
                    artist = metaArtist,
                    album = metaAlbum,
                    by = metaBy,
                    offsetMs = metaOffsetMs,
                    isWordSynced = false,
                ),
                source = LyricsSource.LRCLIB,
            )
        }

        // 3. 无时间轴纯文本回退
        val plainLines = content.lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.startsWith('[') && !it.startsWith('{') && LyricsCleaningUtils.isCleanLyricLine(it) }
            .mapIndexed { index, text ->
                LyricLine(
                    timeMs = index * PLAIN_LINE_INTERVAL_MS,
                    text = text,
                    endTimeMs = (index + 1) * PLAIN_LINE_INTERVAL_MS,
                )
            }
            .toList()

        if (plainLines.isEmpty()) {
            return Lyrics.EMPTY
        }

        return Lyrics(
            mainTrack = LyricTrack(plainLines),
            metadata = LyricsMetadata(isTimed = false, isWordSynced = false),
            source = LyricsSource.UNKNOWN,
        )
    }

    private fun parseLrcTime(match: MatchResult): Long? {
        val min = match.groupValues[1].toLongOrNull() ?: return null
        val sec = match.groupValues[2].toLongOrNull() ?: return null
        val fractionStr = match.groupValues[3]
        val millis = when (fractionStr.length) {
            1 -> (fractionStr.toLongOrNull() ?: 0L) * 100L
            2 -> (fractionStr.toLongOrNull() ?: 0L) * 10L
            3 -> fractionStr.toLongOrNull() ?: 0L
            else -> 0L
        }
        return (min * 60_000L) + (sec * 1_000L) + millis
    }

    companion object {
        private const val PLAIN_LINE_INTERVAL_MS = 4_000L
        private val LRC_TIME_REGEX = Regex("""\[(\d{1,3}):(\d{1,2})(?:\.(\d{1,3}))?\]""")
        private val META_TAG_REGEX = Regex("""^\[([a-zA-Z]+):(.*)\]$""")
        private const val FUO_TRANSLATION_SEP = "__FUO_LYRIC_TRANSLATION__"
    }
}
