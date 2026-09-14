package com.deckmusic.app.ui.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.deckmusic.app.data.model.Song
import com.deckmusic.app.data.model.isVipSong
import com.deckmusic.app.data.source.provider.OnlinePlatform
import com.deckmusic.app.data.source.provider.OnlinePlaylist
import com.deckmusic.app.data.source.provider.OnlinePlaylistDetail
import com.deckmusic.app.data.source.provider.OnlineProviderManager
import com.deckmusic.app.data.source.provider.account.OnlineAccountManager
import com.deckmusic.app.ui.player.PlayerViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject


import com.deckmusic.app.data.source.provider.OnlineArtist
import com.deckmusic.app.data.source.provider.OnlinePlaylistCategory

enum class ExploreTab(val label: String) {
    RECOMMEND("推荐"),
    EXPLORE("探索"),
}

data class ExploreUiState(
    val enabledPlatforms: List<OnlinePlatform> = listOf(OnlinePlatform.QQ),
    val selectedPlatform: OnlinePlatform = OnlinePlatform.QQ,
    val selectedTab: ExploreTab = ExploreTab.RECOMMEND,
    val isCurrentPlatformLoggedIn: Boolean = false,
    val currentPlatformUserName: String? = null,
    val isUserVip: Boolean = false,
    val hideVipSongs: Boolean = false,
    val dailySongs: List<Song> = emptyList(),
    val recommendPlaylists: List<OnlinePlaylist> = emptyList(),
    val toplists: List<OnlinePlaylist> = emptyList(),
    val squarePlaylists: List<OnlinePlaylist> = emptyList(),
    val playlistCategories: List<OnlinePlaylistCategory> = listOf(OnlinePlaylistCategory("10000000", "全部")),
    val selectedCategoryId: String = "10000000",
    val artists: List<OnlineArtist> = emptyList(),
    val mvList: List<Song> = emptyList(),
    val playlists: List<OnlinePlaylist> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val selectedPlaylistDetail: OnlinePlaylistDetail? = null,
    val isLoadingDetail: Boolean = false,
    val errorMessage: String? = null,
    val searchQuery: String = "",
    val searchResults: List<Song> = emptyList(),
    val isSearching: Boolean = false,
    val hasSearched: Boolean = false,
    val searchError: String? = null,
)

@HiltViewModel
class ExploreViewModel @Inject constructor(
    private val providerManager: OnlineProviderManager,
    private val accountManager: OnlineAccountManager,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExploreUiState())
    val uiState: StateFlow<ExploreUiState> = _uiState.asStateFlow()


    init {
        viewModelScope.launch {
            accountManager.accountsState.collect { accounts ->
                val enabled = OnlinePlatform.values().filter { platform ->
                    val acc = accounts[platform]
                    acc?.isEnabled == true && acc.scopes.contains("explore")
                }.ifEmpty {
                    listOf(OnlinePlatform.QQ)
                }

                val currentSelected = _uiState.value.selectedPlatform
                val newSelected = if (currentSelected in enabled) {
                    currentSelected
                } else if (OnlinePlatform.QQ in enabled) {
                    OnlinePlatform.QQ
                } else {
                    enabled.first()
                }

                val currentAcc = accounts[newSelected]
                val isLoggedIn = currentAcc?.isLoggedIn == true
                val isVip = currentAcc?.isVip == true
                val userName = currentAcc?.userName

                val selectionChanged = (newSelected != currentSelected) || (_uiState.value.enabledPlatforms != enabled)
                val loginChanged = (isLoggedIn != _uiState.value.isCurrentPlatformLoggedIn)
                val vipChanged = (isVip != _uiState.value.isUserVip)

                _uiState.update {
                    it.copy(
                        enabledPlatforms = enabled,
                        selectedPlatform = newSelected,
                        isCurrentPlatformLoggedIn = isLoggedIn,
                        isUserVip = isVip,
                        currentPlatformUserName = userName,
                    )
                }

                if (selectionChanged || loginChanged || vipChanged || _uiState.value.playlists.isEmpty()) {
                    loadPlatformContent(newSelected)
                }
            }
        }
    }

    fun selectPlatform(platform: OnlinePlatform) {
        if (_uiState.value.selectedPlatform == platform && _uiState.value.playlists.isNotEmpty()) return
        val acc = accountManager.getAccountState(platform)
        val isLoggedIn = acc.isLoggedIn
        val isVip = acc.isVip
        _uiState.update {
            it.copy(
                selectedPlatform = platform,
                isCurrentPlatformLoggedIn = isLoggedIn,
                isUserVip = isVip,
                currentPlatformUserName = acc.userName,
                selectedPlaylistDetail = null,
                searchQuery = "",
                searchResults = emptyList(),
                hasSearched = false,
                isSearching = false,
                searchError = null,
            )
        }
        loadPlatformContent(platform)
    }

    fun selectTab(tab: ExploreTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun search(query: String = _uiState.value.searchQuery) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSearching = true, searchError = null) }
            try {
                val results = providerManager.searchForPlatform(_uiState.value.selectedPlatform, trimmed)
                _uiState.update {
                    it.copy(
                        searchResults = results,
                        isSearching = false,
                        hasSearched = true,
                        searchError = if (results.isEmpty()) "未找到相关歌曲" else null,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSearching = false,
                        hasSearched = true,
                        searchError = "搜索失败: ${e.message}",
                    )
                }
            }
        }
    }

    fun clearSearch() {
        _uiState.update {
            it.copy(
                searchQuery = "",
                searchResults = emptyList(),
                isSearching = false,
                hasSearched = false,
                searchError = null,
            )
        }
    }

    fun setHideVipSongs(hide: Boolean) {
        _uiState.update { it.copy(hideVipSongs = hide) }
    }

    fun toggleUserVip(isVip: Boolean) {
        accountManager.setAccountVip(_uiState.value.selectedPlatform, isVip)
    }

    fun playSearchResult(song: Song, playerViewModel: PlayerViewModel) {
        if (!_uiState.value.isUserVip && song.isVipSong()) {
            return
        }
        val rawResults = _uiState.value.searchResults
        val isUserVip = _uiState.value.isUserVip
        val playableResults = if (isUserVip) {
            rawResults
        } else {
            rawResults.filter { !it.isVipSong() }
        }
        val list = playableResults.ifEmpty { listOf(song) }
        val index = list.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
        playerViewModel.playFromQueue(list, index)
    }

    fun playAllSearchResults(playerViewModel: PlayerViewModel) {
        val rawResults = _uiState.value.searchResults
        val isUserVip = _uiState.value.isUserVip
        val playableResults = if (isUserVip) {
            rawResults
        } else {
            rawResults.filter { !it.isVipSong() }
        }
        if (playableResults.isNotEmpty()) {
            playerViewModel.playFromQueue(playableResults, 0)
        }
    }

    fun playAllDailySongs(playerViewModel: PlayerViewModel) {
        val list = _uiState.value.dailySongs
        if (list.isNotEmpty()) {
            playerViewModel.playFromQueue(list, 0)
        }
    }

    fun playAllMvs(playerViewModel: PlayerViewModel) {
        val list = _uiState.value.mvList
        if (list.isNotEmpty()) {
            playerViewModel.playFromQueue(list, 0)
        }
    }

    private var squarePage: Int = 1

    fun refresh() {
        squarePage = (squarePage % 5) + 1
        loadPlatformContent(_uiState.value.selectedPlatform, isPullRefresh = true)
    }

    fun onLoginSuccess(cookiesJson: String) {
        accountManager.login(_uiState.value.selectedPlatform, cookiesJson)
    }

    fun selectPlaylistCategory(categoryId: String) {
        if (_uiState.value.selectedCategoryId == categoryId) return
        squarePage = 1
        _uiState.update { it.copy(selectedCategoryId = categoryId) }
        viewModelScope.launch {
            val square = runCatching {
                providerManager.fetchPlaylistSquare(_uiState.value.selectedPlatform, categoryId = categoryId, page = 1)
            }.getOrDefault(emptyList())
            _uiState.update { it.copy(squarePlaylists = square) }
        }
    }

    private fun loadPlatformContent(platform: OnlinePlatform, isPullRefresh: Boolean = false) {
        viewModelScope.launch {
            if (isPullRefresh) {
                _uiState.update { it.copy(isRefreshing = true) }
            } else {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            }
            try {
                val currentSquarePage = if (isPullRefresh) squarePage else 1
                val categoriesDef = async { runCatching { providerManager.fetchPlaylistCategories(platform) }.getOrDefault(listOf(OnlinePlaylistCategory("10000000", "全部"))) }
                val toplistsDef = async { runCatching { providerManager.fetchPlaylistsForPlatform(platform) }.getOrDefault(emptyList()) }
                val dailyDef = async { runCatching { providerManager.fetchDailySongs(platform) }.getOrDefault(emptyList()) }
                val recPlaylistsDef = async { runCatching { providerManager.fetchRecommendPlaylists(platform, refresh = isPullRefresh) }.getOrDefault(emptyList()) }
                val squareDef = async { runCatching { providerManager.fetchPlaylistSquare(platform, categoryId = _uiState.value.selectedCategoryId, page = currentSquarePage) }.getOrDefault(emptyList()) }
                val artistsDef = async { runCatching { providerManager.fetchArtistSquare(platform) }.getOrDefault(emptyList()) }
                val mvDef = async { runCatching { providerManager.fetchMvSquare(platform) }.getOrDefault(emptyList()) }

                val categories = categoriesDef.await()
                val toplists = toplistsDef.await()
                val daily = dailyDef.await()
                val recPlaylists = recPlaylistsDef.await()
                val square = squareDef.await()
                val artists = artistsDef.await()
                val mvs = mvDef.await()

                _uiState.update {
                    it.copy(
                        playlistCategories = categories,
                        toplists = toplists,
                        dailySongs = daily,
                        recommendPlaylists = recPlaylists,
                        squarePlaylists = square,
                        artists = artists,
                        mvList = mvs,
                        playlists = toplists,
                        isLoading = false,
                        isRefreshing = false,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, isRefreshing = false, errorMessage = e.message)
                }
            }
        }
    }

    fun openPlaylist(playlist: OnlinePlaylist) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingDetail = true, selectedPlaylistDetail = null) }
            try {
                val detail = providerManager.fetchPlaylistDetail(playlist)
                if (detail == null || detail.songs.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            isLoadingDetail = false,
                            errorMessage = "暂未获取到歌单曲目，请稍后重试",
                        )
                    }
                } else {
                    _uiState.update { it.copy(selectedPlaylistDetail = detail, isLoadingDetail = false) }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoadingDetail = false, errorMessage = "打开歌单失败: ${e.message}") }
            }
        }
    }

    fun clearErrorMessage() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun closePlaylistDetail() {
        _uiState.update { it.copy(selectedPlaylistDetail = null) }
    }

    fun playSong(song: Song, playerViewModel: PlayerViewModel) {
        val detail = _uiState.value.selectedPlaylistDetail
        val list = detail?.songs?.ifEmpty { listOf(song) } ?: listOf(song)
        val index = list.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
        playerViewModel.playFromQueue(list, index)
    }

    fun playAll(playerViewModel: PlayerViewModel) {
        val detail = _uiState.value.selectedPlaylistDetail ?: return
        if (detail.songs.isNotEmpty()) {
            playerViewModel.playFromQueue(detail.songs, 0)
        }
    }
}


