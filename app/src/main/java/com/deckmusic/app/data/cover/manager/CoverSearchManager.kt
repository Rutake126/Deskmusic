package com.deckmusic.app.data.cover.manager

import com.deckmusic.app.data.cover.cache.CoverCacheManager
import com.deckmusic.app.data.cover.model.CoverResult
import com.deckmusic.app.data.cover.model.CoverSearchRequest
import com.deckmusic.app.data.cover.model.CoverSearchStatus
import com.deckmusic.app.data.cover.provider.CoverProvider
import com.deckmusic.app.data.cover.provider.KugouCoverProvider
import com.deckmusic.app.data.cover.provider.KuwoCoverProvider
import com.deckmusic.app.data.cover.provider.NeteaseCoverProvider
import com.deckmusic.app.data.cover.provider.QQMusicCoverProvider
import com.deckmusic.app.data.cover.util.CoverKeyGenerator
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CoverSearchManager @Inject constructor(
    private val qqProvider: QQMusicCoverProvider,
    private val neteaseProvider: NeteaseCoverProvider,
    private val kugouProvider: KugouCoverProvider,
    private val kuwoProvider: KuwoCoverProvider,
    private val matchEngine: CoverMatchEngine,
    private val cacheManager: CoverCacheManager,
    private val downloader: CoverDownloadManager,
) {
    private val ongoingSearches = ConcurrentHashMap<String, Deferred<CoverSearchStatus>>()

    private val providers: List<CoverProvider> by lazy {
        listOf(qqProvider, neteaseProvider, kugouProvider, kuwoProvider)
    }

    suspend fun search(request: CoverSearchRequest): CoverSearchStatus = withContext(Dispatchers.IO) {
        // 1. 如果已有内嵌封面且路径存在，直接返回
        if (!request.embeddedCoverPath.isNullOrBlank()) {
            return@withContext CoverSearchStatus.Success(request.embeddedCoverPath)
        }

        val cacheKey = CoverKeyGenerator.generate(request.artist, request.title, request.album)

        // 2. 检查本地磁盘缓存
        if (cacheManager.hasCover(cacheKey)) {
            val localFile = cacheManager.getCoverFile(cacheKey)
            return@withContext CoverSearchStatus.Success(localFile.absolutePath)
        }

        // 3. 防止相同歌曲并发多次网络搜索
        coroutineScope {
            val deferred = ongoingSearches.computeIfAbsent(cacheKey) {
                async(Dispatchers.IO) {
                    performOnlineSearch(request, cacheKey)
                }
            }
            try {
                deferred.await()
            } finally {
                ongoingSearches.remove(cacheKey)
            }
        }
    }

    private suspend fun performOnlineSearch(request: CoverSearchRequest, cacheKey: String): CoverSearchStatus = withContext(Dispatchers.IO) {
        val searchTimeoutMs = 8000L

        val allResults: List<CoverResult> = withTimeoutOrNull(searchTimeoutMs) {
            coroutineScope {
                providers.map { provider ->
                    async {
                        runCatching { provider.search(request) }.getOrElse { emptyList() }
                    }
                }.map { it.await() }.flatten()
            }
        } ?: emptyList()

        if (allResults.isEmpty()) {
            return@withContext CoverSearchStatus.NotFound
        }

        // 4. 打分筛选最优匹配项
        val bestMatch = matchEngine.findBestMatch(request, allResults)
            ?: return@withContext CoverSearchStatus.NotFound

        // 5. 下载并原子缓存
        val localPath = downloader.downloadAndCache(bestMatch.coverUrl, cacheKey)
        if (localPath != null) {
            CoverSearchStatus.Success(localPath)
        } else {
            CoverSearchStatus.Error("下载或校验封面失败")
        }
    }

    fun clearCache() {
        cacheManager.clearAll()
    }
}
