package com.deckmusic.app.data.cover.model

data class CoverResult(
    val source: CoverSource,
    val sourceId: String? = null,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val durationMs: Long? = null,
    val coverUrl: String,
    val width: Int? = null,
    val height: Int? = null,
    val score: Int = 0,
)
