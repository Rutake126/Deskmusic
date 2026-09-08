package com.deckmusic.app.data.model

/**
 * 逐字/逐词时间戳模型
 *
 * @property text 词文本（或汉字/音节）
 * @property startTimeMs 该词起始播放时刻（毫秒）
 * @property durationMs 该词发音持续时长（毫秒）
 */
data class LyricWord(
    val text: String,
    val startTimeMs: Long,
    val durationMs: Long,
) {
    val endTimeMs: Long get() = startTimeMs + durationMs
}
