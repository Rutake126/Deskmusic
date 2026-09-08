package com.deckmusic.app.data.source.provider

import android.net.Uri
import com.deckmusic.app.data.model.Song

/**
 * 在线音源类型
 */
enum class OnlinePlatform(val id: String, val displayName: String) {
    NETEASE("netease", "网易云"),
    QQ("qq", "QQ音乐"),
    BILIBILI("bilibili", "哔哩哔哩"),
    YOUTUBE("ytmusic", "YouTube"),
    KUGOU("kg", "酷狗"),
    KUWO("kw", "酷我"),
}

/**
 * 在线歌单/榜单概览
 */
data class OnlinePlaylist(
    val id: String,
    val platform: OnlinePlatform,
    val title: String,
    val coverUrl: String? = null,
    val description: String = "",
    val playCount: Long? = null,
    val trackCount: Int? = null,
    val creator: String? = null,
    val period: String? = null,
    val isPersonalized: Boolean = false,
)

/**
 * 在线歌单分类标签
 */
data class OnlinePlaylistCategory(
    val id: String,
    val name: String,
)

/**
 * 在线歌单详情（包含曲目列表）
 */
data class OnlinePlaylistDetail(
    val playlist: OnlinePlaylist,
    val songs: List<Song>,
)

/**
 * 音频流解析结果
 */
data class ResolvedStream(
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val durationMs: Long? = null,
    val quality: String? = null,
)

/**
 * 在线歌手信息
 */
data class OnlineArtist(
    val id: String,
    val mid: String = "",
    val name: String,
    val avatarUrl: String? = null,
    val platform: OnlinePlatform = OnlinePlatform.QQ,
)

