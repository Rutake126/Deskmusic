package com.deckmusic.app.data.source.provider

import android.util.Log
import com.deckmusic.app.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 统一多音源协调管理总线
 * 集中调度网易云、QQ音乐、哔哩哔哩、YouTube四大平台
 */
@Singleton
class OnlineProviderManager @Inject constructor(
    val netease: NeteaseSource,
    val qqMusic: QQMusicSource,
    val bilibili: BilibiliSource,
    val youtube: YouTubeSource,
) {
    companion object {
        private const val TAG = "OnlineProviderManager"
    }

    /**
     * 多源并发搜索
     */
    suspend fun searchAll(keyword: String): List<Song> = withContext(Dispatchers.IO) {
        val cleanKeyword = keyword.trim()
        if (cleanKeyword.isBlank()) return@withContext emptyList()

        coroutineScope {
            val neteaseDeferred = async { runCatching { netease.search(cleanKeyword) }.getOrDefault(emptyList()) }
            val qqDeferred = async { runCatching { qqMusic.search(cleanKeyword) }.getOrDefault(emptyList()) }
            val biliDeferred = async { runCatching { bilibili.search(cleanKeyword) }.getOrDefault(emptyList()) }
            val ytDeferred = async { runCatching { youtube.search(cleanKeyword) }.getOrDefault(emptyList()) }

            val list = mutableListOf<Song>()
            list.addAll(neteaseDeferred.await())
            list.addAll(qqDeferred.await())
            list.addAll(biliDeferred.await())
            list.addAll(ytDeferred.await())
            list
        }
    }

    /**
     * 针对指定平台执行单源精准搜索
     */
    suspend fun searchForPlatform(platform: OnlinePlatform, keyword: String): List<Song> = withContext(Dispatchers.IO) {
        val cleanKeyword = keyword.trim()
        if (cleanKeyword.isBlank()) return@withContext emptyList()

        when (platform) {
            OnlinePlatform.NETEASE -> runCatching { netease.search(cleanKeyword) }.getOrDefault(emptyList())
            OnlinePlatform.QQ -> runCatching { qqMusic.search(cleanKeyword) }.getOrDefault(emptyList())
            OnlinePlatform.BILIBILI -> runCatching { bilibili.search(cleanKeyword) }.getOrDefault(emptyList())
            OnlinePlatform.YOUTUBE -> runCatching { youtube.search(cleanKeyword) }.getOrDefault(emptyList())
            else -> emptyList()
        }
    }

    /**
     * 根据 sourcePath 统一分发真实流直链解析
     */
    suspend fun resolveStream(sourcePath: String): ResolvedStream? = withContext(Dispatchers.IO) {
        when {
            sourcePath.startsWith("online://netease/") -> {
                val id = sourcePath.removePrefix("online://netease/").substringBefore("?")
                netease.resolveStream(id)
            }
            sourcePath.startsWith("online://qq/") -> {
                val mid = sourcePath.removePrefix("online://qq/").substringBefore("?")
                qqMusic.resolveStream(mid)
            }
            sourcePath.startsWith("online://bilibili/") -> {
                val bvid = sourcePath.removePrefix("online://bilibili/").substringBefore("?")
                bilibili.resolveStream(bvid)
            }
            sourcePath.startsWith("online://ytmusic/") -> {
                val videoId = sourcePath.removePrefix("online://ytmusic/").substringBefore("?")
                youtube.resolveStream(videoId)
            }
            else -> null
        }
    }

    /**
     * 智能获取高品质歌词（QQ 解密 QRC、网易云双语）
     */
    suspend fun fetchLyrics(sourcePath: String): String? = withContext(Dispatchers.IO) {
        when {
            sourcePath.startsWith("online://netease/") -> {
                val id = sourcePath.removePrefix("online://netease/").substringBefore("?")
                netease.fetchLyrics(id)
            }
            sourcePath.startsWith("online://qq/") -> {
                val mid = sourcePath.removePrefix("online://qq/").substringBefore("?")
                qqMusic.fetchLyrics(mid)
            }
            else -> null
        }
    }

    /**
     * 获取指定平台的探索榜单与歌单
     */
    suspend fun fetchPlaylistsForPlatform(platform: OnlinePlatform): List<OnlinePlaylist> = withContext(Dispatchers.IO) {
        when (platform) {
            OnlinePlatform.NETEASE -> netease.fetchHotToplists()
            OnlinePlatform.QQ -> qqMusic.fetchHotToplists()
            OnlinePlatform.BILIBILI -> listOf(
                OnlinePlaylist(
                    id = "bili_music_rank",
                    platform = OnlinePlatform.BILIBILI,
                    title = "B站音乐区热门榜",
                    description = "全站音乐区热度与硬币综合排名前 50",
                    coverUrl = "https://i0.hdslb.com/bfs/archive/b02c896e00b8c6ff39665bc7c49e29f3d9b4bfa2.jpg",
                    trackCount = 50,
                ),
            )
            OnlinePlatform.YOUTUBE -> listOf(
                OnlinePlaylist(
                    id = "yt_trending",
                    platform = OnlinePlatform.YOUTUBE,
                    title = "YouTube 全球流行金曲榜",
                    description = "全球流行热播音乐趋势与精选曲目",
                    coverUrl = "https://i.ytimg.com/vi/kJQP7kiw5Fk/hqdefault.jpg",
                    trackCount = 25,
                ),
            )
            else -> emptyList()
        }
    }

    /**
     * 获取每日推荐 / 为你推荐歌曲
     */
    suspend fun fetchDailySongs(platform: OnlinePlatform): List<Song> = withContext(Dispatchers.IO) {
        when (platform) {
            OnlinePlatform.QQ -> qqMusic.fetchRecommendDailySongs()
            OnlinePlatform.BILIBILI -> bilibili.fetchMusicRanking().take(20)
            OnlinePlatform.YOUTUBE -> youtube.fetchTrendingMusic().take(20)
            OnlinePlatform.NETEASE -> {
                val detail = netease.fetchHotToplists().firstOrNull()?.let { netease.fetchPlaylistDetail(it.id) }
                detail?.songs?.take(20) ?: emptyList()
            }
            else -> emptyList()
        }
    }

    /**
     * 获取热门推荐歌单
     */
    suspend fun fetchRecommendPlaylists(platform: OnlinePlatform, refresh: Boolean = false): List<OnlinePlaylist> = withContext(Dispatchers.IO) {
        when (platform) {
            OnlinePlatform.QQ -> qqMusic.fetchRecommendPlaylists(refresh = refresh)
            else -> fetchPlaylistsForPlatform(platform)
        }
    }

    /**
     * 获取歌单广场分类标签
     */
    suspend fun fetchPlaylistCategories(platform: OnlinePlatform): List<OnlinePlaylistCategory> = withContext(Dispatchers.IO) {
        when (platform) {
            OnlinePlatform.QQ -> qqMusic.fetchPlaylistCategories()
            else -> listOf(OnlinePlaylistCategory("10000000", "全部"))
        }
    }

    /**
     * 获取歌单广场精选分类歌单（支持动态分类与分页）
     */
    suspend fun fetchPlaylistSquare(
        platform: OnlinePlatform,
        categoryId: String = "10000000",
        sortId: String = "5",
        page: Int = 1,
        pageSize: Int = 30,
    ): List<OnlinePlaylist> = withContext(Dispatchers.IO) {
        when (platform) {
            OnlinePlatform.QQ -> qqMusic.fetchPlaylistSquare(categoryId, sortId, page, pageSize)
            else -> fetchPlaylistsForPlatform(platform)
        }
    }

    /**
     * 获取歌手广场热门歌手列表（支持筛选与分页）
     */
    suspend fun fetchArtistSquare(
        platform: OnlinePlatform,
        area: String = "-100",
        sex: String = "-100",
        genre: String = "-100",
        index: String = "-100",
        page: Int = 1,
        pageSize: Int = 30,
    ): List<OnlineArtist> = withContext(Dispatchers.IO) {
        when (platform) {
            OnlinePlatform.QQ -> qqMusic.fetchArtistSquare(area, sex, genre, index, page, pageSize)
            else -> emptyList()
        }
    }

    /**
     * 获取用户自建歌单与我喜欢
     */
    suspend fun fetchUserCreatedPlaylists(platform: OnlinePlatform): List<OnlinePlaylist> = withContext(Dispatchers.IO) {
        when (platform) {
            OnlinePlatform.QQ -> qqMusic.fetchUserCreatedPlaylists()
            else -> emptyList()
        }
    }

    /**
     * 获取用户收藏歌单
     */
    suspend fun fetchUserFavoritePlaylists(
        platform: OnlinePlatform,
        page: Int = 1,
        pageSize: Int = 30,
    ): List<OnlinePlaylist> = withContext(Dispatchers.IO) {
        when (platform) {
            OnlinePlatform.QQ -> qqMusic.fetchUserFavoritePlaylists(page, pageSize)
            else -> emptyList()
        }
    }

    /**
     * 获取私人电台曲目流
     */
    suspend fun fetchPrivateFm(platform: OnlinePlatform, num: Int = 15): List<Song> = withContext(Dispatchers.IO) {
        when (platform) {
            OnlinePlatform.QQ -> qqMusic.fetchPrivateFm(num)
            else -> emptyList()
        }
    }

    /**
     * 获取 MV 广场热门音乐视频列表
     */
    suspend fun fetchMvSquare(platform: OnlinePlatform): List<Song> = withContext(Dispatchers.IO) {
        when (platform) {
            OnlinePlatform.QQ -> qqMusic.fetchMvSquare()
            OnlinePlatform.BILIBILI -> bilibili.fetchMusicRanking()
            OnlinePlatform.YOUTUBE -> youtube.fetchTrendingMusic()
            else -> emptyList()
        }
    }

    /**
     * 获取歌单的完整曲目
     */
    suspend fun fetchPlaylistDetail(playlist: OnlinePlaylist): OnlinePlaylistDetail? = withContext(Dispatchers.IO) {
        when (playlist.platform) {
            OnlinePlatform.NETEASE -> netease.fetchPlaylistDetail(playlist.id)
            OnlinePlatform.QQ -> qqMusic.fetchPlaylistDetail(playlist.id)
            OnlinePlatform.BILIBILI -> {
                val songs = bilibili.fetchMusicRanking()
                OnlinePlaylistDetail(playlist.copy(trackCount = songs.size), songs)
            }
            OnlinePlatform.YOUTUBE -> {
                val songs = youtube.fetchTrendingMusic()
                OnlinePlaylistDetail(playlist.copy(trackCount = songs.size), songs)
            }
            else -> null
        }
    }
}

