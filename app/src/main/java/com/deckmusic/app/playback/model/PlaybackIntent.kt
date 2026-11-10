package com.deckmusic.app.playback.model

import com.deckmusic.app.data.model.Song
import com.deckmusic.app.ui.player.PlayMode

/**
 * 完整外部意图契约集 (PlaybackIntent)。
 * 涵盖 UI、外设按键、通知栏以及锁屏输入。
 */
sealed interface PlaybackIntent {
    data class PlayQueue(val queue: List<Song>, val startIndex: Int) : PlaybackIntent
    data class InitQueue(val queue: List<Song>, val startIndex: Int) : PlaybackIntent
    data class PlaySong(val song: Song) : PlaybackIntent
    data object TogglePlayPause : PlaybackIntent
    data object Play : PlaybackIntent
    data object Pause : PlaybackIntent
    data object Stop : PlaybackIntent
    data object Next : PlaybackIntent
    data object Previous : PlaybackIntent
    data class SeekTo(val positionMs: Long) : PlaybackIntent
    data class SetVolume(val volume: Float) : PlaybackIntent
    data class SetPlayMode(val mode: PlayMode) : PlaybackIntent
    data class AddToQueue(val song: Song, val playNext: Boolean = false) : PlaybackIntent
    data class RemoveFromQueue(val songId: Long) : PlaybackIntent
    data class ReorderQueue(val fromIndex: Int, val toIndex: Int) : PlaybackIntent
    data object ClearQueue : PlaybackIntent
    data object RetryFromError : PlaybackIntent // 熔断后用户主动重试
    data object DismissError : PlaybackIntent // 清除当前错误提示与熔断弹窗
    data class SetWindowPolicy(val policy: WindowPolicy) : PlaybackIntent
}
