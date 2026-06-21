package com.deckmusic.app.data.model

data class PlaybackSettings(
    val gaplessPlaybackEnabled: Boolean = true,
    val fadeDurationSeconds: Int = 0,
    val volume: Float = 1.0f,
    val playModeName: String = "LOOP",
    val duckOnTransientLoss: Boolean = false,
    val lastSongId: Long? = null,
    val lastPositionMs: Long = 0L,
)
