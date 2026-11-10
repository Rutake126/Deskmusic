package com.deckmusic.app.data.playback

import android.net.Uri
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.deckmusic.app.data.model.Song
import com.deckmusic.app.data.source.SourceResolver
import com.deckmusic.app.data.source.provider.OnlineProviderManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 统一的流媒体直链解析与 PlayableMediaItem 构建闸门。
 *
 * 核心安全职责：
 * 1. 拦截所有虚拟 URI 与未解析 API 接口，只允许真实物理媒体流进入 ExoPlayer。
 * 2. 屏蔽平台间差异，统一元数据格式和固定 mediaId。
 * 3. 失败时明确返回 null，坚决杜绝假地址混入播放队列。
 */
@Singleton
class PlayableMediaItemResolver @Inject constructor(
    private val streamCache: PlayableStreamCache,
    private val providerManager: OnlineProviderManager,
) {
    init {
        SourceResolver.onlineProviderManager = { providerManager }
    }

    companion object {
        private const val TAG = "PlayableResolver"

        /**
         * 校验 URI 是否为真正可被 ExoPlayer 解码的物理播放地址。
         * 严禁任何虚拟的 online:// 或未解析的 meting/api 接口地址进入播放器。
         */
        fun isPlayableUri(uriStr: String?): Boolean {
            if (uriStr.isNullOrBlank()) return false
            if (uriStr.startsWith("online://")) return false
            if (uriStr.contains("api.injahow.cn")) return false
            return uriStr.startsWith("content://") ||
                uriStr.startsWith("file://") ||
                uriStr.startsWith("http://") ||
                uriStr.startsWith("https://")
        }

        fun isPlayableUri(uri: Uri?): Boolean = isPlayableUri(uri?.toString())
    }

    data class ResolveKey(
        val songId: Long,
        val sourcePath: String,
        val authSessionId: String,
    )

    private val inFlightResolves = java.util.concurrent.ConcurrentHashMap<ResolveKey, kotlinx.coroutines.Deferred<ResolveResult>>()
    private val recentProbeResultCache = object : java.util.LinkedHashMap<Long, Pair<Long, ResolveResult>>(50, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Pair<Long, ResolveResult>>?): Boolean {
            return size > 50
        }
    }
    private val resolverScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

    /**
     * 将业务歌曲解析为强类型 [ResolveResult]。
     * 支持本地直通、内存缓存、并发去重与网络多源容灾解析。
     */
    suspend fun resolveStreamResult(
        song: Song,
        bypassCache: Boolean = false,
        caller: String = "PLAYBACK",
    ): ResolveResult = withContext(Dispatchers.IO) {
        val isLocal = !song.sourcePath.startsWith("online://")

        if (isLocal) {
            val stream = PlayableStream(
                songId = song.id,
                playableUri = song.uri,
                expiresAtMs = StreamExpiryPolicy.calculateExpiresAt("", isLocal = true),
                source = "local",
                isLocal = true,
            )
            return@withContext ResolveResult.Success(stream)
        }

        if (bypassCache) {
            streamCache.invalidate(song.id)
            synchronized(recentProbeResultCache) { recentProbeResultCache.remove(song.id) }
        } else {
            // 1. 先查成功直链缓存
            val cached = streamCache.get(song)
            if (cached != null && !cached.isExpired && isPlayableUri(cached.playableUri)) {
                Log.d(TAG, "[PLAYBACK_CACHE] hit caller=$caller songId=${song.id}, title=${song.title}")
                return@withContext ResolveResult.Success(cached)
            }

            // 1.1 短期探测结果复用 (5秒内 PROBE 与 PLAYBACK 间复用，防止 PROBE 刚失败紧接着 PLAYBACK 立即重复打全量 RPC)
            if (caller == "PLAYBACK") {
                val recentProbe = synchronized(recentProbeResultCache) { recentProbeResultCache.get(song.id) }
                if (recentProbe != null && System.currentTimeMillis() - recentProbe.first < 5000L) {
                    Log.i(TAG, "[PLAYBACK_RESOLVE][REUSE_RECENT_PROBE] caller=$caller songId=${song.id}, reusing probe result from ${System.currentTimeMillis() - recentProbe.first}ms ago: ${recentProbe.second}")
                    return@withContext recentProbe.second
                }
            }
        }

        // 2. 并发去重：多个同时请求同首歌曲复用同一个 Deferred，结合账号 SessionId 隔离
        val authSessionId = if (song.sourcePath.startsWith("online://qq/")) {
            providerManager.qqMusic.getAuthContext().authSessionId
        } else {
            "default"
        }
        val resolveKey = ResolveKey(song.id, song.sourcePath, authSessionId)

        val deferred = inFlightResolves.compute(resolveKey) { _, existing ->
            if (existing != null && existing.isActive) {
                Log.d(TAG, "[PLAYBACK_RESOLVE][DEDUPLICATED] Join in-flight resolve caller=$caller for songId=${song.id}")
                existing
            } else {
                resolverScope.async(Dispatchers.IO) {
                    try {
                        val result = doResolveNetworkStream(song, caller)
                        if (caller == "PROBE") {
                            synchronized(recentProbeResultCache) {
                                recentProbeResultCache.put(song.id, System.currentTimeMillis() to result)
                            }
                        }
                        result
                    } finally {
                        inFlightResolves.remove(resolveKey)
                    }
                }
            }
        }!!

        deferred.await()
    }

    private suspend fun doResolveNetworkStream(song: Song, caller: String): ResolveResult {
        Log.d(TAG, "[PLAYBACK_RESOLVE] start resolving caller=$caller songId=${song.id}, title=${song.title}, sourcePath=${song.sourcePath}")
        val isQQMusic = song.sourcePath.startsWith("online://qq/") || song.sourcePath.contains("/tx/")

        if (isQQMusic) {
            // 自愈防御：若曲目 sourcePath 的 mid 为负数哈希脏数据（如 online://qq/-1407733559），尝试从 song.uri 中自愈提取真实 songMid
            val effectiveSourcePath = if (song.sourcePath.startsWith("online://qq/-")) {
                val uriStr = song.uri.toString()
                val qqMid = Regex("""ryqq/songDetail/([a-zA-Z0-9]+)""").find(uriStr)?.groupValues?.get(1)
                    ?: uriStr.substringAfterLast("/").takeIf { !it.startsWith("-") && it.length >= 8 && !it.contains(":") && !it.contains("?") }
                if (!qqMid.isNullOrBlank()) {
                    val healed = "online://qq/$qqMid"
                    Log.w(TAG, "[PLAYBACK_RESOLVE][HEAL_CORRUPTED_QQ_MID] Repaired corrupt sourcePath '${song.sourcePath}' -> '$healed' for songId=${song.id}, title=${song.title}")
                    healed
                } else {
                    song.sourcePath
                }
            } else {
                song.sourcePath
            }

            // QQ 音乐直接通过原生强化链路进行单次解析，彻底杜绝先走通用代理再走官方详情的翻倍请求！
            val qqResult = runCatching {
                providerManager.qqMusic.resolveStreamDetailed(effectiveSourcePath, caller = caller)
            }.getOrElse { t ->
                val isTimeoutOrNet = t is java.io.IOException || t is java.net.SocketTimeoutException || t is java.net.UnknownHostException
                return if (isTimeoutOrNet) {
                    ResolveResult.TemporaryFailure("网络异常或超时: ${t.message}", t)
                } else {
                    ResolveResult.Failed("解析异常: ${t.message}", t)
                }
            }

            return when (qqResult) {
                is com.deckmusic.app.data.source.provider.QQResolveResult.Success -> {
                    val parsedUri = Uri.parse(qqResult.stream.url)
                    if (!isPlayableUri(parsedUri)) {
                        Log.e(TAG, "[PLAYBACK_RESOLVE][FATAL] resolved url is not playable: ${qqResult.stream.url}")
                        ResolveResult.Failed("解析出的直链格式不支持: ${qqResult.stream.url}")
                    } else {
                        val stream = PlayableStream(
                            songId = song.id,
                            playableUri = parsedUri,
                            expiresAtMs = StreamExpiryPolicy.calculateExpiresAt("qq", isLocal = false),
                            source = "qq",
                            isLocal = false,
                        )
                        streamCache.put(song, stream)
                        Log.i(TAG, "[PLAYBACK_RESOLVE][SUCCESS] caller=$caller songId=${song.id}, title=${song.title}, uri=${stream.playableUri}")
                        ResolveResult.Success(stream)
                    }
                }
                is com.deckmusic.app.data.source.provider.QQResolveResult.PermissionDenied -> {
                    Log.w(TAG, "[PLAYBACK_RESOLVE][PERMISSION_DENIED] QQMusic ${qqResult.code} for songId=${song.id}: ${qqResult.reason}")
                    ResolveResult.AuthFailure(qqResult.reason)
                }
                is com.deckmusic.app.data.source.provider.QQResolveResult.InvalidRequest -> {
                    Log.w(TAG, "[PLAYBACK_RESOLVE][AUTH_TEMP_FAIL] QQMusic 104009 invalidq for songId=${song.id}")
                    ResolveResult.AuthFailure("QQ音乐客户端认证被拒(104009 invalidq)，暂无法播放")
                }
                is com.deckmusic.app.data.source.provider.QQResolveResult.AuthFailure -> {
                    Log.w(TAG, "[PLAYBACK_RESOLVE][AUTH_FAIL] QQMusic auth failure for songId=${song.id}: ${qqResult.reason}")
                    ResolveResult.AuthFailure(qqResult.reason)
                }
                is com.deckmusic.app.data.source.provider.QQResolveResult.RateLimited -> {
                    Log.w(TAG, "[PLAYBACK_RESOLVE][RATE_LIMITED] QQMusic rate limited for songId=${song.id}")
                    ResolveResult.RateLimited("QQ音乐请求频控限制，请稍后重试", qqResult.retryAfterMs)
                }
                is com.deckmusic.app.data.source.provider.QQResolveResult.TemporaryFailure -> {
                    Log.w(TAG, "[PLAYBACK_RESOLVE][TEMP_FAIL] QQMusic temporary failure for songId=${song.id}: ${qqResult.reason}")
                    ResolveResult.TemporaryFailure(qqResult.reason, qqResult.cause)
                }
                is com.deckmusic.app.data.source.provider.QQResolveResult.NoSource -> {
                    Log.w(TAG, "[PLAYBACK_RESOLVE][NO_SOURCE] QQMusic definitive no source for songId=${song.id}")
                    ResolveResult.NoSource(qqResult.reason)
                }
            }
        }

        // 非 QQ 音乐（网易云、B站、YouTube）：继续走通用容灾链路
        var networkThrowable: Throwable? = null
        val resolveRun = runCatching {
            SourceResolver.resolvePlayableStreamUrl(
                sourcePath = song.sourcePath,
                fallbackTitle = song.title,
                fallbackArtist = song.artist,
                expectedDurationMs = song.durationMs,
            )
        }

        var currentUrl = resolveRun.getOrElse {
            networkThrowable = it
            null
        }

        val candidate = currentUrl
        if (!candidate.isNullOrBlank() && (!isPlayableUri(candidate) || !SourceResolver.isPlayableAudioUrl(candidate))) {
            val direct = runCatching { SourceResolver.tryExtractStreamUrl(candidate) }.getOrNull()
            if (!direct.isNullOrBlank() && SourceResolver.isPlayableAudioUrl(direct)) {
                currentUrl = direct
            }
        }

        val fallbackCandidate = currentUrl
        if (fallbackCandidate.isNullOrBlank() || !isPlayableUri(fallbackCandidate)) {
            val fallbackRun = runCatching {
                SourceResolver.crossSearchFallback(
                    title = song.title,
                    artist = song.artist,
                    expectedDurationMs = song.durationMs,
                )
            }
            val fallback = fallbackRun.getOrElse {
                if (networkThrowable == null) networkThrowable = it
                null
            }
            if (!fallback.isNullOrBlank() && isPlayableUri(fallback)) {
                currentUrl = fallback
            }
        }

        val finalUrl = currentUrl
        if (finalUrl.isNullOrBlank()) {
            if (networkThrowable != null) {
                val isTimeoutOrNet = networkThrowable is java.io.IOException ||
                    networkThrowable is java.net.SocketTimeoutException ||
                    networkThrowable is java.net.UnknownHostException
                return if (isTimeoutOrNet) {
                    Log.w(TAG, "[PLAYBACK_RESOLVE][TEMP_FAIL] network exception for songId=${song.id}: ${networkThrowable?.message}")
                    ResolveResult.TemporaryFailure("网络异常或超时: ${networkThrowable?.message}", networkThrowable)
                } else {
                    Log.w(TAG, "[PLAYBACK_RESOLVE][FAIL] exception for songId=${song.id}: ${networkThrowable?.message}")
                    ResolveResult.Failed("解析异常: ${networkThrowable?.message}", networkThrowable)
                }
            }
            Log.w(TAG, "[PLAYBACK_RESOLVE][NO_SOURCE] cannot resolve playable url for songId=${song.id}, title=${song.title}")
            return ResolveResult.NoSource("全网未检索到该歌曲可用音源")
        }

        val parsedUri = Uri.parse(finalUrl)
        if (!isPlayableUri(parsedUri)) {
            Log.e(TAG, "[PLAYBACK_RESOLVE][FATAL] resolved url is still not playable: $finalUrl")
            return ResolveResult.Failed("解析出的直链格式不支持: $finalUrl")
        }

        val source = song.sourcePath.removePrefix("online://").substringBefore("/")
        val stream = PlayableStream(
            songId = song.id,
            playableUri = parsedUri,
            expiresAtMs = StreamExpiryPolicy.calculateExpiresAt(source, isLocal = false),
            source = source,
            isLocal = false,
        )

        streamCache.put(song, stream)
        Log.i(TAG, "[PLAYBACK_RESOLVE][SUCCESS] caller=$caller songId=${song.id}, title=${song.title}, uri=${stream.playableUri}")
        return ResolveResult.Success(stream)
    }

    /**
     * 将业务歌曲解析为 [PlayableStream]。
     */
    suspend fun resolveStream(song: Song, bypassCache: Boolean = false, caller: String = "PLAYBACK"): PlayableStream? {
        return when (val res = resolveStreamResult(song, bypassCache, caller = caller)) {
            is ResolveResult.Success -> res.stream
            else -> null
        }
    }

    /**
     * 将业务歌曲构造成严格合格的 [MediaItem] 与具体的 [ResolveResult]。
     */
    suspend fun buildPlayableMediaItemWithResult(song: Song, bypassCache: Boolean = false, caller: String = "PLAYBACK"): Pair<MediaItem?, ResolveResult> {
        val result = resolveStreamResult(song, bypassCache, caller = caller)
        if (result is ResolveResult.Success) {
            val item = buildPlayableMediaItemFromStream(song, result.stream)
            return Pair(item, result)
        }
        return Pair(null, result)
    }

    /**
     * 将业务歌曲构造成严格合格的 [MediaItem]。
     * 若歌曲未就绪且解析失败，坚决返回 null，绝对禁止假地址入队。
     */
    suspend fun buildPlayableMediaItem(song: Song, bypassCache: Boolean = false): MediaItem? {
        val stream = resolveStream(song, bypassCache) ?: return null
        return buildPlayableMediaItemFromStream(song, stream)
    }

    /**
     * 快速构建 [MediaItem]：仅在本地歌曲或在线歌曲已命中有效缓存时返回，不发起网络请求。
     */
    suspend fun getPlayableMediaItemFast(song: Song): MediaItem? {
        if (!song.sourcePath.startsWith("online://")) {
            return buildPlayableMediaItem(song)
        }
        val cached = streamCache.get(song)
        if (cached != null && !cached.isExpired && isPlayableUri(cached.playableUri)) {
            return buildPlayableMediaItemFromStream(song, cached)
        }
        return null
    }

    /**
     * 将 [PlayableStream] 与歌曲元数据组装为 [MediaItem]。
     */
    fun buildPlayableMediaItemFromStream(song: Song, stream: PlayableStream): MediaItem? {
        if (!isPlayableUri(stream.playableUri)) {
            Log.e(TAG, "[PLAYBACK_QUEUE][FATAL] UNRESOLVED_URI_REJECTED songId=${song.id}, uri=${stream.playableUri}")
            return null
        }

        val metadata = MediaMetadata.Builder()
            .setTitle(song.title)
            .setArtist(song.artist)
            .setAlbumTitle(song.album)
            .setArtworkUri(song.albumArtUri)
            .build()

        return MediaItem.Builder()
            .setMediaId(song.id.toString())
            .setUri(stream.playableUri)
            .setMediaMetadata(metadata)
            .build()
    }

    /**
     * 清除指定歌曲的流缓存（如遇到 403 / 网络过期）。
     */
    suspend fun invalidateCache(song: Song) {
        streamCache.invalidate(song)
    }

    suspend fun invalidateCache(songId: Long) {
        streamCache.invalidate(songId)
    }
}
