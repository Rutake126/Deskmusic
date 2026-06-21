package com.deckmusic.app.data.repository

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import com.deckmusic.app.data.local.LyricsCacheDao
import com.deckmusic.app.data.local.LyricsCacheEntity
import com.deckmusic.app.data.lyrics.LyricsDataSource
import com.deckmusic.app.data.lyrics.LyricsParser
import com.deckmusic.app.data.model.LyricLine
import com.deckmusic.app.data.model.LyricProvider
import com.deckmusic.app.data.model.LyricsApiSettings
import com.deckmusic.app.data.model.LyricsCandidate
import com.deckmusic.app.data.model.Song
import com.deckmusic.app.di.IoDispatcher
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LrcLibLyricsRepository @Inject constructor(
    @IoDispatcher private val dispatcher: CoroutineDispatcher,
    private val lyricsCacheDao: LyricsCacheDao,
    private val preferences: DataStore<Preferences>,
    private val dataSources: Set<@JvmSuppressWildcards LyricsDataSource>,
) : LyricsRepository {

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val orderedDataSources = dataSources.sortedBy { SEARCH_ORDER.indexOf(it.provider) }
    private val _apiSettings = MutableStateFlow(LyricsApiSettings())
    override val apiSettings: StateFlow<LyricsApiSettings> = _apiSettings.asStateFlow()

    init {
        scope.launch {
            _apiSettings.value = loadApiSettings()
        }
    }

    override suspend fun getCachedLyrics(song: Song): List<LyricLine>? = withContext(dispatcher) {
        lyricsCacheDao.getRawLyrics(cacheKey(song))
            ?.let(LyricsParser::parseLyrics)
            ?.takeIf { it.isNotEmpty() }
    }

    override suspend fun searchLyrics(song: Song): Result<List<LyricsCandidate>> = withContext(dispatcher) {
        runCatching {
            val settings = apiSettings.value
            buildList {
                orderedDataSources
                    .filter { settings.isEnabled(it.provider) }
                    .forEach { source ->
                        if (isNotEmpty()) return@forEach
                        addSourceResults(source, song)
                    }
            }.distinctBy { "${it.provider}_${it.title}_${it.artist}_${it.rawLyrics.hashCode()}" }
        }.onFailure { e ->
            Log.w(TAG, "Lyrics search failed: ${e::class.simpleName} ${e.message}")
        }
    }

    override suspend fun saveSelectedLyrics(song: Song, candidate: LyricsCandidate) = withContext(dispatcher) {
        saveRawLyrics(song, candidate.rawLyrics)
    }

    override suspend fun saveManualLyrics(song: Song, rawLyrics: String): Result<List<LyricLine>> = withContext(dispatcher) {
        runCatching {
            val normalized = rawLyrics.trim()
            require(normalized.isNotBlank()) { "Lyrics content is empty" }
            val lines = LyricsParser.parseLyrics(normalized)
            require(lines.isNotEmpty()) { "Lyrics content is empty" }
            saveRawLyrics(song, normalized)
            lines
        }
    }

    override suspend fun getLyricOffsetMs(song: Song): Long = withContext(dispatcher) {
        lyricsCacheDao.getOffsetMs(cacheKey(song)) ?: 0L
    }

    override suspend fun setLyricOffsetMs(song: Song, offsetMs: Long) {
        withContext(dispatcher) {
            val key = cacheKey(song)
            val updated = lyricsCacheDao.updateOffset(
                songKey = key,
                offsetMs = offsetMs,
                updatedAt = System.currentTimeMillis(),
            )
            if (updated == 0) {
                lyricsCacheDao.upsert(
                    LyricsCacheEntity(
                        songKey = key,
                        rawLyrics = "",
                        updatedAt = System.currentTimeMillis(),
                        offsetMs = offsetMs,
                    ),
                )
            }
        }
    }

    override fun setProviderEnabled(provider: LyricProvider, enabled: Boolean) {
        val updated = when (provider) {
            LyricProvider.LRCLIB -> _apiSettings.value.copy(lrclibEnabled = enabled)
            LyricProvider.NETEASE_NATIVE -> _apiSettings.value.copy(neteaseNativeEnabled = enabled)
            LyricProvider.QQ_NATIVE -> _apiSettings.value.copy(qqNativeEnabled = enabled)
        }
        _apiSettings.value = updated
        scope.launch {
            preferences.edit { prefs ->
                prefs[KEY_LRCLIB_ENABLED] = updated.lrclibEnabled
                prefs[KEY_NETEASE_NATIVE_ENABLED] = updated.neteaseNativeEnabled
                prefs[KEY_QQ_NATIVE_ENABLED] = updated.qqNativeEnabled
            }
        }
    }

    private fun MutableList<LyricsCandidate>.addSourceResults(
        source: LyricsDataSource,
        song: Song,
    ) {
        runCatching { source.search(song) }
            .onSuccess { addAll(it) }
            .onFailure { e ->
                Log.w(
                    TAG,
                    "${source.provider} lyrics source skipped: ${e::class.simpleName} ${e.message}",
                )
            }
    }

    private suspend fun saveRawLyrics(song: Song, rawLyrics: String) {
        lyricsCacheDao.upsert(
            LyricsCacheEntity(
                songKey = cacheKey(song),
                rawLyrics = rawLyrics,
                updatedAt = System.currentTimeMillis(),
                offsetMs = lyricsCacheDao.getOffsetMs(cacheKey(song)) ?: 0L,
            ),
        )
    }

    private suspend fun loadApiSettings(): LyricsApiSettings {
        val prefs = preferences.data.first()
        return LyricsApiSettings(
            lrclibEnabled = prefs[KEY_LRCLIB_ENABLED] ?: true,
            neteaseNativeEnabled = prefs[KEY_NETEASE_NATIVE_ENABLED] ?: true,
            qqNativeEnabled = prefs[KEY_QQ_NATIVE_ENABLED] ?: true,
        )
    }

    private fun cacheKey(song: Song): String =
        "lyrics_${song.title.trim().lowercase()}_${song.artist.trim().lowercase()}"

    private companion object {
        const val TAG = "LrcLibLyricsRepository"
        val SEARCH_ORDER = listOf(
            LyricProvider.LRCLIB,
            LyricProvider.NETEASE_NATIVE,
            LyricProvider.QQ_NATIVE,
        )
        val KEY_LRCLIB_ENABLED = booleanPreferencesKey("lyrics_api_lrclib_enabled")
        val KEY_NETEASE_NATIVE_ENABLED = booleanPreferencesKey("lyrics_api_netease_native_enabled")
        val KEY_QQ_NATIVE_ENABLED = booleanPreferencesKey("lyrics_api_qq_native_enabled")
    }
}
