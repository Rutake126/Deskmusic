package com.deckmusic.app.playback.model

import com.deckmusic.app.data.model.Song

/**
 * 完整底层物理事件契约集 (PlaybackEvent)。
 * 由 PlaybackEngine 产生并串行汇入 PlaybackCoordinator 处理。
 */
sealed interface PlaybackEvent {
    data class StatusChanged(val status: PlaybackStatus) : PlaybackEvent
    data class IsPlayingChanged(val isPlaying: Boolean) : PlaybackEvent
    data class TrackTransitioned(val mediaId: String?) : PlaybackEvent
    data class PhysicalDurationDiscovered(val durationMs: Long) : PlaybackEvent
    data class PhysicalPositionUpdated(val positionMs: Long, val bufferedPositionMs: Long) : PlaybackEvent
    data class StreamReady(val request: PlaybackRequest, val song: Song) : PlaybackEvent
    data class ResolveFailure(
        val request: PlaybackRequest,
        val song: Song,
        val cause: ResolveFailureCause,
    ) : PlaybackEvent
    data class RecoveryActionTaken(val action: RecoveryAction, val song: Song) : PlaybackEvent
    data class CircuitBroken(val consecutiveFailures: Int) : PlaybackEvent
    data class ControllerReconnected(val wasDisconnectedMs: Long) : PlaybackEvent
    data class FatalPlayerError(val errorCode: Int, val message: String) : PlaybackEvent
}
