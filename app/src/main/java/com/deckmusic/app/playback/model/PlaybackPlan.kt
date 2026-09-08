package com.deckmusic.app.playback.model

import com.deckmusic.app.data.model.Song

/**
 * 双重时序防线标识模型。
 */
data class PlaybackRequest(
    val requestId: Long,      // 单调递增：每次切歌/重试赋予独立唯一流水号
    val generation: Long,     // 单调递增：每次用户重置队列或全局换歌递增世代锁
    val targetSongId: Long,   // 目标曲目 ID
    val timestampMs: Long = System.currentTimeMillis(),
)

/**
 * 滑动物理窗口策略可配置模型。
 */
data class WindowPolicy(
    val windowSize: Int = 2,             // 物理窗口容量 (默认 2，最大 3)
    val prefetchAhead: Int = 1,          // 提前解析直链数 (默认 1)
    val localAggressive: Boolean = true, // 本地文件无过期风险，允许更激进预装填
    val lowDataMode: Boolean = false,    // 省流模式：关闭预取，窗口缩小为 1
)

/**
 * 物理执行调度契约模型：由 PlaybackCoordinator 计算生成，派发给 PlaybackEngine 装配。
 */
data class PlaybackPlan(
    val request: PlaybackRequest,
    val currentSong: Song,
    val nextSong: Song? = null,
    val previousSong: Song? = null,
    val policy: WindowPolicy = WindowPolicy(),
)
