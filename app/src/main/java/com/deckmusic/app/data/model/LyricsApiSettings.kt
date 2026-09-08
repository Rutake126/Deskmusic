package com.deckmusic.app.data.model

enum class LyricProvider {
    LRCLIB,
    NETEASE_NATIVE,
    QQ_NATIVE,
}

data class LyricsApiSettings(
    val lrclibEnabled: Boolean = true,
    val neteaseNativeEnabled: Boolean = true,
    val qqNativeEnabled: Boolean = true,
    val customSourceEnabled: Boolean = true,
    val customSourceUrl: String = "https://dogpan.com/f/KOyDi4/%E8%A3%A4%E4%BD%ACSVIP%E9%9F%B3%E6%BA%90.js",
) {
    fun isEnabled(provider: LyricProvider): Boolean = when (provider) {
        LyricProvider.LRCLIB -> lrclibEnabled
        LyricProvider.NETEASE_NATIVE -> neteaseNativeEnabled
        LyricProvider.QQ_NATIVE -> qqNativeEnabled
    }
}

data class LyricsCandidate(
    val id: String,
    val provider: LyricProvider,
    val title: String,
    val artist: String,
    val album: String?,
    val durationMs: Long?,
    val isSynced: Boolean,
    val rawLyrics: String,
    val lines: List<LyricLine>,
    val lyrics: Lyrics? = null,
    val isWordSynced: Boolean = false,
    val hasTranslation: Boolean = false,
)

