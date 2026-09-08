package com.deckmusic.app.data.lyrics.parser

import com.deckmusic.app.data.model.Lyrics

/**
 * 自动歌词解析器：根据歌词内容特征自动识别并选用对应解析器
 */
class AutoLyricsParser(
    private val parsers: List<LyricsParser> = listOf(
        QrcYrcParser(),
        LrcParser(),
    ),
) : LyricsParser {

    override fun canParse(content: String): Boolean =
        LyricsCleaningUtils.isValidLyricPayload(content) && parsers.any { it.canParse(content) }

    override fun parse(content: String): Lyrics {
        if (!LyricsCleaningUtils.isValidLyricPayload(content)) return Lyrics.EMPTY
        val target = parsers.firstOrNull { it.canParse(content) } ?: parsers.last()
        return target.parse(content)
    }

    companion object {
        val Default = AutoLyricsParser()
    }
}
