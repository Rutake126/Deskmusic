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

    private val inFlightResolves = java.util.concurrent.ConcurrentHashMap<Long, kotlinx.coroutines.Deferred<ResolveResult>>()
    private val resolverScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

    /**
     * 将业务歌曲解析为强类型 [ResolveResult]。
     * 支持本地直通、内存缓存、并发去重与网络多源容灾解析。
     */
    suspend fun resolveStreamResult(song: Song, bypassCache: Boolean = false): ResolveResult = withContext(Dispatchers.IO) {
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
        } else {
            // 1. 先查缓存
            val cached = streamCache.get(song)
            if (cached != null && !cached.isExpired && isPlayableUri(cached.playableUri)) {
                Log.d(TAG, "[PLAYBACK_CACHE] hit songId=${song.id}, title=${song.title}")
                return@withContext ResolveResult.Success(cached)
            }
        }

        // 2. 并发去重：多个同时请求同首歌曲复用同一个 Deferred，避免重复打垮第三方接口
        val deferred = inFlightResolves.compute(song.id) { _, existing ->
            if (existing != null && existing.isActive) {
                Log.d(TAG, "[PLAYBACK_RESOLVE][DEDUPLICATED] Join in-flight resolve for songId=${song.id}")
                existing
            } else {
                resolverScope.async(Dispatchers.IO) {
                    try {
                        doResolveNetworkStream(song)
                    } finally {
                        inFlightResolves.remove(song.id)
                    }
                }
            }
        }!!

        deferred.await()
    }

    private suspend fun doResolveNetworkStream(song: Song): ResolveResult {
        Log.d(TAG, "[PLAYBACK_RESOLVE] start resolving songId=${song.id}, title=${song.title}, sourcePath=${song.sourcePath}")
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

        // 容灾保障：如果拿到的是重定向或 API 地址，通过 tryExtractStreamUrl 探查真实 302 直链
        val candidate = currentUrl
        if (!candidate.isNullOrBlank() && (!isPlayableUri(candidate) || !SourceResolver.isPlayableAudioUrl(candidate))) {
            val direct = runCatching { SourceResolver.tryExtractStreamUrl(candidate) }.getOrNull()
            if (!direct.isNullOrBlank() && SourceResolver.isPlayableAudioUrl(direct)) {
                currentUrl = direct
            }
        }

        // 若仍未成功，使用智能跨平台搜索保底回退（仅对非 QQ 音乐歌曲启用，QQ 音乐严格使用纯正原生音源，严禁跨平台混音）
        val isQQMusic = song.sourcePath.startsWith("online://qq/") || song.sourcePath.contains("/tx/")
        val fallbackCandidate = currentUrl
        if (!isQQMusic && (fallbackCandidate.isNullOrBlank() || !isPlayableUri(fallbackCandidate))) {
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
        Log.i(TAG, "[PLAYBACK_RESOLVE][SUCCESS] songId=${song.id}, title=${song.title}, uri=${stream.playableUri}")
        return ResolveResult.Success(stream)
    }

    /**
     * 将业务歌曲解析为 [PlayableStream]。
     */
    suspend fun resolveStream(song: Song, bypassCache: Boolean = false): PlayableStream? {
        return when (val res = resolveStreamResult(song, bypassCache)) {
            is ResolveResult.Success -> res.stream
            else -> null
        }
    }

    /**
     * 将业务歌曲构造成严格合格的 [MediaItem] 与具体的 [ResolveResult]。
     */
    suspend fun buildPlayableMediaItemWithResult(song: Song, bypassCache: Boolean = false): Pair<MediaItem?, ResolveResult> {
        val result = resolveStreamResult(song, bypassCache)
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
