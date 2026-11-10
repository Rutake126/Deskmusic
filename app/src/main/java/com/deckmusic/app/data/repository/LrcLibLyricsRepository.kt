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
import com.deckmusic.app.data.lyrics.LyricsMatchScorer
import com.deckmusic.app.data.model.Lyrics
import com.deckmusic.app.di.IoDispatcher
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull



class LrcLibLyricsRepository @Inject constructor(
    @IoDispatcher private val dispatcher: CoroutineDispatcher,
    private val lyricsCacheDao: LyricsCacheDao,
    private val preferences: DataStore<Preferences>,
    private val dataSources: Set<@JvmSuppressWildcards LyricsDataSource>,
    private val onlineProviderManager: dagger.Lazy<com.deckmusic.app.data.source.provider.OnlineProviderManager>,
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

    override suspend fun getLyrics(song: Song): Lyrics? = withContext(dispatcher) {
        // 1. 本地歌曲优先查找同目录同名 .lrc 文件
        val sourcePath = song.sourcePath.trim()
        if (sourcePath.isNotBlank() && !sourcePath.startsWith("online://") && !sourcePath.startsWith("content://") && !sourcePath.startsWith("http")) {
            val localLrcContent = readLocalLrcFile(sourcePath)
            if (!localLrcContent.isNullOrBlank()) {
                val parsed = LyricsParser.parse(localLrcContent)
                if (parsed.isNotEmpty) {
                    saveRawLyrics(song, localLrcContent)
                    return@withContext parsed.copy(source = com.deckmusic.app.data.model.LyricsSource.LOCAL_FILE)
                }
            }
        }

        // 2. 本地 Room 数据库缓存
        val cachedRaw = lyricsCacheDao.getRawLyrics(cacheKey(song))
        if (!cachedRaw.isNullOrBlank()) {
            if (!com.deckmusic.app.data.lyrics.parser.LyricsCleaningUtils.isMeaningfulLyrics(cachedRaw)) {
                lyricsCacheDao.delete(cacheKey(song))
            } else {
                val parsed = LyricsParser.parse(cachedRaw)
                if (parsed.isNotEmpty) {
                    return@withContext parsed.copy(source = com.deckmusic.app.data.model.LyricsSource.ROOM_CACHE)
                }
            }
        }

        // 3. 针对在线音源（online://qq/ 或 online://netease/），未缓存时自动拉取原生歌词
        var nativeLyrics: Lyrics? = null
        if (sourcePath.startsWith("online://")) {
            val rawLyrics = runCatching {
                onlineProviderManager.get().fetchLyrics(sourcePath)
            }.getOrNull()

            if (!rawLyrics.isNullOrBlank() && com.deckmusic.app.data.lyrics.parser.LyricsCleaningUtils.isMeaningfulLyrics(rawLyrics)) {
                val parsed = LyricsParser.parse(rawLyrics)
                if (parsed.isNotEmpty) {
                    if (parsed.isSynced) {
                        saveRawLyrics(song, rawLyrics)
                        return@withContext parsed
                    } else {
                        nativeLyrics = parsed
                    }
                }
            }
        }

        // 4. 原生音源无歌词或仅为纯文本时，自动跨源检索同步歌词（如网易云/LRCLIB等）
        val onlineSearchSynced = runCatching {
            val candidatesResult = searchLyrics(song).getOrNull().orEmpty()
            val bestCandidate = candidatesResult.firstOrNull { it.isSynced && it.lines.isNotEmpty() }
            if (bestCandidate != null) {
                saveRawLyrics(song, bestCandidate.rawLyrics)
                val parsed = LyricsParser.parse(bestCandidate.rawLyrics)
                if (parsed.isNotEmpty) {
                    parsed.copy(source = com.deckmusic.app.data.model.LyricsSource.CUSTOM_SOURCE)
                } else null
            } else null
        }.getOrNull()

        if (onlineSearchSynced != null && onlineSearchSynced.isNotEmpty) {
            return@withContext onlineSearchSynced
        }

        if (nativeLyrics != null && nativeLyrics.isNotEmpty) {
            saveRawLyrics(song, nativeLyrics.lines.joinToString("\n") { it.text })
            return@withContext nativeLyrics
        }

        null
    }

    override suspend fun getCachedLyrics(song: Song): List<LyricLine>? = withContext(dispatcher) {
        getLyrics(song)?.lines
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    override suspend fun searchLyrics(song: Song): Result<List<LyricsCandidate>> = withContext(dispatcher) {
        runCatching {
            val settings = apiSettings.value
            val enabledSources = orderedDataSources.filter { settings.isEnabled(it.provider) }
            if (enabledSources.isEmpty()) return@runCatching emptyList()

            val candidates = mutableListOf<LyricsCandidate>()

            // 并发请求启用的源，设置超时与提前终止机制
            coroutineScope {
                val deferreds = enabledSources.map { source ->
                    async {
                        val list = mutableListOf<LyricsCandidate>()
                        list.addSourceResults(source, song)
                        list.toList()
                    }
                }

                // 最多等待 2.5 秒
                val results = withTimeoutOrNull(2_500L) {
                    deferreds.map { it.await() }
                } ?: deferreds.map { if (it.isCompleted) it.getCompleted() else emptyList<LyricsCandidate>() }

                results.forEach { candidates.addAll(it) }
            }


            // 对候选去重并依据匹配得分降序排列
            candidates
                .filter { com.deckmusic.app.data.lyrics.parser.LyricsCleaningUtils.isMeaningfulLyrics(it.rawLyrics) && it.lines.isNotEmpty() }
                .distinctBy { "${it.provider}_${it.title}_${it.artist}_${it.rawLyrics.hashCode()}" }
                .sortedByDescending { candidate ->
                    var score = LyricsMatchScorer.score(
                        song = song,
                        candidateTitle = candidate.title,
                        candidateArtist = candidate.artist,
                        candidateAlbum = candidate.album,
                        candidateDurationMs = candidate.durationMs,
                    )
                    // 逐字歌词高权重加分
                    if (candidate.isWordSynced || candidate.lines.any { it.hasWordTimings }) {
                        score += 25
                    }
                    if (candidate.isSynced) {
                        score += 10
                    }
                    score
                }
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

    override suspend fun clearCache() = withContext(dispatcher) {
        lyricsCacheDao.clearAll()
    }

    private suspend fun loadApiSettings(): LyricsApiSettings {
        val prefs = preferences.data.first()
        return LyricsApiSettings(
            lrclibEnabled = prefs[KEY_LRCLIB_ENABLED] ?: true,
            neteaseNativeEnabled = prefs[KEY_NETEASE_NATIVE_ENABLED] ?: true,
            qqNativeEnabled = prefs[KEY_QQ_NATIVE_ENABLED] ?: true,
        )
    }

    private fun readLocalLrcFile(audioPath: String): String? = runCatching {
        val audioFile = File(audioPath)
        if (!audioFile.exists()) return@runCatching null
        val parent = audioFile.parentFile ?: return@runCatching null
        val baseName = audioFile.nameWithoutExtension

        // 1. 同名 .lrc
        val direct = File(parent, "$baseName.lrc")
        if (direct.exists() && direct.isFile) {
            return@runCatching direct.readText(Charsets.UTF_8).takeIf { it.isNotBlank() }
        }

        // 2. 大小写不敏感匹配
        val caseInsensitive = parent.listFiles { file ->
            file.isFile && file.name.equals("$baseName.lrc", ignoreCase = true)
        }?.firstOrNull()
        if (caseInsensitive != null) {
            return@runCatching caseInsensitive.readText(Charsets.UTF_8).takeIf { it.isNotBlank() }
        }

        null
    }.getOrNull()

    private fun cacheKey(song: Song): String {
        val cleanPath = song.sourcePath.trim()
        if (cleanPath.startsWith("online://")) {
            val normalized = cleanPath.removePrefix("online://")
                .substringBefore("?")
                .replace('/', '_')
            return "lyrics_online_$normalized"
        }
        if (cleanPath.isNotBlank() && !cleanPath.startsWith("content://") && !cleanPath.startsWith("http")) {
            return "lyrics_file_${cleanPath.hashCode()}"
        }
        val t = song.title.trim().lowercase().filter { it.isLetterOrDigit() }
        val a = song.artist.trim().lowercase().filter { it.isLetterOrDigit() }
        val dur = song.durationMs / 1_000L
        return "lyrics_meta_${t}_${a}_$dur"
    }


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
