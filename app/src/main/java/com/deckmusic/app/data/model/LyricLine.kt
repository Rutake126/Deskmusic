package com.deckmusic.app.data.model

/**
 * 歌词单行数据模型
 *
 * @property timeMs 该行起始时间戳（毫秒），与 [startTimeMs] 保持一致
 * @property text 歌词行文本
 * @property endTimeMs 该行结束时间戳（毫秒），若未知可为 0L 或下一行起始时间
 * @property words 词级时间戳列表（若源歌词支持逐字/逐词）
 */
data class LyricLine(
    val timeMs: Long,
    val text: String,
    val endTimeMs: Long = 0L,
    val words: List<LyricWord> = emptyList(),
) {
    val startTimeMs: Long get() = timeMs
    val hasWordTimings: Boolean get() = words.isNotEmpty()
}
