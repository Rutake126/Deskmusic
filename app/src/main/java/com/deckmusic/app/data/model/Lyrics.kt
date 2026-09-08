package com.deckmusic.app.data.model

import kotlin.math.abs

/**
 * 歌词来源渠道枚举
 */
enum class LyricsSource {
    LOCAL_FILE,
    EMBEDDED,
    ROOM_CACHE,
    QQ_MUSIC,
    NETEASE,
    LRCLIB,
    CUSTOM_SOURCE,
    MANUAL_INPUT,
    UNKNOWN,
}

/**
 * 歌词元数据
 */
data class LyricsMetadata(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val by: String? = null,
    val offsetMs: Long = 0L,
    val isWordSynced: Boolean = false,
    val isTimed: Boolean = true,
)

/**
 * 歌词单轨道模型（用于主歌词轨、翻译轨、音译轨各自独立存储）
 */
data class LyricTrack(
    val lines: List<LyricLine> = emptyList(),
) {
    val isNotEmpty: Boolean get() = lines.isNotEmpty()
    val isEmpty: Boolean get() = lines.isEmpty()
}

/**
 * 统一多轨歌词根模型
 */
data class Lyrics(
    val mainTrack: LyricTrack = LyricTrack(),
    val translationTrack: LyricTrack? = null,
    val romanizationTrack: LyricTrack? = null,
    val metadata: LyricsMetadata = LyricsMetadata(),
    val source: LyricsSource = LyricsSource.UNKNOWN,
) {
    val isSynced: Boolean get() = metadata.isTimed && mainTrack.lines.any { it.timeMs > 0L }
    val isWordSynced: Boolean get() = metadata.isWordSynced || mainTrack.lines.any { it.hasWordTimings }
    val isEmpty: Boolean get() = mainTrack.isEmpty
    val isNotEmpty: Boolean get() = mainTrack.isNotEmpty


    /**
     * 兼容老代码提取全部主行列表
     */
    val lines: List<LyricLine> get() = mainTrack.lines

    /**
     * 将主轨道、翻译轨与音译轨基于时间戳进行对齐投影，输出供 UI 直接消费的对齐行列表
     */
    fun getAlignedLines(toleranceMs: Long = 500L): List<AlignedLyricLine> {
        val mainLines = mainTrack.lines
        if (mainLines.isEmpty()) return emptyList()

        val transLines = translationTrack?.lines.orEmpty()
        val romaLines = romanizationTrack?.lines.orEmpty()

        // 若无附加轨道，直接快速映射
        if (transLines.isEmpty() && romaLines.isEmpty()) {
            return mainLines.mapIndexed { index, line ->
                AlignedLyricLine(
                    index = index,
                    startTimeMs = line.startTimeMs,
                    endTimeMs = line.endTimeMs,
                    mainText = line.text,
                    words = line.words,
                    translation = null,
                    romanization = null,
                )
            }
        }

        return mainLines.mapIndexed { index, mainLine ->
            val transMatch = transLines.minByOrNull { abs(it.startTimeMs - mainLine.startTimeMs) }
                ?.takeIf { abs(it.startTimeMs - mainLine.startTimeMs) <= toleranceMs }
                ?.text

            val romaMatch = romaLines.minByOrNull { abs(it.startTimeMs - mainLine.startTimeMs) }
                ?.takeIf { abs(it.startTimeMs - mainLine.startTimeMs) <= toleranceMs }
                ?.text

            AlignedLyricLine(
                index = index,
                startTimeMs = mainLine.startTimeMs,
                endTimeMs = mainLine.endTimeMs,
                mainText = mainLine.text,
                words = mainLine.words,
                translation = transMatch,
                romanization = romaMatch,
            )
        }
    }

    companion object {
        val EMPTY = Lyrics()

        /**
         * 便捷从普通行列表构造仅含主轨道的 Lyrics
         */
        fun fromLines(
            lines: List<LyricLine>,
            source: LyricsSource = LyricsSource.UNKNOWN,
            isWordSynced: Boolean = lines.any { it.hasWordTimings },
        ): Lyrics = Lyrics(
            mainTrack = LyricTrack(lines),
            metadata = LyricsMetadata(isWordSynced = isWordSynced),
            source = source,
        )
    }
}

/**
 * 供 UI 渲染层直接消费的对齐歌词行
 */
data class AlignedLyricLine(
    val index: Int,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val mainText: String,
    val words: List<LyricWord> = emptyList(),
    val translation: String? = null,
    val romanization: String? = null,
) {
    val hasWords: Boolean get() = words.isNotEmpty()
}
