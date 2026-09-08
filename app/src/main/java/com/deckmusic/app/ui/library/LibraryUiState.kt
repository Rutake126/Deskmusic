package com.deckmusic.app.ui.library

import com.deckmusic.app.data.model.Song

enum class LibrarySection { SONGS, FAVORITES, RECENT, FOLDERS, ARTISTS, ALBUMS }

enum class LibrarySortMode { TITLE, ARTIST, ALBUM, DURATION }

/**
 * 音乐库页面 UI 状态。
 *
 * 不可变 data class —— 所有变更通过 `copy(...)` 产生新实例并由
 * [LibraryViewModel] 私有 `MutableStateFlow` 发布（参见 Req 13.5）。
 *
 * 字段语义（参见 requirements.md 13.2 / 5.x）：
 * - [songs]：当前会话扫描到的全部本地歌曲（来自 `MusicRepository.scanLocalMusic`）。
 * - [searchQuery]：搜索关键字，由用户输入实时更新（Req 5.8）。
 * - [selectedSection]：当前选中的库分类，默认 [LibrarySection.RECENT]。
 * - [isLoading]：扫描中标志，UI 据此展示进度或保留先前列表。
 * - [hasScanned]：是否至少完成过一次本地音乐扫描，避免冷启动扫描前误显示空态。
 * - [permissionGranted]：音频读取权限是否已授予，未授权时 UI 应展示空态视图（Req 2.8）。
 * - [favorites]：持久化收藏歌曲 id 集合。
 */
enum class OnlineSourceFilter(val displayName: String, val key: String) {
    ALL("全部", ""),
    NETEASE("网易云", "netease"),
    QQ("QQ音乐", "qq"),
    BILIBILI("哔哩哔哩", "bilibili"),
    YOUTUBE("YouTube", "ytmusic"),
    KUGOU("酷狗", "kg"),
    KUWO("酷我", "kw"),
    LOCAL("本地歌曲", "local"),
}

data class LibraryUiState(
    val songs: List<Song> = emptyList(),
    val searchInputQuery: String = "",
    val searchQuery: String = "",
    val selectedSection: LibrarySection = LibrarySection.RECENT,
    val sortMode: LibrarySortMode = LibrarySortMode.TITLE,
    val isLoading: Boolean = false,
    val hasScanned: Boolean = false,
    val lastScanTimeMs: Long? = null,
    val lastScanCount: Int = 0,
    val permissionGranted: Boolean = false,
    val favorites: Set<Long> = emptySet(),
    val recentSongIds: List<Long> = emptyList(),
    val selectedSongIds: Set<Long> = emptySet(),
    val operationMessage: String? = null,
    val onlineSearchResults: List<Song> = emptyList(),
    val isSearchingOnline: Boolean = false,
    val searchOnlineOnly: Boolean = false,
    val onlineSourceFilter: OnlineSourceFilter = OnlineSourceFilter.ALL,
    val playedOnlineSongs: Map<Long, Song> = emptyMap(),
)

/**
 * 纯函数：根据当前 [LibraryUiState] 派生出可见歌曲列表。
 *
 * 步骤（与 design.md §6 LibraryViewModel.applyFilterAndSearch 对应）：
 *
 * 1. 按 [LibraryUiState.searchQuery] 过滤：
 *    - 若 `searchQuery` 为空（去除首尾空白后）则不再筛选；
 *    - 否则保留 `title.contains(q, ignoreCase = true) ||
 *      artist.contains(q, ignoreCase = true) ||
 *      album.contains(q, ignoreCase = true)` 的歌曲（Req 5.9）。
 *
 * 该函数对外为 `internal`，便于属性测试直接调用且不污染公共 API。
 */
internal fun applyFilterAndSearch(state: LibraryUiState): List<Song> {
    val baseSongs = when (state.selectedSection) {
        LibrarySection.FAVORITES -> state.songs.filter { it.id in state.favorites }
        LibrarySection.RECENT -> state.recentSongIds
            .mapNotNull { id -> state.songs.firstOrNull { it.id == id } ?: state.playedOnlineSongs[id] }
        else -> state.songs
    }
    val q = state.searchQuery
    val searched = if (q.isEmpty()) baseSongs else baseSongs.filter { song ->
        song.title.contains(q, ignoreCase = true) ||
            song.artist.contains(q, ignoreCase = true) ||
            song.album.contains(q, ignoreCase = true)
    }
    if (state.selectedSection == LibrarySection.RECENT) return searched
    return when (state.sortMode) {
        LibrarySortMode.TITLE -> searched.sortedBy { it.title.lowercase() }
        LibrarySortMode.ARTIST -> searched.sortedWith(compareBy<Song> { it.artist.lowercase() }.thenBy { it.title.lowercase() })
        LibrarySortMode.ALBUM -> searched.sortedWith(compareBy<Song> { it.album.lowercase() }.thenBy { it.title.lowercase() })
        LibrarySortMode.DURATION -> searched.sortedByDescending { it.durationMs }
    }
}
