package com.deckmusic.app.data.lyrics.sync

import android.os.SystemClock
import com.deckmusic.app.data.model.AlignedLyricLine
import com.deckmusic.app.data.model.LyricLine
import com.deckmusic.app.data.model.LyricWord

/**
 * 歌词精准同步与二分查找引擎
 */
object LyricsSyncEngine {

    /**
     * O(log N) 二分查找当前播放位置对应的歌词行索引
     *
     * @param lines 已按 startTimeMs 升序排列的歌词行
     * @param positionMs 当前播放时间戳（含 offset）
     * @return 匹配的行索引；空列表返回 -1
     */
    fun findCurrentLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        if (positionMs < lines.first().startTimeMs) return 0
        if (positionMs >= lines.last().startTimeMs) return lines.size - 1

        var low = 0
        var high = lines.size - 1
        var result = 0

        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].startTimeMs <= positionMs) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }

    /**
     * O(log N) 二分查找对齐歌词行列表当前索引
     */
    fun findCurrentAlignedLineIndex(lines: List<AlignedLyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        if (positionMs < lines.first().startTimeMs) return 0
        if (positionMs >= lines.last().startTimeMs) return lines.size - 1

        var low = 0
        var high = lines.size - 1
        var result = 0

        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].startTimeMs <= positionMs) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }

    /**
     * 查找当前正在唱的词索引及发音进度
     *
     * @return Pair(当前词索引, 当前词进度 [0f, 1f])；若未唱到该行任何词则返回 null
     */
    fun findCurrentWordProgress(words: List<LyricWord>, positionMs: Long): Pair<Int, Float>? {
        if (words.isEmpty()) return null
        if (positionMs < words.first().startTimeMs) return Pair(0, 0f)
        if (positionMs >= words.last().endTimeMs) return Pair(words.size - 1, 1f)

        for (i in words.indices) {
            val word = words[i]
            if (positionMs in word.startTimeMs until word.endTimeMs) {
                val dur = word.durationMs.coerceAtLeast(1L)
                val progress = ((positionMs - word.startTimeMs).toFloat() / dur).coerceIn(0f, 1f)
                return Pair(i, progress)
            }
            if (i + 1 < words.size && positionMs in word.endTimeMs until words[i + 1].startTimeMs) {
                // 词间微小停顿，前一个词已唱完
                return Pair(i, 1f)
            }
        }
        return Pair(words.size - 1, 1f)
    }

    /**
     * 根据播放器锚点与系统时钟计算平滑时间戳，无需依赖主播放器高频广播
     */
    fun computeSmoothPosition(
        anchorPositionMs: Long,
        anchorTimestampRealtime: Long,
        isPlaying: Boolean,
        offsetMs: Long = 0L,
    ): Long {
        val elapsed = if (isPlaying && anchorTimestampRealtime > 0L) {
            (SystemClock.elapsedRealtime() - anchorTimestampRealtime).coerceAtLeast(0L)
        } else 0L
        return (anchorPositionMs + elapsed + offsetMs).coerceAtLeast(0L)
    }
}
