package com.deckmusic.app.playback.model

import com.deckmusic.app.data.model.Song
import com.deckmusic.app.ui.player.PlayMode

/**
 * UI 表现层专用播放状态 (PlaybackState)。
 * 轻量且纯粹，不包含底层复杂的时序或槽位控制，作为 UI 的唯一数据源。
 */
data class PlaybackState(
    val status: PlaybackStatus = PlaybackStatus.Idle,
    val currentSong: Song? = null,
    val queue: List<Song> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val volume: Float = 1.0f,
    val playMode: PlayMode = PlayMode.LOOP,
    val skippedSongsHint: String? = null,   // 短暂提示：“已自动为您跳过不可用曲目”
    val isRecovering: Boolean = false,       // 方便 UI 渲染柔和转圈加载态
    val errorMessage: String? = null,
)

/**
 * 监控与诊断状态 (PlaybackDiagnostics)。
 * 供排错、本地日志收集（AppLogCollector）与指标统计。
 */
data class PlaybackDiagnostics(
    val currentRequestId: Long = 0L,
    val currentGeneration: Long = 0L,
    val activeWindowSlots: List<String?> = emptyList(),
    val resolverStatus: String = "IDLE",
    val prefetchStatus: String = "IDLE",
    val consecutiveSkips: Int = 0,
    val lastDroppedIntent: String? = null,
    val lastControllerDisconnectMs: Long = 0L,
    val windowPolicy: WindowPolicy = WindowPolicy(),
    val intentProcessedCount: Long = 0L,
    val intentDroppedCount: Long = 0L,
    val recoverySuccessCount: Long = 0L,
    val recoverySkipCount: Long = 0L,
    val averageResolveLatencyMs: Long = 0L,
)
