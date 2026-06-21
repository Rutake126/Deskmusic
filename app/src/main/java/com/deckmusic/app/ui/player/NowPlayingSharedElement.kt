package com.deckmusic.app.ui.player

data class NowPlayingSharedKey(
    val songId: Long,
    val type: NowPlayingElementType,
)

enum class NowPlayingElementType {
    Container,
    Cover,
    Title,
    Artist,
}
