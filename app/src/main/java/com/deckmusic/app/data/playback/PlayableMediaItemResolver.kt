package com.deckmusic.app.data.playback

import android.net.Uri
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.deckmusic.app.data.model.Song
import com.deckmusic.app.data.source.SourceResolver
import com.deckmusic.app.data.source.provider.OnlineProviderManager
import kotlinx.coroutines.Dispatchers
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

    /**
     * 将业务歌曲解析为 [PlayableStream]。
     * 支持本地直通、内存缓存与网络多源容灾解析。
     */
    suspend fun resolveStream(song: Song): PlayableStream? = withContext(Dispatchers.IO) {
        val isLocal = !song.sourcePath.startsWith("online://")

        if (isLocal) {
            return@withContext PlayableStream(
                songId = song.id,
                playableUri = song.uri,
                expiresAtMs = StreamExpiryPolicy.calculateExpiresAt("", isLocal = true),
                source = "local",
                isLocal = true,
            )
        }

        // 1. 先查缓存
        val cached = streamCache.get(song)
        if (cached != null && !cached.isExpired && isPlayableUri(cached.playableUri)) {
            Log.d(TAG, "[PLAYBACK_CACHE] hit songId=${song.id}, title=${song.title}")
            return@withContext cached
        }

        // 2. 缓存未命中，调用统一 SourceResolver 抓取真实直链
        Log.d(TAG, "[PLAYBACK_RESOLVE] start resolving songId=${song.id}, title=${song.title}, sourcePath=${song.sourcePath}")
        var resolvedUrl = runCatching {
            SourceResolver.resolvePlayableStreamUrl(
                sourcePath = song.sourcePath,
                fallbackTitle = song.title,
                fallbackArtist = song.artist,
                expectedDurationMs = song.durationMs,
            )
        }.getOrNull()

        // 容灾保障：如果拿到的是重定向或 API 地址，通过 tryExtractStreamUrl 探查真实 302 直链
        if (!resolvedUrl.isNullOrBlank() && (!isPlayableUri(resolvedUrl) || !SourceResolver.isPlayableAudioUrl(resolvedUrl))) {
            val direct = SourceResolver.tryExtractStreamUrl(resolvedUrl)
            if (!direct.isNullOrBlank() && SourceResolver.isPlayableAudioUrl(direct)) {
                resolvedUrl = direct
            }
        }

        // 若仍未成功，使用智能跨平台搜索保底回退（仅对非 QQ 音乐歌曲启用，QQ 音乐严格使用纯正原生音源，严禁跨平台混音）
        val isQQMusic = song.sourcePath.startsWith("online://qq/") || song.sourcePath.contains("/tx/")
        if (!isQQMusic && (resolvedUrl.isNullOrBlank() || !isPlayableUri(resolvedUrl))) {
            val fallback = SourceResolver.crossSearchFallback(
                title = song.title,
                artist = song.artist,
                expectedDurationMs = song.durationMs,
            )
            if (!fallback.isNullOrBlank() && isPlayableUri(fallback)) {
                resolvedUrl = fallback
            }
        }

        if (resolvedUrl.isNullOrBlank()) {
            Log.w(TAG, "[PLAYBACK_RESOLVE][FAIL] cannot resolve playable url for songId=${song.id}, title=${song.title}")
            return@withContext null
        }

        val parsedUri = Uri.parse(resolvedUrl)
        if (!isPlayableUri(parsedUri)) {
            Log.e(TAG, "[PLAYBACK_RESOLVE][FATAL] resolved url is still not playable: $resolvedUrl")
            return@withContext null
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
        stream
    }

    /**
     * 将业务歌曲构造成严格合格的 [MediaItem]。
     * 若歌曲未就绪且解析失败，坚决返回 null，绝对禁止假地址入队。
     */
    suspend fun buildPlayableMediaItem(song: Song): MediaItem? {
        val stream = resolveStream(song) ?: return null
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
