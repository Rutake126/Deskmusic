package com.deckmusic.app.data.cover.model

data class CoverSearchRequest(
    val title: String,
    val artist: String? = null,
    val album: String? = null,
    val durationMs: Long? = null,
    val embeddedCoverPath: String? = null,
)
