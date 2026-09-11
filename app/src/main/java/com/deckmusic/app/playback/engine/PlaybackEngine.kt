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

    /**
     * Gapless 自然 TrackTransition 同步通知。
     *
     * 语义：ExoPlayer 已通过滑动窗口自然从上一首 transition 到下一首，
     * [PlaybackCoordinatorImpl] 已接受并递增了 [PlaybackCoordinatorImpl.currentGeneration]。
     * Engine 必须立即将其内部 [activeRequest] 同步为 [newGeneration] / [newRequestId]，
     * 确保后续 [PlaybackEvent.PhysicalPositionUpdated] 携带的 generation 与
     * Coordinator 的 currentGeneration 严格一致，使 position 更新不再被丢弃。
     *
     * 严禁在主动切歌路径（[executePlan]）中调用此方法；
     * 仅供 Coordinator 处理 [PlaybackEvent.TrackTransitioned] 后使用。
     *
     * @param newGeneration 已递增后的 Coordinator currentGeneration
     * @param newRequestId  已递增后的 Coordinator currentRequestId
     * @param newSongId     新当前歌曲的业务 ID
     */
    suspend fun syncGaplessTransition(newGeneration: Long, newRequestId: Long, newSongId: Long)
}
