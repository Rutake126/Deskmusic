package com.deckmusic.app.data.lyrics.parser

import com.deckmusic.app.data.model.Lyrics

/**
 * 歌词解析器接口
 */
interface LyricsParser {
    /**
     * 判断当前文本是否可由该解析器解析
     */
    fun canParse(content: String): Boolean

    /**
     * 解析歌词文本并构造统一模型 [Lyrics]
     */
    fun parse(content: String): Lyrics
}
