package com.deckmusic.app.ui.player

import com.deckmusic.app.data.model.LyricLine
import com.deckmusic.app.data.model.LyricsCandidate
import com.deckmusic.app.data.model.Song

/** 播放模式枚举（Req 8.19）。由 [PlayerViewModel.cyclePlayMode] 同步到 Media3 队列行为。 */
enum class PlayMode { LOOP, SINGLE, SHUFFLE }

/**
 * 视觉化样式枚举（Req 8.7、8.8）。本里程碑仅高亮选中标签，不渲染实际音频可视化。
 */
enum class VisualizerStyle { SPECTRUM, WAVEFORM, APERTURE }

sealed interface LyricsUiState {
    data object Idle : LyricsUiState
    data object Empty : LyricsUiState
    data object Loading : LyricsUiState
    data class Loaded(
        val lyrics: com.deckmusic.app.data.model.Lyrics,
    ) : LyricsUiState {
        val lines: List<LyricLine> get() = lyrics.lines
        constructor(lines: List<LyricLine>) : this(com.deckmusic.app.data.model.Lyrics.fromLines(lines))
    }
    data class Error(val message: String) : LyricsUiState
}


/**
 * 全屏播放器与迷你播放器共用的 UI 状态（Req 13.4）。
 *
 * 不可变 data class —— 所有变更通过 [PlayerViewModel] 内部的 `MutableStateFlow` 重新发布
 * 新实例（Req 13.6）。UI 永不直接修改字段。
 *
 * 字段：
 * - [currentSong]：当前曲目；尚未加载时为 null（Req 7.3 触发"未在播放"占位文案）。
 * - [isPlaying]：ExoPlayer 是否正在播放（由 `Player.Listener.onIsPlayingChanged` 同步，Req 9.7）。
 * - [progressMs]：当前播放位置（毫秒），由 1000ms 周期协程在播放中刷新（Req 8.13）。
 * - [durationMs]：当前曲目时长（毫秒），用于进度条与时间格式化（Req 8.12）。
 * - [volume]：音量 [0.0, 1.0]，与 ExoPlayer 的 `player.volume` 同步（Req 8.21、8.22）。
 * - [playMode]：播放模式占位，初始 [PlayMode.LOOP]。
 * - [isFullPlayerExpanded]：全屏抽屉是否展开（Req 7.9 与 MiniPlayer 互斥；Req 8.1、8.23）。
 * - [visualizerStyle]：视觉化样式标签选中项，初始 [VisualizerStyle.SPECTRUM]。
 * - [isFavorite]：当前曲目的收藏状态（Req 8.2 顶栏右侧切换）。会话内存，不持久化。
 */
data class PlayerUiState(
    val currentSong: Song? = null,
    val queue: List<Song> = emptyList(),
    val isPlaying: Boolean = false,
    val progressMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Float = 1.0f,
    val playMode: PlayMode = PlayMode.LOOP,
    val isFullPlayerExpanded: Boolean = false,
    val visualizerStyle: VisualizerStyle = VisualizerStyle.SPECTRUM,
    val isFavorite: Boolean = false,
    val lyrics: LyricsUiState = LyricsUiState.Idle,
    val lyricOffsetMs: Long = 0L,
    val lyricCandidates: List<LyricsCandidate> = emptyList(),
    val showLyricCandidateSheet: Boolean = false,
    val queueSheetRequest: Long = 0L,
    val playbackErrorMessage: String? = null,
    val isSleepTimerActive: Boolean = false,
    val sourceStatuses: Map<Long, com.deckmusic.app.data.playback.SourceStatus> = emptyMap(),
)
