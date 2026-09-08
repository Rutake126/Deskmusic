package com.deckmusic.app.data.lyrics

import com.deckmusic.app.data.lyrics.parser.AutoLyricsParser
import com.deckmusic.app.data.model.LyricLine
import com.deckmusic.app.data.model.Lyrics

/**
 * 统一歌词解析入口对象，保持对旧调用的兼容，并委托给 [AutoLyricsParser]
 */
object LyricsParser {
    private val delegate = AutoLyricsParser.Default

    /**
     * 解析歌词为统一结构化 [Lyrics] 模型
     */
    fun parse(content: String): Lyrics = delegate.parse(content)

    /**
     * 兼容老方法：直接获取主歌词行列表
     */
    fun parseLyrics(content: String): List<LyricLine> = delegate.parse(content).lines

    /**
     * 判断是否具有同步时间戳
     */
    fun hasTimedLyrics(content: String): Boolean {
        if (content.isBlank()) return false
        return delegate.parse(content).isSynced
    }
}
