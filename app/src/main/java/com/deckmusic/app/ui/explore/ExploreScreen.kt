package com.deckmusic.app.ui.explore

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.ui.draw.alpha
import com.deckmusic.app.data.model.isVipSong
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import com.deckmusic.app.data.source.provider.OnlineArtist
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.FilledTonalButton
import com.deckmusic.app.data.source.provider.OnlinePlaylistCategory
import androidx.compose.material3.AlertDialog
import coil.request.ImageRequest
import com.deckmusic.app.ui.components.AppSingleChoiceTextButtonGroup
import com.deckmusic.app.ui.components.rememberMiniPlayerContainerColor


import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import com.deckmusic.app.data.model.Song
import com.deckmusic.app.data.source.provider.OnlinePlatform
import com.deckmusic.app.data.source.provider.OnlinePlaylist
import com.deckmusic.app.data.source.provider.OnlinePlaylistDetail
import com.deckmusic.app.ui.login.ProviderWebLoginActivity
import com.deckmusic.app.ui.player.PlayerViewModel
import com.deckmusic.app.util.formatMmSs

/**
 * 发现广场页面 (Explore Screen)
 * 支持根据设置动态显示开启的音源 Tab（开启哪个显示哪个，默认仅 QQ 音乐）。
 * 未登录时优雅展示未登录提示卡片与一键登录。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    playerViewModel: PlayerViewModel,
    modifier: Modifier = Modifier,
    viewModel: ExploreViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val playerState by playerViewModel.state.collectAsStateWithLifecycle()
    val dynamicSelectedColor = rememberMiniPlayerContainerColor(
        albumArtUri = playerState.currentSong?.albumArtUri,
        fallback = MaterialTheme.colorScheme.primary,
    )
    val context = LocalContext.current
    var showManualCookieDialog by remember { mutableStateOf(false) }
    var activeMoreSection by remember { mutableStateOf<ExploreMoreSection?>(null) }
    val pagerState = rememberPagerState(
        initialPage = state.selectedTab.ordinal.coerceIn(0, ExploreTab.values().lastIndex),
        pageCount = { ExploreTab.values().size },
    )
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(pagerState.currentPage) {
        val tab = ExploreTab.values()[pagerState.currentPage]
        if (state.selectedTab != tab) {
            viewModel.selectTab(tab)
        }
    }
    LaunchedEffect(state.selectedTab) {
        if (pagerState.currentPage != state.selectedTab.ordinal) {
            pagerState.animateScrollToPage(state.selectedTab.ordinal)
        }
    }



    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            viewModel.clearErrorMessage()
        }
    }

    val webLoginLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val cookiesJson = result.data?.getStringExtra(ProviderWebLoginActivity.EXTRA_COOKIES_JSON)
            val sessionId = result.data?.getStringExtra(ProviderWebLoginActivity.EXTRA_SESSION_ID)
            if (!sessionId.isNullOrBlank()) {
                com.deckmusic.app.data.source.provider.account.QQLoginDiagnostics.setSessionId(sessionId)
            }
            if (!cookiesJson.isNullOrBlank()) {
                viewModel.onLoginSuccess(cookiesJson)
                Toast.makeText(context, "登录成功", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val isMoreSectionActive = activeMoreSection != null && !playerState.isFullPlayerExpanded
    val isSearchActive = (state.hasSearched || state.isSearching) && !playerState.isFullPlayerExpanded && !isMoreSectionActive && state.selectedPlaylistDetail == null

    BackHandler(enabled = isMoreSectionActive) {
        android.util.Log.d("Navigation", "[Navigation] ExploreScreen POP: activeMoreSection -> root")
        activeMoreSection = null
    }

    BackHandler(enabled = isSearchActive) {
        android.util.Log.d("Navigation", "[Navigation] ExploreScreen POP: clearSearch -> root")
        viewModel.clearSearch()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(top = 16.dp),
    ) {
        // 音源平台切换 Tab：开启哪个才显示哪个，只有 1 个时自动隐藏多余 tab 栏
        if (state.enabledPlatforms.size > 1) {
            PlatformSelectorRow(
                platforms = state.enabledPlatforms,
                selectedPlatform = state.selectedPlatform,
                onSelectPlatform = viewModel::selectPlatform,
                selectedColor = dynamicSelectedColor,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(10.dp))
        }

        // 搜索输入框 (Serene 风格胶囊搜索栏)
        ExploreSearchBar(
            query = state.searchQuery,
            onQueryChange = viewModel::onSearchQueryChange,
            onSearch = { viewModel.search() },
            onClear = viewModel::clearSearch,
            placeholder = "搜索 ${state.selectedPlatform.displayName} 歌曲、歌手、专辑...",
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        )

        Spacer(modifier = Modifier.height(10.dp))

        // 二级分类专区胶囊式分段选择器 (推荐、探索)
        if (!state.hasSearched && !state.isSearching && activeMoreSection == null) {
            ExploreSegmentedTabs(
                selectedTab = state.selectedTab,
                onSelectTab = { tab ->
                    viewModel.selectTab(tab)
                    coroutineScope.launch {
                        pagerState.animateScrollToPage(tab.ordinal)
                    }
                },
                selectedColor = dynamicSelectedColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        // 内容区 (带下滑手势刷新)
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.refresh() },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            if (state.hasSearched || state.isSearching) {
                SearchResultsView(
                    results = state.searchResults,
                    isSearching = state.isSearching,
                    errorMessage = state.searchError,
                    isUserVip = state.isUserVip,
                    hideVipSongs = state.hideVipSongs,
                    onToggleHideVip = { viewModel.setHideVipSongs(!state.hideVipSongs) },
                    onPlaySong = { song -> viewModel.playSearchResult(song, playerViewModel) },
                    onPlayAll = { viewModel.playAllSearchResults(playerViewModel) },
                    onBackToToplists = viewModel::clearSearch,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (state.isLoading && !state.isRefreshing) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = MaterialTheme.colorScheme.primary,
                )
            } else if (activeMoreSection != null) {
                ExploreMoreDetailView(
                    section = activeMoreSection!!,
                    state = state,
                    playerViewModel = playerViewModel,
                    viewModel = viewModel,
                    onBack = { activeMoreSection = null },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    when (ExploreTab.values()[page]) {
                        ExploreTab.RECOMMEND -> {
                            RecommendTabPage(
                                dailySongs = state.dailySongs,
                                recommendPlaylists = state.recommendPlaylists,
                                isLoggedIn = state.isCurrentPlatformLoggedIn,
                                onLoginClick = {
                                    webLoginLauncher.launch(
                                        ProviderWebLoginActivity.createIntent(context, state.selectedPlatform),
                                    )
                                },
                                onPlaySong = { song -> viewModel.playSong(song, playerViewModel) },
                                onOpenPlaylist = viewModel::openPlaylist,
                                onMoreDailyClick = { activeMoreSection = ExploreMoreSection.DAILY_SONGS },
                                onMorePlaylistsClick = { activeMoreSection = ExploreMoreSection.RECOMMEND_PLAYLISTS },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        ExploreTab.EXPLORE -> {
                            ExploreTabPage(
                                toplists = state.toplists.ifEmpty { state.playlists },
                                squarePlaylists = state.squarePlaylists.ifEmpty { state.playlists },
                                categories = state.playlistCategories,
                                selectedCategoryId = state.selectedCategoryId,
                                onSelectCategory = viewModel::selectPlaylistCategory,
                                artists = state.artists,
                                onOpenPlaylist = viewModel::openPlaylist,
                                onArtistClick = { artist ->
                                    viewModel.onSearchQueryChange(artist.name)
                                    viewModel.search(artist.name)
                                },
                                onMoreToplistsClick = { activeMoreSection = ExploreMoreSection.TOPLISTS },
                                onMoreSquareClick = { activeMoreSection = ExploreMoreSection.PLAYLIST_SQUARE },
                                onMoreArtistsClick = { activeMoreSection = ExploreMoreSection.ARTISTS },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }


        }
    }



    // 手动输入 Cookie 弹窗
    if (showManualCookieDialog) {
        var cookieInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showManualCookieDialog = false },
            title = { Text("输入 ${state.selectedPlatform.displayName} 凭证") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "支持直接粘贴包含 Cookie 的 JSON 或 Key=Value 格式字符串：",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = cookieInput,
                        onValueChange = { cookieInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3,
                        placeholder = { Text("在此粘贴 Cookie 或凭证 JSON...") },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (cookieInput.isNotBlank()) {
                            viewModel.onLoginSuccess(cookieInput)
                            Toast.makeText(context, "凭证已保存", Toast.LENGTH_SHORT).show()
                            showManualCookieDialog = false
                        }
                    },
                ) {
                    Text("保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { showManualCookieDialog = false }) {
                    Text("取消")
                }
            },
        )
    }

    // 歌单曲目详情 Bottom Sheet
    // 当全屏播放器展开时，临时卸载该 Dialog 视图，避免独立 DialogWindow 拦截并抢占系统/手势返回事件导致歌单状态在底层被暗中销毁。
    // 收起播放器时，若 selectedPlaylistDetail 仍在，BottomSheet 立即无缝复显。
    val isPlaylistDetailVisible = (state.selectedPlaylistDetail != null || state.isLoadingDetail) && !playerState.isFullPlayerExpanded
    if (isPlaylistDetailVisible) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                android.util.Log.d("Navigation", "[Navigation] ExploreScreen POP: closePlaylistDetail -> root")
                viewModel.closePlaylistDetail()
            },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        ) {
            if (state.isLoadingDetail) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            } else state.selectedPlaylistDetail?.let { detail ->
                PlaylistDetailContent(
                    detail = detail,
                    onPlaySong = { song -> viewModel.playSong(song, playerViewModel) },
                    onPlayAll = { viewModel.playAll(playerViewModel) },
                )
            }
        }
    }
}

/**
 * 优雅未登录状态引导卡片
 */
@Composable
private fun ExploreNotLoggedInView(
    platform: OnlinePlatform,
    onLoginClick: () -> Unit,
    onInputCookieClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
            shape = RoundedCornerShape(24.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.AccountCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(36.dp),
                    )
                }

                Text(
                    text = "未登录 ${platform.displayName}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Text(
                    text = "登录官方账号后，即可实时探索 ${platform.displayName} 的官方热门榜单、个性化推荐歌单与高品质音源。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    lineHeight = 22.sp,
                )

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = onLoginClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    shape = RoundedCornerShape(24.dp),
                ) {
                    Text(
                        text = "登录 ${platform.displayName} 账号",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }

                OutlinedButton(
                    onClick = onInputCookieClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                    shape = RoundedCornerShape(22.dp),
                ) {
                    Text(
                        text = "导入 / 粘贴凭证",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlatformSelectorRow(
    platforms: List<OnlinePlatform>,
    selectedPlatform: OnlinePlatform,
    onSelectPlatform: (OnlinePlatform) -> Unit,
    modifier: Modifier = Modifier,
    selectedColor: Color = MaterialTheme.colorScheme.primary,
) {
    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        platforms.forEach { platform ->
            val isSelected = platform == selectedPlatform
            FilterChip(
                selected = isSelected,
                onClick = { onSelectPlatform(platform) },
                label = {
                    Text(
                        text = platform.displayName,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Normal,
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = selectedColor,
                    selectedLabelColor = Color.Black,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                shape = RoundedCornerShape(12.dp),
            )
        }
    }
}

@Composable
fun rememberCoverImageRequest(data: Any?): ImageRequest? {
    val context = LocalContext.current
    if (data == null) return null
    return remember(data) {
        ImageRequest.Builder(context)
            .data(data)
            .addHeader("Referer", "https://y.qq.com/")
            .addHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            .crossfade(true)
            .build()
    }
}

@Composable
private fun PlaylistCard(
    playlist: OnlinePlaylist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() <= 0.5f
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (isDark) MaterialTheme.colorScheme.surfaceContainerHigh else Color.White,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isDark) 0.dp else 1.5.dp),
        border = if (isDark) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                val coverRequest = rememberCoverImageRequest(playlist.coverUrl)
                if (coverRequest != null) {
                    SubcomposeAsyncImage(
                        model = coverRequest,
                        contentDescription = playlist.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        loading = {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                            }
                        },
                        error = {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.MusicNote,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                }

                // 平台角标
                Surface(
                    shape = RoundedCornerShape(bottomEnd = 8.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.88f),
                    modifier = Modifier.align(Alignment.TopStart),
                ) {
                    Text(
                        text = playlist.platform.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = playlist.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!playlist.description.isNullOrBlank()) {
                    Text(
                        text = playlist.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaylistDetailContent(
    detail: OnlinePlaylistDetail,
    onPlaySong: (Song) -> Unit,
    onPlayAll: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        // 头部信息
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = detail.playlist.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${detail.playlist.platform.displayName} · 共 ${detail.songs.size} 首歌曲",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (detail.songs.isNotEmpty()) {
                FilledTonalButton(
                    onClick = onPlayAll,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "播放全部",
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("播放全部", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        // 歌曲列表
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .height(440.dp),
            contentPadding = PaddingValues(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            itemsIndexed(detail.songs, key = { _, s -> s.id }) { index, song ->
                SongRowItem(
                    index = index + 1,
                    song = song,
                    onClick = { onPlaySong(song) },
                )
            }
        }
    }
}

@Composable
private fun SongRowItem(
    index: Int,
    song: Song,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isVip: Boolean = song.isVipSong(),
    isPlayable: Boolean = true,
    onVipClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val actualPlayable = isPlayable
    val actualVipClick = onVipClick ?: {
        Toast.makeText(context, "该歌曲为 VIP 专享，开通或登录 VIP 账号后可收听", Toast.LENGTH_SHORT).show()
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable {
                if (actualPlayable) onClick() else actualVipClick()
            }
            .padding(vertical = 6.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "$index",
            style = MaterialTheme.typography.labelMedium,
            color = if (actualPlayable) {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
            },
            modifier = Modifier.width(28.dp),
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.width(4.dp))

        // 封面缩略图
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .then(if (!actualPlayable) Modifier.alpha(0.45f) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            val imageRequest = rememberCoverImageRequest(song.albumArtUri)
            if (imageRequest != null) {
                SubcomposeAsyncImage(
                    model = imageRequest,
                    contentDescription = song.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    error = {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                )
            } else {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (actualPlayable) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isVip) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (actualPlayable) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)
                            )
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = "VIP",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = if (actualPlayable) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        )
                    }
                }
            }
            Text(
                text = listOfNotNull(song.artist.takeIf { it.isNotBlank() }, song.album.takeIf { it.isNotBlank() })
                    .joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = if (actualPlayable) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.width(6.dp))

        if (song.durationMs > 0) {
            Text(
                text = formatMmSs(song.durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (actualPlayable) 0.6f else 0.35f),
                modifier = Modifier.padding(end = 4.dp),
            )
        }

        IconButton(
            onClick = {
                if (actualPlayable) onClick() else actualVipClick()
            },
            modifier = Modifier.size(32.dp),
        ) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = if (actualPlayable) "播放" else "VIP专享",
                tint = if (actualPlayable) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f)
                },
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * 搜索结果列表展示区
 */
@Composable
private fun SearchResultsView(
    results: List<Song>,
    isSearching: Boolean,
    errorMessage: String?,
    isUserVip: Boolean,
    hideVipSongs: Boolean,
    onToggleHideVip: () -> Unit,
    onPlaySong: (Song) -> Unit,
    onPlayAll: () -> Unit,
    onBackToToplists: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (isSearching) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator(
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp),
                )
                Text(
                    text = "正在全网检索音源...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }

    if (!errorMessage.isNullOrBlank() && results.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = 24.dp),
            ) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                OutlinedButton(onClick = onBackToToplists) {
                    Text("返回推荐列表")
                }
            }
        }
        return
    }

    val context = LocalContext.current
    val vipCount = remember(results) { results.count { it.isVipSong() } }
    val displayedResults = remember(results, isUserVip, hideVipSongs) {
        if (!isUserVip && hideVipSongs) {
            results.filter { !it.isVipSong() }
        } else {
            results
        }
    }

    if (results.isNotEmpty() && displayedResults.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = 24.dp),
            ) {
                Text(
                    text = "搜索到的 ${results.size} 首歌曲均为 VIP 专享，已根据设置默认隐藏。\n点击下方按钮可展开置灰查看。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = onToggleHideVip) {
                        Text("显示置灰歌曲")
                    }
                    OutlinedButton(onClick = onBackToToplists) {
                        Text("返回推荐列表")
                    }
                }
            }
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (!isUserVip && hideVipSongs && vipCount > 0) {
                    "搜索结果 (${displayedResults.size}首/已隐藏${vipCount}首VIP)"
                } else {
                    "搜索结果 (${displayedResults.size} 首)"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!isUserVip && vipCount > 0) {
                    Text(
                        text = if (hideVipSongs) "显示置灰" else "仅看免费",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                            .clickable(onClick = onToggleHideVip)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }

                if (displayedResults.isNotEmpty()) {
                    Text(
                        text = "全部播放",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clickable(onClick = onPlayAll)
                            .padding(vertical = 4.dp, horizontal = 4.dp),
                    )
                }

                Text(
                    text = "返回榜单",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onBackToToplists,
                        )
                        .padding(vertical = 4.dp, horizontal = 4.dp),
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.outlineVariantColor().copy(alpha = 0.4f))

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(top = 8.dp, bottom = 164.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            itemsIndexed(displayedResults, key = { _, s -> s.id }) { index, song ->
                val isVip = song.isVipSong()
                val isPlayable = isUserVip || !isVip
                SongRowItem(
                    index = index + 1,
                    song = song,
                    isVip = isVip,
                    isPlayable = isPlayable,
                    onClick = { onPlaySong(song) },
                    onVipClick = {
                        Toast.makeText(context, "该歌曲为 VIP 专享，开通或登录 VIP 账号后可收听", Toast.LENGTH_SHORT).show()
                    },
                )
            }
            item {
                Spacer(modifier = Modifier.height(88.dp))
            }
        }
    }
}

/**
 * Serene 风格胶囊搜索条
 */
@Composable
private fun ExploreSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onClear: () -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() <= 0.5f
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .shadow(if (isDark) 0.dp else 1.dp, RoundedCornerShape(25.dp))
            .clip(RoundedCornerShape(25.dp))
            .background(if (isDark) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f) else Color.White)
            .then(
                if (isDark) Modifier
                else Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(25.dp))
            )
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "搜索",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp),
            )

            Spacer(modifier = Modifier.width(12.dp))

            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = TextStyle(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 15.sp,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        imeAction = ImeAction.Search,
                    ),
                    keyboardActions = KeyboardActions(
                        onSearch = { onSearch() },
                    ),
                )
            }

            if (query.isNotEmpty()) {
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "清除",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MaterialTheme.outlineVariantColor(): Color =
    colorScheme.outlineVariant

enum class ExploreMoreSection(val title: String) {
    DAILY_SONGS("今日推荐"),
    RECOMMEND_PLAYLISTS("推荐歌单"),
    TOPLISTS("官方排行榜"),
    PLAYLIST_SQUARE("歌单广场"),
    ARTISTS("歌手广场"),
}

@Composable
private fun ExploreSegmentedTabs(
    selectedTab: ExploreTab,
    onSelectTab: (ExploreTab) -> Unit,
    modifier: Modifier = Modifier,
    selectedColor: Color = MaterialTheme.colorScheme.primary,
) {
    val tabs = remember { ExploreTab.values().toList() }
    AppSingleChoiceTextButtonGroup(
        items = tabs,
        selectedItem = selectedTab,
        onItemSelected = onSelectTab,
        itemLabel = { it.label },
        selectedColor = selectedColor,
        fillMaxWidthEvenly = true,
        scrollable = false,
        modifier = modifier.fillMaxWidth(),
    )
}


@Composable
private fun SectionHeader(
    title: String,
    subtitle: String? = null,
    onMoreClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f, fill = false)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            trailingContent?.invoke()

            if (onMoreClick != null) {
                TextButton(
                    onClick = onMoreClick,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "查看更多",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                    )
                    Icon(
                        imageVector = Icons.Filled.ChevronRight,
                        contentDescription = "查看更多",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ArtistItem(
    artist: OnlineArtist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            val coverReq = rememberCoverImageRequest(artist.avatarUrl)
            if (coverReq != null) {
                SubcomposeAsyncImage(
                    model = coverReq,
                    contentDescription = artist.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    error = {
                        Icon(
                            imageVector = Icons.Default.AccountCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp),
                        )
                    },
                )
            } else {
                Icon(
                    imageVector = Icons.Default.AccountCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(36.dp),
                )
            }
        }

        Text(
            text = artist.name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(76.dp),
        )
    }
}

@Composable
private fun RecommendTabPage(
    dailySongs: List<Song>,
    recommendPlaylists: List<OnlinePlaylist>,
    isLoggedIn: Boolean = true,
    onLoginClick: () -> Unit = {},
    onPlaySong: (Song) -> Unit,
    onOpenPlaylist: (OnlinePlaylist) -> Unit,
    onMoreDailyClick: () -> Unit,
    onMorePlaylistsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 164.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 未登录提示条
        if (!isLoggedIn) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onLoginClick),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    ),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "登录官方账号",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "解锁专属每日推荐、我喜欢与个人云端歌单",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        FilledTonalButton(
                            onClick = onLoginClick,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text("去登录", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // 1. 今日推荐板块 (竖着的结构)
        if (dailySongs.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "今日推荐",
                    subtitle = if (isLoggedIn) "专属为你定制的每日推荐曲目" else "精选新歌与热门金曲 (登录后解锁专属推荐)",
                    onMoreClick = onMoreDailyClick,
                )
            }

            itemsIndexed(dailySongs.take(8), key = { _, s -> "daily_${s.id}" }) { index, song ->
                SongRowItem(
                    index = index + 1,
                    song = song,
                    onClick = { onPlaySong(song) },
                )
            }

            item {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
        }

        // 2. 推荐歌单板块
        if (recommendPlaylists.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "推荐歌单",
                    subtitle = "为你量身定制的精选好歌单",
                    onMoreClick = onMorePlaylistsClick,
                )
            }

            val chunked = recommendPlaylists.take(6).chunked(2)
            items(chunked) { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    pair.forEach { playlist ->
                        Box(modifier = Modifier.weight(1f)) {
                            PlaylistCard(
                                playlist = playlist,
                                onClick = { onOpenPlaylist(playlist) },
                            )
                        }
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(88.dp))
        }
    }
}

@Composable
private fun ExploreTabPage(
    toplists: List<OnlinePlaylist>,
    squarePlaylists: List<OnlinePlaylist>,
    categories: List<OnlinePlaylistCategory> = emptyList(),
    selectedCategoryId: String = "10000000",
    onSelectCategory: (String) -> Unit = {},
    artists: List<OnlineArtist>,
    onOpenPlaylist: (OnlinePlaylist) -> Unit,
    onArtistClick: (OnlineArtist) -> Unit,
    onMoreToplistsClick: () -> Unit,
    onMoreSquareClick: () -> Unit,
    onMoreArtistsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 164.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. 排行榜板块 (左标题 + 右查看更多)
        if (toplists.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "排行榜",
                    subtitle = "官方权威热门排行指标",
                    onMoreClick = onMoreToplistsClick,
                )
            }

            val chunkedToplists = toplists.take(4).chunked(2)
            items(chunkedToplists) { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    pair.forEach { playlist ->
                        Box(modifier = Modifier.weight(1f)) {
                            PlaylistCard(
                                playlist = playlist,
                                onClick = { onOpenPlaylist(playlist) },
                            )
                        }
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            item {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
        }

        // 2. 歌单广场板块 (左标题 + 右查看更多)
        if (squarePlaylists.isNotEmpty() || categories.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "歌单广场",
                    subtitle = "全网达人精选主题歌单",
                    onMoreClick = onMoreSquareClick,
                )
            }

            if (categories.isNotEmpty()) {
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        items(categories) { cat ->
                            FilterChip(
                                selected = cat.id == selectedCategoryId,
                                onClick = { onSelectCategory(cat.id) },
                                label = { Text(cat.name, style = MaterialTheme.typography.labelSmall) },
                                shape = RoundedCornerShape(14.dp),
                            )
                        }
                    }
                }
            }

            val chunkedSquare = squarePlaylists.take(4).chunked(2)
            items(chunkedSquare) { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    pair.forEach { playlist ->
                        Box(modifier = Modifier.weight(1f)) {
                            PlaylistCard(
                                playlist = playlist,
                                onClick = { onOpenPlaylist(playlist) },
                            )
                        }
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            item {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
        }

        // 3. 歌手广场板块 (左标题 + 右查看更多)
        if (artists.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "歌手广场",
                    subtitle = "人气歌手与实力唱将",
                    onMoreClick = onMoreArtistsClick,
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    artists.take(12).forEach { artist ->
                        ArtistItem(
                            artist = artist,
                            onClick = { onArtistClick(artist) },
                        )
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(88.dp))
        }
    }
}

@Composable
private fun ExploreMoreDetailView(
    section: ExploreMoreSection,
    state: ExploreUiState,
    playerViewModel: PlayerViewModel,
    viewModel: ExploreViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.Filled.ChevronLeft,
                    contentDescription = "返回",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                text = section.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { viewModel.refresh() }) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "刷新换批",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }

        when (section) {
            ExploreMoreSection.DAILY_SONGS -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 164.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    itemsIndexed(state.dailySongs, key = { _, s -> "more_daily_${s.id}" }) { index, song ->
                        SongRowItem(
                            index = index + 1,
                            song = song,
                            onClick = { viewModel.playSong(song, playerViewModel) },
                        )
                    }
                    item {
                        Spacer(modifier = Modifier.height(88.dp))
                    }
                }
            }
            ExploreMoreSection.RECOMMEND_PLAYLISTS -> {
                PlaylistsGridView(
                    playlists = state.recommendPlaylists,
                    onOpenPlaylist = viewModel::openPlaylist,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            ExploreMoreSection.TOPLISTS -> {
                PlaylistsGridView(
                    playlists = state.toplists.ifEmpty { state.playlists },
                    onOpenPlaylist = viewModel::openPlaylist,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            ExploreMoreSection.PLAYLIST_SQUARE -> {
                PlaylistsGridView(
                    playlists = state.squarePlaylists.ifEmpty { state.playlists },
                    onOpenPlaylist = viewModel::openPlaylist,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            ExploreMoreSection.ARTISTS -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(state.artists, key = { it.id }) { artist ->
                        ArtistItem(
                            artist = artist,
                            onClick = {
                                viewModel.onSearchQueryChange(artist.name)
                                viewModel.search(artist.name)
                            },
                        )
                    }
                    item {
                        Spacer(modifier = Modifier.height(88.dp))
                    }
                }
            }
        }
    }
}


@Composable
private fun PlaylistsGridView(
    playlists: List<OnlinePlaylist>,
    onOpenPlaylist: (OnlinePlaylist) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (playlists.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "正在加载精选内容...",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier,
    ) {
        items(playlists, key = { it.id }) { playlist ->
            PlaylistCard(
                playlist = playlist,
                onClick = { onOpenPlaylist(playlist) },
            )
        }
        item {
            Spacer(modifier = Modifier.height(88.dp))
        }
    }
}

@Composable
private fun MvSquareSectionView(
    mvList: List<Song>,
    onPlayMv: (Song) -> Unit,
    onPlayAllMvs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (mvList.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "正在加载 MV 视频...",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 164.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MV 广场 · 热门音乐视频",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "官方精选高清音视频，即点即播",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (mvList.isNotEmpty()) {
                    Button(
                        onClick = onPlayAllMvs,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = "播放全部", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        items(mvList, key = { it.id }) { song ->
            MvCard(
                song = song,
                onClick = { onPlayMv(song) },
            )
        }

        item {
            Spacer(modifier = Modifier.height(88.dp))
        }
    }
}

@Composable
private fun MvCard(
    song: Song,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() <= 0.5f
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (isDark) MaterialTheme.colorScheme.surfaceContainerHigh else Color.White,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isDark) 0.dp else 1.5.dp),
        border = if (isDark) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(16.dp),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                val coverRequest = rememberCoverImageRequest(song.albumArtUri)
                if (coverRequest != null) {
                    SubcomposeAsyncImage(
                        model = coverRequest,
                        contentDescription = song.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        loading = {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                            }
                        },
                        error = {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                        },
                    )
                }

                // MV 标签
                Surface(
                    shape = RoundedCornerShape(bottomEnd = 8.dp),
                    color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.92f),
                    modifier = Modifier.align(Alignment.TopStart),
                ) {
                    Text(
                        text = "MV",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onTertiary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }

                // 播放指示图标
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                        .align(Alignment.Center),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "播放",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp),
                    )
                }

                // 时长显示
                if (song.durationMs > 0) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 8.dp),
                        color = Color.Black.copy(alpha = 0.72f),
                        modifier = Modifier.align(Alignment.BottomEnd),
                    ) {
                        Text(
                            text = formatMmSs(song.durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = song.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}


