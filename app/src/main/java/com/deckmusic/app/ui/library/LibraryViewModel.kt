package com.deckmusic.app.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.deckmusic.app.data.model.Song
import com.deckmusic.app.data.repository.MusicLibraryOperationResult
import com.deckmusic.app.data.repository.MusicRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import com.deckmusic.app.data.source.OnlineMusicService

/**
 * 音乐库页面 ViewModel。
 *
 * 通过私有 [MutableStateFlow] 维护 [LibraryUiState]，对外仅暴露只读的
 * [state] 与派生只读流 [visibleSongs]（Req 13.1 / 13.5）。所有协程任务都
 * 运行在 [viewModelScope] 上（Req 13.7）。
 *
 * 依赖通过 Hilt 构造器注入（Req 13.8）：
 * - [repo]：[MusicRepository] 提供本地音乐扫描。
 * - [onlineMusicService]：在线音乐搜索与直链解析服务。
 */
@HiltViewModel
@OptIn(FlowPreview::class)
class LibraryViewModel @Inject constructor(
    private val repo: MusicRepository,
    private val onlineMusicService: OnlineMusicService,
) : ViewModel() {

    private val _state = MutableStateFlow(LibraryUiState())
    private val searchInput = MutableStateFlow("")
    private var onlineSearchJob: Job? = null
    private var currentSearchingQuery: String? = null

    /** UI 收集的只读状态流（Req 13.1）。 */
    val state: StateFlow<LibraryUiState> = _state.asStateFlow()

    /**
     * 由 [state] 派生的可见歌曲列表，使用 `Eagerly` 启动，确保即便没有订阅者
     * 也保持最新值，便于根层播放器初始化和列表点击时读取当前可见队列。
     */
    val visibleSongs: StateFlow<List<Song>> = state
        .map { applyFilterAndSearch(it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList(),
        )

    init {
        viewModelScope.launch {
            searchInput
                .debounce(300)
                .distinctUntilChanged()
                .collect { query ->
                    val clean = query.trim()
                    _state.update { it.copy(searchQuery = clean) }
                    triggerOnlineSearch(clean)
                }
        }
        viewModelScope.launch {
            repo.observeRecentPlayback().collect { (recentIds, onlineMap) ->
                _state.update { current ->
                    current.copy(
                        recentSongIds = recentIds,
                        playedOnlineSongs = current.playedOnlineSongs + onlineMap,
                    )
                }
            }
        }
    }

    fun triggerOnlineSearch(query: String, force: Boolean = false) {
        val clean = query.trim()
        if (clean.isBlank()) {
            onlineSearchJob?.cancel()
            currentSearchingQuery = null
            _state.update { it.copy(onlineSearchResults = emptyList(), isSearchingOnline = false) }
            return
        }

        // 核心保护：若当前已有针对完全相同关键词且正在进行的任务，非强制重试则不打断
        if (!force && clean == currentSearchingQuery && onlineSearchJob?.isActive == true) {
            return
        }

        onlineSearchJob?.cancel()
        currentSearchingQuery = clean
        onlineSearchJob = viewModelScope.launch {
            _state.update { it.copy(isSearchingOnline = true) }
            val onlineResults = onlineMusicService.searchOnlineMusic(clean) { partialList ->
                if (coroutineContext.isActive && clean == currentSearchingQuery) {
                    _state.update { it.copy(onlineSearchResults = partialList) }
                }
            }
            if (coroutineContext.isActive && clean == currentSearchingQuery) {
                _state.update { it.copy(onlineSearchResults = onlineResults, isSearchingOnline = false) }
            }
        }
    }

    fun setOnlineSourceFilter(filter: OnlineSourceFilter) {
        _state.update { it.copy(onlineSourceFilter = filter) }
    }

    fun playOnlineSong(song: Song): Song {
        _state.update { current ->
            val newRecent = listOf(song.id) + (current.recentSongIds - song.id)
            current.copy(
                recentSongIds = newRecent,
                playedOnlineSongs = current.playedOnlineSongs + (song.id to song),
            )
        }
        viewModelScope.launch {
            repo.recordPlayback(song)
        }
        return song
    }

    /**
     * 接收权限结果回调。
     *
     * 当从未授权变为已授权时，立即触发 [scanLocalMusic]（Req 2.7）。
     * 当被拒绝时仅更新标志位，由 UI 展示空态视图（Req 2.8）。
     */
    fun onPermissionResult(granted: Boolean) {
        val wasGranted = _state.value.permissionGranted
        _state.update { it.copy(permissionGranted = granted) }
        if (granted && !wasGranted) {
            if (repo.scanSettings.value.autoScanEnabled) {
                scanLocalMusic()
            } else {
                refreshFavorites()
                _state.update { it.copy(hasScanned = true, isLoading = false) }
            }
        } else if (granted) {
            refreshFavorites()
        }
    }

    /**
     * 异步扫描本地音乐并把结果写入状态流。
     *
     * 协程在 [viewModelScope] 上启动（Req 13.7）；底层 Repository 已在
     * `Dispatchers.IO` 上执行查询并对异常退化为空列表，因此这里无需额外
     * try/catch。扫描中和扫描后分别更新 [LibraryUiState.isLoading]，并在扫描完成后
     * 标记 [LibraryUiState.hasScanned]，避免冷启动时把尚未加载误判为无歌曲。
     */
    fun scanLocalMusic() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true) }
            val songs = repo.scanLocalMusic()
            val favorites = repo.getFavoriteSongIds()
            val recent = repo.getRecentSongIds()
            val onlineSongs = repo.getOnlineSongs()
            _state.update {
                it.copy(
                    songs = songs,
                    favorites = favorites,
                    recentSongIds = recent,
                    playedOnlineSongs = it.playedOnlineSongs + onlineSongs,
                    isLoading = false,
                    hasScanned = true,
                    lastScanTimeMs = System.currentTimeMillis(),
                    lastScanCount = songs.size,
                )
            }
        }
    }

    /** 更新搜索关键字（Req 5.8）。 */
    fun onSearchQueryChange(q: String) {
        _state.update { it.copy(searchInputQuery = q) }
        searchInput.value = q
    }

    /** 选中音乐库分类。 */
    fun onSectionSelect(section: LibrarySection) {
        _state.update { it.copy(selectedSection = section, selectedSongIds = emptySet()) }
    }

    fun onSortModeSelect(sortMode: LibrarySortMode) {
        _state.update { it.copy(sortMode = sortMode) }
    }

    fun toggleSelection(songId: Long) {
        _state.update { current ->
            val next = if (songId in current.selectedSongIds) {
                current.selectedSongIds - songId
            } else {
                current.selectedSongIds + songId
            }
            current.copy(selectedSongIds = next)
        }
    }

    fun clearSelection() {
        _state.update { it.copy(selectedSongIds = emptySet()) }
    }

    fun favoriteSelected() {
        val ids = _state.value.selectedSongIds
        if (ids.isEmpty()) return
        _state.update { it.copy(favorites = it.favorites + ids, selectedSongIds = emptySet()) }
        viewModelScope.launch {
            ids.forEach { repo.setFavorite(it, true) }
        }
    }

    fun removeSelected(deleteSourceFile: Boolean = false) {
        val ids = _state.value.selectedSongIds
        if (ids.isEmpty()) return
        val songs = ids.mapNotNull { id ->
            _state.value.songs.firstOrNull { it.id == id } ?: _state.value.playedOnlineSongs[id]
        }
        _state.update { current ->
            current.copy(
                songs = current.songs.filterNot { it.id in ids },
                favorites = current.favorites - ids,
                recentSongIds = current.recentSongIds - ids,
                playedOnlineSongs = current.playedOnlineSongs - ids,
                selectedSongIds = emptySet(),
            )
        }
        viewModelScope.launch {
            songs.forEach { publishOperationResult(repo.removeSong(it, deleteSourceFile)) }
        }
    }

    fun addManualAudioUris(uris: List<android.net.Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            publishOperationResult(repo.addManualAudioUris(uris))
            scanLocalMusic()
        }
    }

    /**
     * 切换某首歌的收藏状态（Req 5.11）。
     *
     * 实现为对合（involution）：连续调用两次回到原状态，便于 Property 3 验证。
     * 仅作用于 [LibraryUiState.favorites] 内存集合，不持久化（Req 5.12）。
     */
    fun toggleFavorite(songId: Long) {
        val nextFavorite = songId !in _state.value.favorites
        _state.update { current ->
            val next = if (nextFavorite) {
                current.favorites + songId
            } else {
                current.favorites - songId
            }
            current.copy(favorites = next)
        }
        viewModelScope.launch {
            repo.setFavorite(songId, nextFavorite)
        }
    }

    fun removeSong(songId: Long, deleteSourceFile: Boolean) {
        val song = _state.value.songs.firstOrNull { it.id == songId }
            ?: _state.value.playedOnlineSongs[songId]
            ?: return
        _state.update { current ->
            current.copy(
                songs = current.songs.filterNot { it.id == songId },
                favorites = current.favorites - songId,
                recentSongIds = current.recentSongIds - songId,
                playedOnlineSongs = current.playedOnlineSongs - songId,
            )
        }
        viewModelScope.launch {
            publishOperationResult(repo.removeSong(song, deleteSourceFile))
        }
    }

    fun renameSong(
        songId: Long,
        title: String,
        artist: String,
        renameSourceFile: Boolean = true,
        customFileName: String? = null,
    ) {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim().ifEmpty { "未知艺术家" }
        if (cleanTitle.isEmpty()) return
        val originalSong = _state.value.songs.firstOrNull { it.id == songId } ?: return

        _state.update { current ->
            current.copy(
                songs = current.songs.map { song ->
                    if (song.id == songId) {
                        song.copy(title = cleanTitle, artist = cleanArtist)
                    } else {
                        song
                    }
                },
            )
        }
        viewModelScope.launch {
            val result = repo.renameSong(originalSong, cleanTitle, cleanArtist, renameSourceFile, customFileName)
            publishOperationResult(result)
            if (result.success) {
                if (result.updatedSong != null) {
                    val updated = result.updatedSong
                    _state.update { current ->
                        current.copy(
                            songs = current.songs.map { song ->
                                if (song.id == songId) updated else song
                            },
                        )
                    }
                }
            } else {
                _state.update { current ->
                    current.copy(
                        songs = current.songs.map { song ->
                            if (song.id == songId) originalSong else song
                        },
                    )
                }
            }
        }
    }

    private fun refreshFavorites() {
        viewModelScope.launch {
            _state.update { it.copy(favorites = repo.getFavoriteSongIds()) }
        }
    }

    private fun publishOperationResult(result: MusicLibraryOperationResult) {
        if (result.success || result.message.isNullOrBlank()) return
        _state.update { it.copy(operationMessage = result.message) }
    }

    fun consumeOperationMessage() {
        _state.update { it.copy(operationMessage = null) }
    }
}
