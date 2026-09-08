package com.deckmusic.app.playback.engine

import com.deckmusic.app.playback.model.PlaybackEvent
import com.deckmusic.app.playback.model.PlaybackPlan
import kotlinx.coroutines.flow.Flow

/**
 * 物理执行底座接口 (PlaybackEngine)。
 *
 * 铁律约束：
 * 1. 禁止持有业务队列、禁止感知 Shuffle/Repeat 逻辑。
 * 2. 纯粹接收 [PlaybackPlan]，操作底层硬件/MediaController，上报 [PlaybackEvent]。
 */
interface PlaybackEngine {
    val events: Flow<PlaybackEvent>

    suspend fun executePlan(plan: PlaybackPlan)
    suspend fun play()
    suspend fun pause()
    suspend fun seekTo(positionMs: Long)
    suspend fun stop()
    suspend fun setVolume(volume: Float)
    suspend fun retryCurrentSource(plan: PlaybackPlan)
}
