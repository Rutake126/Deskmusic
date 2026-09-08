package com.deckmusic.app.data.repository

import com.deckmusic.app.data.model.LyricLine
import com.deckmusic.app.data.model.LyricProvider
import com.deckmusic.app.data.model.LyricsApiSettings
import com.deckmusic.app.data.model.LyricsCandidate
import com.deckmusic.app.data.model.Song
import kotlinx.coroutines.flow.StateFlow

interface LyricsRepository {
    val apiSettings: StateFlow<LyricsApiSettings>

    suspend fun getCachedLyrics(song: Song): List<LyricLine>?

    suspend fun getLyrics(song: Song): com.deckmusic.app.data.model.Lyrics? =
        getCachedLyrics(song)?.let { com.deckmusic.app.data.model.Lyrics.fromLines(it) }


    suspend fun searchLyrics(song: Song): Result<List<LyricsCandidate>>

    suspend fun saveSelectedLyrics(song: Song, candidate: LyricsCandidate)

    suspend fun saveManualLyrics(song: Song, rawLyrics: String): Result<List<LyricLine>>

    suspend fun getLyricOffsetMs(song: Song): Long

    suspend fun setLyricOffsetMs(song: Song, offsetMs: Long)

    fun setProviderEnabled(provider: LyricProvider, enabled: Boolean)

    fun setCustomSourceEnabled(enabled: Boolean)

    fun setCustomSourceUrl(url: String)

    val customSources: StateFlow<List<com.deckmusic.app.data.model.CustomSource>>

    val activeCustomSource: StateFlow<com.deckmusic.app.data.model.CustomSource?>

    fun addOrUpdateCustomSource(source: com.deckmusic.app.data.model.CustomSource)

    fun deleteCustomSource(sourceId: String)

    fun setActiveCustomSource(sourceId: String)

    fun deleteChannel(sourceId: String, channelKey: String)

    fun addChannel(sourceId: String, channel: com.deckmusic.app.data.model.SourceChannel)

    fun toggleChannel(sourceId: String, channelKey: String, isEnabled: Boolean)

    suspend fun clearCache()
}
