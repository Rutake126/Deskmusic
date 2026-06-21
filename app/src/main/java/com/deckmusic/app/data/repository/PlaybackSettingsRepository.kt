package com.deckmusic.app.data.repository

import com.deckmusic.app.data.model.PlaybackSettings
import kotlinx.coroutines.flow.StateFlow

interface PlaybackSettingsRepository {
    val settings: StateFlow<PlaybackSettings>

    suspend fun setGaplessPlaybackEnabled(enabled: Boolean)

    suspend fun setFadeDurationSeconds(seconds: Int)

    suspend fun setVolume(volume: Float)

    suspend fun setPlayModeName(name: String)

    suspend fun setDuckOnTransientLoss(enabled: Boolean)

    suspend fun setLastPlaybackState(songId: Long, positionMs: Long)
}
