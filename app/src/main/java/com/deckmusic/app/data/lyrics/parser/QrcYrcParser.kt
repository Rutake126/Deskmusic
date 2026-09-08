package com.deckmusic.app.data.lyrics.parser

import com.deckmusic.app.data.model.LyricLine
import com.deckmusic.app.data.model.LyricTrack
import com.deckmusic.app.data.model.LyricWord
import com.deckmusic.app.data.model.Lyrics
import com.deckmusic.app.data.model.LyricsMetadata
import com.deckmusic.app.data.model.LyricsSource

/**
 * QRC / YRC 逐字时间戳歌词解析器
 *
 * 格式规范：
 * [startMs, durationMs](wordStart, wordDuration, 0)word1(wordStart2, wordDuration2, 0)word2...
 */
class QrcYrcParser : LyricsParser {

    override fun canParse(content: String): Boolean {
        if (content.isBlank()) return false
        return YRC_LINE_HEADER_REGEX.containsMatchIn(content)
    }

    override fun parse(content: String): Lyrics {
        if (content.isBlank()) return Lyrics.EMPTY

        val mainLines = mutableListOf<LyricLine>()
        val transLines = mutableListOf<LyricLine>()

        // 检查是否有显式多音轨分隔符
        val translationSection = content.substringAfter(FUO_TRANSLATION_SEP, "").trim()
        val primaryContent = content.substringBefore(FUO_TRANSLATION_SEP)

        primaryContent.lineSequence().forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isBlank() || trimmed.startsWith('{') || METADATA_TAG_REGEX.matches(trimmed)) {
                return@forEach
            }

            val headerMatch = YRC_LINE_HEADER_REGEX.find(trimmed)
            if (headerMatch != null) {
                val startMs = headerMatch.groupValues[1].toLongOrNull() ?: return@forEach
                val durationMs = headerMatch.groupValues[2].toLongOrNull() ?: 0L
                val body = trimmed.substring(headerMatch.range.last + 1)

                val wordMatches = WORD_TIMESTAMP_REGEX.findAll(body).toList()
                val words = mutableListOf<LyricWord>()

                for (i in wordMatches.indices) {
                    val match = wordMatches[i]
                    val wStart = match.groupValues[1].toLongOrNull() ?: continue
                    val wDur = match.groupValues[2].toLongOrNull() ?: 0L
                    val textStart = match.range.last + 1
                    val textEnd = if (i + 1 < wordMatches.size) wordMatches[i + 1].range.first else body.length
                    val wordText = if (textStart <= textEnd) body.substring(textStart, textEnd) else ""
                    if (wordText.isNotEmpty()) {
                        words += LyricWord(
                            text = wordText,
                            startTimeMs = wStart,
                            durationMs = wDur,
                        )
                    }
                }

                val cleanText = body.replace(WORD_TIMESTAMP_REGEX, "").trim()
                if (LyricsCleaningUtils.isCleanLyricLine(cleanText)) {
                    val endMs = if (durationMs > 0L) {
                        startMs + durationMs
                    } else {
                        words.lastOrNull()?.endTimeMs ?: startMs
                    }
                    mainLines += LyricLine(
                        timeMs = startMs,
                        text = cleanText,
                        endTimeMs = endMs,
                        words = words,
                    )
                }
            } else {
                // 兼容混合出现的标准 LRC 格式行
                val lrcMatch = LRC_TIME_REGEX.find(trimmed)
                if (lrcMatch != null) {
                    val timeMs = parseLrcTimestamp(lrcMatch)
                    val text = trimmed.replace(LRC_TIME_REGEX, "").trim()
                    if (timeMs != null && LyricsCleaningUtils.isCleanLyricLine(text)) {
                        // 若与已有主行时间完全重合且主行已有内容，归入翻译候选
                        val exactMain = mainLines.find { it.timeMs == timeMs }
                        if (exactMain != null) {
                            transLines += LyricLine(timeMs = timeMs, text = text)
                        } else {
                            mainLines += LyricLine(timeMs = timeMs, text = text)
                        }
                    }
                }
            }
        }

        // 解析显式翻译段落（若有时）
        if (translationSection.isNotBlank()) {
            translationSection.lineSequence().forEach { rawLine ->
                val trimmed = rawLine.trim()
                val match = LRC_TIME_REGEX.find(trimmed)
                if (match != null) {
                    val timeMs = parseLrcTimestamp(match)
                    val text = trimmed.replace(LRC_TIME_REGEX, "").trim()
                    if (timeMs != null && LyricsCleaningUtils.isCleanLyricLine(text)) {
                        transLines += LyricLine(timeMs = timeMs, text = text)
                    }
                }
            }
        }

        val sortedMain = mainLines.sortedBy { it.startTimeMs }
        val sortedTrans = transLines.sortedBy { it.startTimeMs }

        if (sortedMain.isEmpty()) {
            return Lyrics.EMPTY
        }

        return Lyrics(
            mainTrack = LyricTrack(sortedMain),
            translationTrack = if (sortedTrans.isNotEmpty()) LyricTrack(sortedTrans) else null,
            metadata = LyricsMetadata(
                isWordSynced = sortedMain.any { it.hasWordTimings },
            ),
            source = LyricsSource.QQ_MUSIC,
        )
    }

    private fun parseLrcTimestamp(match: MatchResult): Long? {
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
        private val YRC_LINE_HEADER_REGEX = Regex("""^\[\s*(\d+)\s*,\s*(\d+)\s*\]""")
        private val WORD_TIMESTAMP_REGEX = Regex("""\(\s*(\d+)\s*,\s*(\d+)(?:\s*,\s*\d+)?\s*\)""")
        private val LRC_TIME_REGEX = Regex("""\[(\d{1,3}):(\d{1,2})(?:\.(\d{1,3}))?\]""")
        private val METADATA_TAG_REGEX = Regex("""^\[[a-zA-Z]+:.*\]""")
        private const val FUO_TRANSLATION_SEP = "__FUO_LYRIC_TRANSLATION__"
    }
}
