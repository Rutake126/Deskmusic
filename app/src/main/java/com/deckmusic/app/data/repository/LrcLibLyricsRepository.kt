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

    private val _customSources = MutableStateFlow<List<com.deckmusic.app.data.model.CustomSource>>(listOf(com.deckmusic.app.data.model.CustomSource.createDefault()))
    override val customSources: StateFlow<List<com.deckmusic.app.data.model.CustomSource>> = _customSources.asStateFlow()

    private val _activeCustomSource = MutableStateFlow<com.deckmusic.app.data.model.CustomSource?>(com.deckmusic.app.data.model.CustomSource.createDefault())
    override val activeCustomSource: StateFlow<com.deckmusic.app.data.model.CustomSource?> = _activeCustomSource.asStateFlow()

    init {
        scope.launch {
            _apiSettings.value = loadApiSettings()
            loadCustomSources()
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

    override fun setCustomSourceEnabled(enabled: Boolean) {
        val updated = _apiSettings.value.copy(customSourceEnabled = enabled)
        _apiSettings.value = updated
        scope.launch {
            preferences.edit { prefs ->
                prefs[KEY_CUSTOM_SOURCE_ENABLED] = updated.customSourceEnabled
            }
        }
    }

    override fun setCustomSourceUrl(url: String) {
        val updated = _apiSettings.value.copy(customSourceUrl = url)
        _apiSettings.value = updated
        scope.launch {
            preferences.edit { prefs ->
                prefs[KEY_CUSTOM_SOURCE_URL] = updated.customSourceUrl
            }
        }
    }

    override fun addOrUpdateCustomSource(source: com.deckmusic.app.data.model.CustomSource) {
        val current = _customSources.value.toMutableList()
        val index = current.indexOfFirst { it.id == source.id || (it.url.isNotBlank() && it.url == source.url) }
        val updatedSource = source.copy(isActive = true)
        
        // 将其他音源置为非激活
        val updatedList = current.map { it.copy(isActive = false) }.toMutableList()
        if (index >= 0) {
            updatedList[index] = updatedSource
        } else {
            updatedList.add(0, updatedSource)
        }
        
        _customSources.value = updatedList
        _activeCustomSource.value = updatedSource
        setCustomSourceUrl(source.url)
        saveCustomSources(updatedList)
    }

    override fun deleteCustomSource(sourceId: String) {
        val current = _customSources.value.toMutableList()
        current.removeAll { it.id == sourceId }
        if (current.isEmpty()) {
            val defaultSource = com.deckmusic.app.data.model.CustomSource.createDefault()
            current.add(defaultSource)
        }
        val active = current.find { it.isActive } ?: current.first().copy(isActive = true).also {
            current[0] = it
        }
        _customSources.value = current
        _activeCustomSource.value = active
        setCustomSourceUrl(active.url)
        saveCustomSources(current)
    }

    override fun setActiveCustomSource(sourceId: String) {
        val current = _customSources.value.map {
            it.copy(isActive = it.id == sourceId)
        }
        val active = current.find { it.isActive } ?: current.firstOrNull()
        _customSources.value = current
        _activeCustomSource.value = active
        if (active != null) {
            setCustomSourceUrl(active.url)
        }
        saveCustomSources(current)
    }

    override fun deleteChannel(sourceId: String, channelKey: String) {
        val current = _customSources.value.toMutableList()
        val index = current.indexOfFirst { it.id == sourceId }
        if (index >= 0) {
            val source = current[index]
            val updatedChannels = source.channels.filterNot { it.key == channelKey }
            val updatedSource = source.copy(channels = updatedChannels)
            current[index] = updatedSource
            _customSources.value = current
            if (updatedSource.isActive) {
                _activeCustomSource.value = updatedSource
            }
            saveCustomSources(current)
        }
    }

    override fun addChannel(sourceId: String, channel: com.deckmusic.app.data.model.SourceChannel) {
        val current = _customSources.value.toMutableList()
        val index = current.indexOfFirst { it.id == sourceId }
        if (index >= 0) {
            val source = current[index]
            val existing = source.channels.toMutableList()
            existing.removeAll { it.key == channel.key }
            existing.add(channel)
            val updatedSource = source.copy(channels = existing)
            current[index] = updatedSource
            _customSources.value = current
            if (updatedSource.isActive) {
                _activeCustomSource.value = updatedSource
            }
            saveCustomSources(current)
        }
    }

    override fun toggleChannel(sourceId: String, channelKey: String, isEnabled: Boolean) {
        val current = _customSources.value.toMutableList()
        val index = current.indexOfFirst { it.id == sourceId }
        if (index >= 0) {
            val source = current[index]
            val updatedChannels = source.channels.map {
                if (it.key == channelKey) it.copy(isEnabled = isEnabled) else it
            }
            val updatedSource = source.copy(channels = updatedChannels)
            current[index] = updatedSource
            _customSources.value = current
            if (updatedSource.isActive) {
                _activeCustomSource.value = updatedSource
            }
            saveCustomSources(current)
        }
    }

    private fun saveCustomSources(sources: List<com.deckmusic.app.data.model.CustomSource>) {
        scope.launch {
            try {
                val jsonArray = org.json.JSONArray()
                for (s in sources) {
                    val sObj = org.json.JSONObject().apply {
                        put("id", s.id)
                        put("name", s.name)
                        put("url", s.url)
                        put("version", s.version)
                        put("author", s.author)
                        put("description", s.description)
                        put("isActive", s.isActive)

                        val channelsArr = org.json.JSONArray()
                        for (c in s.channels) {
                            val cObj = org.json.JSONObject().apply {
                                put("key", c.key)
                                put("name", c.name)
                                put("isEnabled", c.isEnabled)
                                val qArr = org.json.JSONArray()
                                c.qualitys.forEach { qArr.put(it) }
                                put("qualitys", qArr)
                            }
                            channelsArr.put(cObj)
                        }
                        put("channels", channelsArr)
                    }
                    jsonArray.put(sObj)
                }

                preferences.edit { prefs ->
                    prefs[KEY_CUSTOM_SOURCES_JSON] = jsonArray.toString()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to save custom sources: ${e.message}")
            }
        }
    }

    private suspend fun loadCustomSources() {
        try {
            val prefs = preferences.data.first()
            val jsonStr = prefs[KEY_CUSTOM_SOURCES_JSON]
            if (!jsonStr.isNullOrBlank()) {
                val array = org.json.JSONArray(jsonStr)
                val list = mutableListOf<com.deckmusic.app.data.model.CustomSource>()
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val channelsList = mutableListOf<com.deckmusic.app.data.model.SourceChannel>()
                    val cArr = obj.optJSONArray("channels")
                    if (cArr != null) {
                        for (j in 0 until cArr.length()) {
                            val cObj = cArr.getJSONObject(j)
                            val qList = mutableListOf<String>()
                            val qArr = cObj.optJSONArray("qualitys")
                            if (qArr != null) {
                                for (k in 0 until qArr.length()) {
                                    qList.add(qArr.getString(k))
                                }
                            }
                            channelsList.add(
                                com.deckmusic.app.data.model.SourceChannel(
                                    key = cObj.optString("key"),
                                    name = cObj.optString("name"),
                                    isEnabled = cObj.optBoolean("isEnabled", true),
                                    qualitys = if (qList.isEmpty()) listOf("128k", "320k") else qList,
                                )
                            )
                        }
                    }
                    list.add(
                        com.deckmusic.app.data.model.CustomSource(
                            id = obj.optString("id"),
                            name = obj.optString("name"),
                            url = obj.optString("url"),
                            version = obj.optString("version", "1.0.0"),
                            author = obj.optString("author", "社区开发者"),
                            description = obj.optString("description", ""),
                            isActive = obj.optBoolean("isActive", false),
                            channels = channelsList,
                        )
                    )
                }
                if (list.isNotEmpty()) {
                    val active = list.find { it.isActive } ?: list.first().copy(isActive = true)
                    _customSources.value = list
                    _activeCustomSource.value = active
                    return
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to load custom sources: ${e.message}")
        }
        val defaultSource = com.deckmusic.app.data.model.CustomSource.createDefault()
        _customSources.value = listOf(defaultSource)
        _activeCustomSource.value = defaultSource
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
            customSourceEnabled = prefs[KEY_CUSTOM_SOURCE_ENABLED] ?: true,
            customSourceUrl = prefs[KEY_CUSTOM_SOURCE_URL] ?: "https://dogpan.com/f/KOyDi4/%E8%A3%A4%E4%BD%ACSVIP%E9%9F%B3%E6%BA%90.js",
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
        val KEY_CUSTOM_SOURCE_ENABLED = booleanPreferencesKey("custom_music_source_enabled")
        val KEY_CUSTOM_SOURCE_URL = androidx.datastore.preferences.core.stringPreferencesKey("custom_music_source_url")
        val KEY_CUSTOM_SOURCES_JSON = androidx.datastore.preferences.core.stringPreferencesKey("custom_music_sources_json")
    }
}
