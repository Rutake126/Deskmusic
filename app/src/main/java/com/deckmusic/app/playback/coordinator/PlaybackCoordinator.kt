package com.deckmusic.app.playback.coordinator

import com.deckmusic.app.playback.model.PlaybackDiagnostics
import com.deckmusic.app.playback.model.PlaybackIntent
import com.deckmusic.app.playback.model.PlaybackState
import kotlinx.coroutines.flow.StateFlow

/**
 * 播放协调者决策大脑接口 (PlaybackCoordinator)。
 *
 * 铁律约束：
 * 1. 禁止持有 ExoPlayer / MediaController 任何直接 API。
 * 2. 外部所有交互统一通过 [handleIntent] 发送意图。
 * 3. 作为 Single Writer 唯一合法维护 [state] 与 [diagnostics]。
 */
interface PlaybackCoordinator {
    val state: StateFlow<PlaybackState>
    val diagnostics: StateFlow<PlaybackDiagnostics>

    /**
     * 向 Single Writer 有界管道投递播放意图。
     */
    fun handleIntent(intent: PlaybackIntent)
}
