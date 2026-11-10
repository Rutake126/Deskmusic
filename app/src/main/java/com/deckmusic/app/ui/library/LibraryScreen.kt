package com.deckmusic.app.ui.library

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Person
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import com.deckmusic.app.ui.components.AppActionIconButtonGroup
import com.deckmusic.app.ui.components.AppIconButtonData
import com.deckmusic.app.ui.components.AppSingleChoiceTextButtonGroup
import com.deckmusic.app.ui.components.LiquidGlassSegmentedTabs
import com.styropyr0.prismal.PrismalBackdrop
import com.styropyr0.prismal.sources.emptyGlassSource
import com.deckmusic.app.ui.components.rememberMiniPlayerContainerColor
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import com.deckmusic.app.R
import com.deckmusic.app.data.model.Song
import com.deckmusic.app.permission.AudioPermissionState
import com.deckmusic.app.util.FileNameUtils
import com.deckmusic.app.util.SongMetadataParser
import com.deckmusic.app.util.StoragePermissionUtils
import com.deckmusic.app.permission.PermissionHandler
import com.deckmusic.app.permission.rememberAudioPermissionState

/**
 * 音乐库页面（Library_Screen）。
 *
 * 自上而下：
 * 1. 顶部搜索框（占位符 `search_placeholder`，Req 5.1）。
 * 2. 四个库分类（歌曲 / 文件夹 / 艺术家 / 专辑）；选中标签以主题强调色填充。
 * 4. 歌曲列表使用 [LazyColumn] 渲染，[rememberLazyListState] 保证路由切换返回
 *    时滚动位置被保留（Req 5.6、14.6）。
 *
 * 权限处理：
 * - 通过 [rememberAudioPermissionState] 获取当前授权态。首次进入或未授权时弹出
 *   系统权限请求（Req 2.4）；用户授予后调用 [LibraryViewModel.onPermissionResult]，
 *   ViewModel 内部自动触发 [LibraryViewModel.scanLocalMusic]（Req 2.7）。
 * - 当未授权时，列表区域以空态视图替代，包含说明文案、"重新授权" 与 "前往设置"
 *   两个按钮（Req 2.8、2.9）。
 *
 * 列表为空（已授权但 MediaStore 返回空结果）时显示 `empty_no_local_music`
 * 文案（Req 3.7、3.8）。
 *
 * Requirements: 2.4, 2.7, 2.8, 2.9, 3.7, 3.8, 5.1, 5.2, 5.3, 5.4, 5.5, 5.6, 5.7,
 * 5.10, 5.11, 5.13, 14.6
 */
@Composable
fun LibraryScreen(
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = hiltViewModel(),
    playerViewModel: com.deckmusic.app.ui.player.PlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val visibleSongs by viewModel.visibleSongs.collectAsStateWithLifecycle()
    val playerState by playerViewModel.state.collectAsStateWithLifecycle()
    val dynamicSelectedColor = rememberMiniPlayerContainerColor(
        albumArtUri = playerState.currentSong?.albumArtUri,
        fallback = MaterialTheme.colorScheme.primary,
    )
    val isDark = MaterialTheme.colorScheme.background.luminance() <= 0.5f
    val pageBackground = if (isDark) MaterialTheme.colorScheme.background else Color.White
    var groupDetail by remember(state.selectedSection) { mutableStateOf<LibraryGroup?>(null) }
    var searchFocused by remember { mutableStateOf(false) }
    var isSearchActive by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    val isSearchMode = isSearchActive || state.searchInputQuery.isNotBlank() || state.searchQuery.isNotBlank()
    val recentSearches = remember { mutableStateListOf<String>() }
    val context = LocalContext.current
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        viewModel.addManualAudioUris(uris)
    }
    @Suppress("UNUSED_EXPRESSION")
    importLauncher

    // PermissionHandler 是无依赖的 stateless 工具类（@Inject constructor()），
    // 在 Compose 中通过 remember 持有一个实例足够，无需经 Hilt 实体点。
    val permissionHandler = remember { PermissionHandler() }
    val permissionState = rememberAudioPermissionState(
        handler = permissionHandler,
        onResult = { granted -> viewModel.onPermissionResult(granted) },
    )

    // 首次进入：若已授权则同步给 ViewModel 触发扫描；未授权时先展示空态，由用户主动触发授权。
    LaunchedEffect(permissionState.isGranted) {
        if (permissionState.isGranted) {
            viewModel.onPermissionResult(true)
        }
    }

    LaunchedEffect(isSearchActive) {
        if (isSearchActive) {
            try {
                searchFocusRequester.requestFocus()
            } catch (_: Exception) {}
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(state.operationMessage) {
        state.operationMessage?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            viewModel.consumeOperationMessage()
        }
    }

    val effectiveSearchQuery = if (state.searchQuery.isNotBlank()) state.searchQuery else state.searchInputQuery.trim()
    val localSearchResults = remember(state.songs, effectiveSearchQuery) {
        if (effectiveSearchQuery.isBlank()) emptyList()
        else state.songs.filter { song ->
            song.title.contains(effectiveSearchQuery, ignoreCase = true) ||
                song.artist.contains(effectiveSearchQuery, ignoreCase = true) ||
                song.album.contains(effectiveSearchQuery, ignoreCase = true)
        }
    }

    val searchDisplaySongs = remember(
        state.onlineSourceFilter,
        localSearchResults,
        state.onlineSearchResults,
    ) {
        when (state.onlineSourceFilter) {
            OnlineSourceFilter.ALL -> {
                // 搜索结果：如果本地歌曲有，则把本地歌曲放在全部的前面展示
                (localSearchResults + state.onlineSearchResults).distinctBy {
                    if (it.sourcePath.startsWith("online://")) it.sourcePath else "local_${it.id}"
                }
            }
            OnlineSourceFilter.LOCAL -> localSearchResults
            else -> {
                state.onlineSearchResults.filter {
                    it.sourcePath.contains("/${state.onlineSourceFilter.key}/")
                }
            }
        }
    }

    val hasSelection = state.selectedSongIds.isNotEmpty()
    val hasGroupDetail = groupDetail != null
    val isBackIntercepted = hasSelection || hasGroupDetail || isSearchMode

    BackHandler(enabled = isBackIntercepted) {
        android.util.Log.d(
            "Navigation",
            "[Navigation] LibraryScreen BACK_REQUEST hasSelection=$hasSelection, hasGroupDetail=$hasGroupDetail, isSearchMode=$isSearchMode"
        )
        when {
            hasSelection -> {
                android.util.Log.d("Navigation", "[Navigation] POP: clearSelection")
                viewModel.clearSelection()
            }
            hasGroupDetail -> {
                android.util.Log.d("Navigation", "[Navigation] POP: groupDetail '${groupDetail?.title}' -> root")
                groupDetail = null
            }
            isSearchMode -> {
                android.util.Log.d("Navigation", "[Navigation] POP: searchMode -> root")
                isSearchActive = false
                searchFocused = false
                viewModel.onSearchQueryChange("")
                viewModel.setOnlineSourceFilter(OnlineSourceFilter.ALL)
            }
        }
    }

    if (isSearchMode) {

        Column(
            modifier = modifier
                .fillMaxSize()
                .background(pageBackground)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            SearchBar(
                query = state.searchInputQuery,
                onQueryChange = { query ->
                    viewModel.onSearchQueryChange(query)
                    val clean = query.trim()
                    if (clean.length >= 2 && clean !in recentSearches) {
                        recentSearches.add(0, clean)
                        while (recentSearches.size > 5) recentSearches.removeLast()
                    }
                },
                onFocusChange = { searchFocused = it },
                onSearch = { query ->
                    val clean = query.trim()
                    viewModel.onSearchQueryChange(clean)
                    viewModel.triggerOnlineSearch(clean)
                },
                isSearchActive = true,
                focusRequester = searchFocusRequester,
                onBackClick = {
                    isSearchActive = false
                    searchFocused = false
                    viewModel.onSearchQueryChange("")
                    viewModel.setOnlineSourceFilter(OnlineSourceFilter.ALL)
                },
            )

            if (recentSearches.isNotEmpty()) {
                SearchAssistRow(
                    recentSearches = recentSearches,
                    onRecentClick = { query ->
                        viewModel.onSearchQueryChange(query)
                        viewModel.triggerOnlineSearch(query)
                    },
                )
            }

            SourceFilterButtonGroup(
                selectedFilter = state.onlineSourceFilter,
                localCount = localSearchResults.size,
                onlineResults = state.onlineSearchResults,
                onSelectFilter = viewModel::setOnlineSourceFilter,
                selectedColor = Color(0xFF0455E5),
                modifier = Modifier.fillMaxWidth(),
            )

            if (effectiveSearchQuery.isNotBlank() && state.isSearchingOnline) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 4.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "正在检索在线音源歌曲...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                if (effectiveSearchQuery.isBlank()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "输入歌曲名、歌手或专辑进行搜索",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        )
                    }
                } else if (searchDisplaySongs.isNotEmpty()) {
                    SongList(
                        songs = searchDisplaySongs,
                        listState = listState,
                        playingSongId = playerState.currentSong?.id,
                        favorites = state.favorites,
                        selectedSongIds = state.selectedSongIds,
                        isInSearch = true,
                        onSongClick = { song ->
                            if (state.selectedSongIds.isNotEmpty()) {
                                viewModel.toggleSelection(song.id)
                            } else {
                                val currentList = searchDisplaySongs
                                val index = currentList.indexOfFirst { it.id == song.id }
                                if (song.id < 0) {
                                    viewModel.playOnlineSong(song)
                                }
                                if (index >= 0) {
                                    playerViewModel.playFromQueue(currentList, index)
                                } else {
                                    playerViewModel.playFromQueue(listOf(song), 0)
                                }
                            }
                        },
                        onSongLongClick = { song -> viewModel.toggleSelection(song.id) },
                        onToggleFavorite = viewModel::toggleFavorite,
                        onPlayNext = playerViewModel::playNext,
                        onAddToQueue = playerViewModel::addToQueue,
                        onViewArtist = { song ->
                            val songs = state.songs.filter { it.artist == song.artist }
                            groupDetail = LibraryGroup(
                                key = "artist_${song.artist}",
                                title = song.artist.ifBlank { "未知艺术家" },
                                subtitle = formatSongCount(songs.size),
                                albumArtUri = songs.firstOrNull { it.albumArtUri != null }?.albumArtUri,
                                songs = songs,
                            )
                        },
                        onViewAlbum = { song ->
                            val songs = state.songs.filter { it.album == song.album }
                            groupDetail = LibraryGroup(
                                key = "album_${song.album}",
                                title = song.album.ifBlank { "未知专辑" },
                                subtitle = formatSongCount(songs.size),
                                albumArtUri = songs.firstOrNull { it.albumArtUri != null }?.albumArtUri,
                                songs = songs,
                            )
                        },
                        onRenameSong = { songId, title, artist, renameSourceFile, customFileName ->
                            viewModel.renameSong(songId, title, artist, renameSourceFile, customFileName)
                            playerViewModel.updateSongMetadata(songId, title, artist)
                        },
                        onDeleteSong = { songId, deleteSourceFile ->
                            viewModel.removeSong(songId, deleteSourceFile)
                            playerViewModel.removeFromQueue(songId)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (state.isSearchingOnline) {
                    LoadingLibraryState(
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (state.onlineSourceFilter == OnlineSourceFilter.LOCAL) "未找到匹配的本地歌曲" else "未找到匹配的歌曲",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    } else {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(pageBackground)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            SearchBar(
                query = state.searchInputQuery,
                onQueryChange = { query ->
                    isSearchActive = true
                    viewModel.onSearchQueryChange(query)
                },
                onFocusChange = { focused ->
                    if (focused) isSearchActive = true
                },
                onSearchBarClick = {
                    isSearchActive = true
                },
                isSearchActive = false,
            )

            LibrarySectionTabs(
                selected = state.selectedSection,
                onSelect = viewModel::onSectionSelect,
                selectedColor = Color(0xFF0455E5),
            )

            LibraryActionBar(
                state = state,
                onFavoriteSelected = viewModel::favoriteSelected,
                onRemoveSelected = {
                    val selectedIds = state.selectedSongIds
                    viewModel.removeSelected(deleteSourceFile = false)
                    selectedIds.forEach { playerViewModel.removeFromQueue(it) }
                },
                onPlaySelected = {
                    val selectedSongs = visibleSongs.filter { it.id in state.selectedSongIds }
                    if (selectedSongs.isNotEmpty()) {
                        playerViewModel.playFromQueue(selectedSongs, 0)
                        viewModel.clearSelection()
                    }
                },
                onClearSelection = viewModel::clearSelection,
            )

            val displaySongs = if (groupDetail != null) {
                val detail = groupDetail!!
                if (detail.key.startsWith("artist_")) {
                    val artistName = detail.key.removePrefix("artist_")
                    state.songs.filter { it.artist == artistName }
                } else if (detail.key.startsWith("album_")) {
                    val albumName = detail.key.removePrefix("album_")
                    state.songs.filter { it.album == albumName }
                } else {
                    detail.songs.map { ds -> state.songs.firstOrNull { it.id == ds.id } ?: ds }
                }
            } else {
                visibleSongs
            }

            if (!permissionState.isGranted) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    PermissionEmptyState(
                        permissionState = permissionState,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } else if (visibleSongs.isEmpty() && !state.hasScanned) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    LoadingLibraryState(
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } else if (visibleSongs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    EmptyLibraryState(
                        section = state.selectedSection,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } else if (state.selectedSection == LibrarySection.SONGS ||
                state.selectedSection == LibrarySection.FAVORITES ||
                state.selectedSection == LibrarySection.RECENT ||
                groupDetail != null
            ) {
                if (groupDetail != null) {
                    GroupDetailHeader(
                        title = groupDetail!!.title,
                        subtitle = groupDetail!!.subtitle,
                        onBack = { groupDetail = null },
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    SongList(
                        songs = displaySongs,
                        listState = listState,
                        playingSongId = playerState.currentSong?.id,
                        favorites = state.favorites,
                        selectedSongIds = state.selectedSongIds,
                        isInSearch = false,
                        onSongClick = { song ->
                            if (state.selectedSongIds.isNotEmpty()) {
                                viewModel.toggleSelection(song.id)
                            } else {
                                val currentList = displaySongs
                                val index = currentList.indexOfFirst { it.id == song.id }
                                if (song.id < 0) {
                                    viewModel.playOnlineSong(song)
                                }
                                if (index >= 0) {
                                    playerViewModel.playFromQueue(currentList, index)
                                } else {
                                    playerViewModel.playFromQueue(listOf(song), 0)
                                }
                            }
                        },
                        onSongLongClick = { song -> viewModel.toggleSelection(song.id) },
                        onToggleFavorite = viewModel::toggleFavorite,
                        onPlayNext = playerViewModel::playNext,
                        onAddToQueue = playerViewModel::addToQueue,
                        onViewArtist = { song ->
                            val songs = state.songs.filter { it.artist == song.artist }
                            groupDetail = LibraryGroup(
                                key = "artist_${song.artist}",
                                title = song.artist.ifBlank { "未知艺术家" },
                                subtitle = formatSongCount(songs.size),
                                albumArtUri = songs.firstOrNull { it.albumArtUri != null }?.albumArtUri,
                                songs = songs,
                            )
                        },
                        onViewAlbum = { song ->
                            val songs = state.songs.filter { it.album == song.album }
                            groupDetail = LibraryGroup(
                                key = "album_${song.album}",
                                title = song.album.ifBlank { "未知专辑" },
                                subtitle = formatSongCount(songs.size),
                                albumArtUri = songs.firstOrNull { it.albumArtUri != null }?.albumArtUri,
                                songs = songs,
                            )
                        },
                        onRenameSong = { songId, title, artist, renameSourceFile, customFileName ->
                            viewModel.renameSong(songId, title, artist, renameSourceFile, customFileName)
                            playerViewModel.updateSongMetadata(songId, title, artist)
                        },
                        onDeleteSong = { songId, deleteSourceFile ->
                            viewModel.removeSong(songId, deleteSourceFile)
                            playerViewModel.removeFromQueue(songId)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } else {
                LibraryGroupList(
                    section = state.selectedSection,
                    songs = visibleSongs,
                    onGroupClick = { group -> groupDetail = group },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )
            }
        }
    }
}

// region 顶部搜索 / 导入入口

@Composable
private fun SearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    onSearch: (String) -> Unit = {},
    isSearchActive: Boolean = false,
    focusRequester: FocusRequester? = null,
    onBackClick: () -> Unit = {},
    onSearchBarClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() <= 0.5f
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(25.dp))
            .background(if (isDark) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f) else Color(0xFFF3F4F6))
            .then(
                if (isDark) Modifier
                else Modifier.border(1.dp, Color(0xFFE5E7EB), RoundedCornerShape(25.dp))
            )
            .clickable(enabled = !isSearchActive) { onSearchBarClick() }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (isSearchActive) {
                IconButton(
                    onClick = onBackClick,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.ArrowBack,
                        contentDescription = "返回",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
            } else {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
            }
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.search_placeholder),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val textFieldModifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { onFocusChange(it.isFocused) }
                    .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)

                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 15.sp,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch(query) }),
                    modifier = textFieldModifier,
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "清空",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

// endregion

// region 分类标签 (浅灰色胶囊栏，白色按钮)

@Composable
private fun LibrarySectionTabs(
    selected: LibrarySection,
    onSelect: (LibrarySection) -> Unit,
    modifier: Modifier = Modifier,
    selectedColor: Color = Color(0xFF0455E5),
) {
    val sections = remember {
        listOf(
            LibrarySection.RECENT,
            LibrarySection.SONGS,
            LibrarySection.ALBUMS,
            LibrarySection.FOLDERS,
        )
    }
    LiquidGlassSegmentedTabs(
        items = sections,
        selectedItem = selected,
        onItemSelected = onSelect,
        itemLabel = { section ->
            when (section) {
                LibrarySection.RECENT -> stringResource(R.string.library_section_recent)
                LibrarySection.SONGS -> stringResource(R.string.library_section_songs)
                LibrarySection.ALBUMS -> stringResource(R.string.library_section_albums)
                LibrarySection.FOLDERS -> stringResource(R.string.library_section_folders)
                else -> ""
            }
        },
        accentColor = selectedColor,
        height = 44.dp,
        modifier = modifier,
    )
}


// endregion

// region 分组列表

private data class LibraryGroup(
    val key: String,
    val title: String,
    val subtitle: String,
    val albumArtUri: Uri? = null,
    val songs: List<Song> = emptyList(),
)

@Composable
private fun LibraryGroupList(
    section: LibrarySection,
    songs: List<Song>,
    onGroupClick: (LibraryGroup) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bottomPlayerClearance = dimensionResource(R.dimen.bottom_player_height) + 100.dp
    val groups = remember(section, songs) { songs.toLibraryGroups(section) }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(
            top = 4.dp,
            bottom = bottomPlayerClearance,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(items = groups, key = { it.key }) { group ->
            LibraryGroupRow(
                section = section,
                group = group,
                onClick = { onGroupClick(group) },
            )
        }
    }
}

@Composable
private fun LibraryActionBar(
    state: LibraryUiState,
    onFavoriteSelected: () -> Unit,
    onRemoveSelected: () -> Unit,
    onPlaySelected: () -> Unit,
    onClearSelection: () -> Unit,
) {
    val selectedCount = state.selectedSongIds.size
    if (selectedCount == 0) return

    val actions = remember {
        listOf(
            AppIconButtonData("play", Icons.Filled.PlayArrow, "播放已选歌曲"),
            AppIconButtonData("favorite", Icons.Filled.Favorite, "收藏已选歌曲"),
            AppIconButtonData("remove", Icons.Filled.Delete, "移除已选歌曲"),
            AppIconButtonData("clear", Icons.Filled.Close, "取消多选"),
        )
    }

    val isDark = MaterialTheme.colorScheme.background.luminance() <= 0.5f
    val barShape = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(if (isDark) 0.dp else 1.dp, barShape)
            .clip(barShape)
            .background(if (isDark) MaterialTheme.colorScheme.surface else Color.White)
            .then(
                if (isDark) Modifier
                else Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), barShape)
            ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "已选 $selectedCount 首",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            AppActionIconButtonGroup(
                actions = actions,
                onActionClick = { id ->
                    when (id) {
                        "play" -> onPlaySelected()
                        "favorite" -> onFavoriteSelected()
                        "remove" -> onRemoveSelected()
                        "clear" -> onClearSelection()
                    }
                },
                size = 46.dp,
                iconSize = 22.dp,
                shape = RoundedCornerShape(14.dp),
                spacing = 8.dp,
            )
        }
    }
}

private fun List<Song>.toLibraryGroups(section: LibrarySection): List<LibraryGroup> =
    when (section) {
        LibrarySection.SONGS -> emptyList()
        LibrarySection.FAVORITES -> emptyList()
        LibrarySection.RECENT -> emptyList()
        LibrarySection.FOLDERS -> listOf(
            LibraryGroup(
                key = "local_music",
                title = "本地音乐",
                subtitle = formatSongCount(size),
                songs = this,
            ),
        )
            .let {
                val byFolder = filter { it.sourcePath.isNotBlank() }
                    .groupBy { song ->
                        song.sourcePath
                            .replace('\\', '/')
                            .substringBeforeLast('/', missingDelimiterValue = "本地音乐")
                            .ifBlank { "本地音乐" }
                    }
                    .toSortedMap()
                    .map { (folder, folderSongs) ->
                        LibraryGroup(
                            key = "folder_$folder",
                            title = folder.substringAfterLast('/'),
                            subtitle = "${formatSongCount(folderSongs.size)} · $folder",
                            albumArtUri = folderSongs.firstOrNull { it.albumArtUri != null }?.albumArtUri,
                            songs = folderSongs,
                        )
                    }
                byFolder.ifEmpty { it }
            }
        LibrarySection.ARTISTS -> groupBy { it.artist.ifBlank { "未知艺术家" } }
            .toSortedMap()
            .map { (artist, songs) ->
                LibraryGroup(
                    key = "artist_$artist",
                    title = artist,
                    subtitle = formatSongCount(songs.size),
                    albumArtUri = songs.firstOrNull { it.albumArtUri != null }?.albumArtUri,
                    songs = songs,
                )
            }
        LibrarySection.ALBUMS -> groupBy { it.album.ifBlank { "未知专辑" } }
            .toSortedMap()
            .map { (album, songs) ->
                val artist = songs.firstOrNull()?.artist.orEmpty()
                LibraryGroup(
                    key = "album_$album",
                    title = album,
                    subtitle = if (artist.isBlank()) formatSongCount(songs.size)
                    else "$artist · ${formatSongCount(songs.size)}",
                    albumArtUri = songs.firstOrNull { it.albumArtUri != null }?.albumArtUri,
                    songs = songs,
                )
            }
    }

private fun formatSongCount(count: Int): String = "$count 首歌曲"

@Composable
private fun GroupDetailHeader(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.Filled.ArrowBack,
                contentDescription = stringResource(R.string.action_cancel),
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LibraryGroupRow(
    section: LibrarySection,
    group: LibraryGroup,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() <= 0.5f
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (isDark) MaterialTheme.colorScheme.surfaceContainer else Color(0xFFF9FAFB))
            .border(1.dp, if (isDark) Color(0xFF334155) else Color(0xFFF0F2F5), shape)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            GroupThumbnail(section = section, albumArtUri = group.albumArtUri)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = group.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = group.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun GroupThumbnail(
    section: LibrarySection,
    albumArtUri: Uri?,
    modifier: Modifier = Modifier,
) {
    val icon = when (section) {
        LibrarySection.FOLDERS -> Icons.Filled.Folder
        LibrarySection.ARTISTS -> Icons.Filled.Person
        LibrarySection.ALBUMS -> Icons.Filled.Album
        LibrarySection.FAVORITES -> Icons.Filled.MusicNote
        LibrarySection.RECENT -> Icons.Filled.MusicNote
        LibrarySection.SONGS -> Icons.Filled.MusicNote
    }

    val isDark = MaterialTheme.colorScheme.background.luminance() <= 0.5f
    val thumbBg = if (isDark) MaterialTheme.colorScheme.surfaceVariant else Color(0xFFF0F2F5)
    Box(
        modifier = modifier
            .size(54.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(thumbBg),
        contentAlignment = Alignment.Center,
    ) {
        if (section == LibrarySection.ALBUMS && albumArtUri != null) {
            SubcomposeAsyncImage(
                model = albumArtUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = { GroupIcon(icon = icon) },
                error = { GroupIcon(icon = icon) },
            )
        } else {
            GroupIcon(icon = icon)
        }
    }
}

@Composable
private fun GroupIcon(icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.size(28.dp),
    )
}

@Composable
private fun SearchAssistRow(
    recentSearches: List<String>,
    onRecentClick: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "快捷",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        recentSearches.forEach { query ->
            AssistPill(label = query) { onRecentClick(query) }
        }
    }
}

@Composable
private fun AssistPill(
    label: String,
    onClick: () -> Unit,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() <= 0.5f
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .shadow(if (isDark) 0.dp else 1.dp, shape)
            .clip(shape)
            .background(if (isDark) MaterialTheme.colorScheme.surfaceVariant else Color.White)
            .then(
                if (isDark) Modifier
                else Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), shape)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 2.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// endregion

// region 歌曲列表

@Composable
private fun SongList(
    songs: List<Song>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    playingSongId: Long?,
    favorites: Set<Long>,
    selectedSongIds: Set<Long>,
    onSongClick: (Song) -> Unit,
    onSongLongClick: (Song) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onViewArtist: (Song) -> Unit,
    onViewAlbum: (Song) -> Unit,
    onRenameSong: (Long, String, String, Boolean, String?) -> Unit,
    onDeleteSong: (Long, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    isInSearch: Boolean = false,
) {
    val bottomPlayerClearance = dimensionResource(R.dimen.bottom_player_height) + 100.dp

    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(
            top = 4.dp,
            bottom = bottomPlayerClearance,
        ),
    ) {
        items(
            items = songs,
            key = { if (it.sourcePath.startsWith("online://")) it.sourcePath else "local_${it.id}" },
        ) { song ->
            val isCurrent = song.id == playingSongId
            SongListItem(
                song = song,
                isCurrent = isCurrent,
                isFavorite = song.id in favorites,
                isSelected = song.id in selectedSongIds,
                isInSearch = isInSearch,
                onClick = { onSongClick(song) },
                onLongClick = { onSongLongClick(song) },
                onToggleFavorite = { onToggleFavorite(song.id) },
                onPlayNext = { onPlayNext(song) },
                onAddToQueue = { onAddToQueue(song) },
                onViewArtist = { onViewArtist(song) },
                onViewAlbum = { onViewAlbum(song) },
                onRename = { title, artist, renameSourceFile, customFileName ->
                    onRenameSong(song.id, title, artist, renameSourceFile, customFileName)
                },
                onDelete = { deleteSourceFile -> onDeleteSong(song.id, deleteSourceFile) },
            )
            HorizontalDivider(
                color = if (MaterialTheme.colorScheme.background.luminance() <= 0.5f) {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                } else {
                    Color(0xFFF3F4F6)
                },
                modifier = Modifier.padding(start = 68.dp),
            )
        }
    }
}

/**
 * 单个歌曲列表项。包含五要素（Property 22 / Req 5.7）：
 *   1. 专辑封面缩略图（Coil 加载 [Song.albumArtUri]，失败回退占位图，Req 5.13）。
 *   2. 歌曲标题（== [Song.title]）。
 *   3. 艺术家（== [Song.artist]）。
 *   4. 更多操作按钮：重命名 / 分享 / 从当前列表移除。
 *
 * 当 [isCurrent] 为 true 时，歌曲行用圆角主题强调色背景轻染、标题/艺术家用主色。
 *
 * 主区域（封面 + 文本）整体可点击触发 [onClick]（Req 5.10）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SongListItem(
    song: Song,
    isCurrent: Boolean,
    isFavorite: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onViewArtist: () -> Unit,
    onViewAlbum: () -> Unit,
    onRename: (String, String, Boolean, String?) -> Unit,
    onDelete: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    isInSearch: Boolean = false,
) {
    val context = LocalContext.current
    val isLocalSong = song.id >= 0 && !song.sourcePath.startsWith("online://") && !song.uri.toString().startsWith("http")
    var menuExpanded by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showPermissionGuideDialog by remember { mutableStateOf(false) }
    val initialParsed = remember(song.id, song.title, song.artist, song.sourcePath) {
        if (SongMetadataParser.isUnknownArtist(song.artist)) {
            val (fileName, _) = FileNameUtils.extractFileNameAndExtension(song.sourcePath)
            SongMetadataParser.parse(rawTitle = song.title, rawArtist = song.artist, displayName = fileName)
        } else {
            com.deckmusic.app.util.ParsedSongMetadata(title = song.title, artist = song.artist)
        }
    }
    var renameText by remember(song.id, song.title) { mutableStateOf(initialParsed.title) }
    var renameArtistText by remember(song.id, song.artist) {
        mutableStateOf(if (SongMetadataParser.isUnknownArtist(initialParsed.artist)) "" else initialParsed.artist)
    }
    var renameSourceFile by remember(song.id) { mutableStateOf(isLocalSong) }
    var renameFileNameText by remember(song.id, song.title, song.artist, song.sourcePath) {
        val initialArtistClean = if (SongMetadataParser.isUnknownArtist(initialParsed.artist)) "" else initialParsed.artist
        mutableStateOf(FileNameUtils.computeDefaultFileName(song, initialParsed.title, initialArtistClean))
    }
    var userEditedFileName by remember(song.id) { mutableStateOf(false) }
    var deleteSourceFile by remember(song.id) { mutableStateOf(false) }
    val rowInteractionSource = remember { MutableInteractionSource() }
    val rowHeight = dimensionResource(R.dimen.track_item_height)
    val rowShape = RoundedCornerShape(14.dp)
    val isDark = MaterialTheme.colorScheme.background.luminance() <= 0.5f
    val dialogBg = if (isDark) MaterialTheme.colorScheme.surfaceContainerHigh else Color.White
    val rowBackground = if (isSelected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    } else if (isCurrent) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
    } else {
        Color.Transparent
    }
    val titleColor = if (isCurrent) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val subtitleColor = if (isCurrent) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(rowHeight)
            .padding(vertical = 3.dp)
            .clip(rowShape)
            .background(rowBackground, rowShape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 主区域（封面 + 标题 / 艺术家），点击触发播放（Req 5.10）。
        Row(
            modifier = Modifier
                .weight(1f)
                .combinedClickable(
                    interactionSource = rowInteractionSource,
                    indication = null,
                    onClick = onClick,
                    onLongClick = onLongClick,
                )
                .padding(start = 12.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val thumbnailSize = dimensionResource(id = R.dimen.compact_album_art_size)
            AlbumArtThumbnail(
                albumArtUri = song.albumArtUri,
                size = thumbnailSize,
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    val badge = getPlatformBadge(song.sourcePath, isInSearch = isInSearch)
                    if (badge != null) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = badge.second.copy(alpha = 0.15f),
                        ) {
                            Text(
                                text = badge.first,
                                color = badge.second,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
                Text(
                    text = song.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = stringResource(R.string.song_more_actions),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
            ) {
                if (isLocalSong) {
                    DropdownMenuItem(
                        text = { Text(text = "加入队列") },
                        onClick = {
                            menuExpanded = false
                            onAddToQueue()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(text = "查看专辑") },
                        onClick = {
                            menuExpanded = false
                            onViewAlbum()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(text = "查看艺术家") },
                        onClick = {
                            menuExpanded = false
                            onViewArtist()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(text = stringResource(R.string.action_rename_song)) },
                        onClick = {
                            menuExpanded = false
                            val (fileName, _) = FileNameUtils.extractFileNameAndExtension(song.sourcePath)
                            val parsed = if (SongMetadataParser.isUnknownArtist(song.artist)) {
                                SongMetadataParser.parse(rawTitle = song.title, rawArtist = song.artist, displayName = fileName)
                            } else {
                                com.deckmusic.app.util.ParsedSongMetadata(title = song.title, artist = song.artist)
                            }
                            val cleanArtistInit = if (SongMetadataParser.isUnknownArtist(parsed.artist)) "" else parsed.artist
                            renameText = parsed.title
                            renameArtistText = cleanArtistInit
                            renameSourceFile = isLocalSong
                            userEditedFileName = false
                            renameFileNameText = FileNameUtils.computeDefaultFileName(song, parsed.title, cleanArtistInit)
                            showRenameDialog = true
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(text = stringResource(R.string.action_share_song)) },
                        onClick = {
                            menuExpanded = false
                            shareSong(context, song)
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text(text = stringResource(R.string.cd_delete)) },
                    onClick = {
                        menuExpanded = false
                        deleteSourceFile = false
                        showDeleteDialog = true
                    },
                )
            }
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            containerColor = dialogBg,
            onDismissRequest = { showRenameDialog = false },
            title = { Text(text = stringResource(R.string.action_rename_song)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = renameText,
                        onValueChange = {
                            renameText = it
                            if (!userEditedFileName) {
                                renameFileNameText = FileNameUtils.computeDefaultFileName(song, it, renameArtistText)
                            }
                        },
                        label = { Text(text = stringResource(R.string.rename_song_title_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = renameArtistText,
                        onValueChange = {
                            renameArtistText = it
                            if (!userEditedFileName) {
                                renameFileNameText = FileNameUtils.computeDefaultFileName(song, renameText, it)
                            }
                        },
                        label = { Text(text = stringResource(R.string.rename_song_artist_label)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (isLocalSong) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { renameSourceFile = !renameSourceFile },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = renameSourceFile,
                                onCheckedChange = { renameSourceFile = it },
                            )
                            Text(
                                text = stringResource(R.string.rename_source_file_option),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        if (renameSourceFile) {
                            OutlinedTextField(
                                value = renameFileNameText,
                                onValueChange = {
                                    renameFileNameText = it
                                    userEditedFileName = true
                                },
                                label = { Text(text = stringResource(R.string.rename_source_file_label)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val wantsRenameFile = renameSourceFile && isLocalSong
                        if (wantsRenameFile && !StoragePermissionUtils.hasAllFilesAccessPermission()) {
                            showPermissionGuideDialog = true
                        } else {
                            onRename(
                                renameText,
                                renameArtistText,
                                wantsRenameFile,
                                renameFileNameText.takeIf { wantsRenameFile },
                            )
                            showRenameDialog = false
                        }
                    },
                ) {
                    Text(text = stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            containerColor = dialogBg,
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(text = stringResource(R.string.cd_delete)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(text = stringResource(R.string.delete_song_confirm, song.title))
                    if (isLocalSong) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { deleteSourceFile = !deleteSourceFile },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = deleteSourceFile,
                                onCheckedChange = { deleteSourceFile = it },
                            )
                            Text(
                                text = stringResource(R.string.delete_source_file_option),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Text(
                            text = stringResource(R.string.delete_source_file_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (deleteSourceFile && isLocalSong && !StoragePermissionUtils.hasAllFilesAccessPermission()) {
                            showDeleteDialog = false
                            showPermissionGuideDialog = true
                        } else {
                            onDelete(deleteSourceFile && isLocalSong)
                            showDeleteDialog = false
                        }
                    },
                ) {
                    Text(text = stringResource(R.string.cd_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(text = stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showPermissionGuideDialog) {
        AlertDialog(
            containerColor = dialogBg,
            onDismissRequest = { showPermissionGuideDialog = false },
            title = { Text(text = "需要文件管理权限") },
            text = {
                Text(
                    text = "Android 系统要求开启“所有文件访问权限”才能直接修改或重命名本地存储中的音频源文件。\n\n点击“前往开启”将打开系统设置，在设置中开启“允许管理所有文件”后即可直接重命名与删除本地音乐源文件。",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPermissionGuideDialog = false
                        StoragePermissionUtils.openAllFilesAccessSettings(context)
                    },
                ) {
                    Text(text = "前往开启")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showPermissionGuideDialog = false
                        // 仅重命名软件内显示信息
                        onRename(
                            renameText,
                            renameArtistText,
                            false,
                            null,
                        )
                        showRenameDialog = false
                    },
                ) {
                    Text(text = "仅修改软件内显示")
                }
            },
        )
    }
}

private fun shareSong(context: android.content.Context, song: Song) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "audio/*"
        putExtra(Intent.EXTRA_STREAM, song.uri)
        putExtra(Intent.EXTRA_TITLE, song.title)
        putExtra(Intent.EXTRA_TEXT, "${song.title} - ${song.artist}")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(
        Intent.createChooser(sendIntent, context.getString(R.string.action_share_song)),
    )
}

/**
 * 列表项的方形小封面，与底部 MiniPlayer 封面保持一致（compact_album_art_size / 圆角 12dp）。
 *
 * 通过 Coil [SubcomposeAsyncImage] 加载 [albumArtUri]，model 为 null 或加载失败时回退到
 * 内置音符占位图（Req 5.13）。
 */
@Composable
private fun AlbumArtThumbnail(
    albumArtUri: Uri?,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val placeholderBg = MaterialTheme.colorScheme.surfaceVariant
    val placeholderFg = MaterialTheme.colorScheme.onSurfaceVariant
    val thumbnailShape = RoundedCornerShape(12.dp)
    if (albumArtUri == null) {
        FallbackThumbnail(
            size = size,
            background = placeholderBg,
            foreground = placeholderFg,
            modifier = modifier,
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(thumbnailShape)
                .background(placeholderBg),
            contentAlignment = Alignment.Center,
        ) {
            SubcomposeAsyncImage(
                model = albumArtUri,
                contentDescription = stringResource(R.string.cd_album_art),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(thumbnailShape),
                loading = {
                    FallbackThumbnail(size = size, background = placeholderBg, foreground = placeholderFg)
                },
                error = {
                    FallbackThumbnail(size = size, background = placeholderBg, foreground = placeholderFg)
                },
            )
        }
    }
}

@Composable
private fun FallbackThumbnail(
    size: Dp,
    background: Color,
    foreground: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.MusicNote,
            contentDescription = stringResource(R.string.cd_album_art),
            tint = foreground,
            modifier = Modifier.size(size * 0.5f),
        )
    }
}

// endregion

// region 空态视图

@Composable
private fun LoadingLibraryState(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator()
    }
}

/**
 * 未授权时的空态视图（Req 2.8、2.9）：说明文案 + "重新授权" + "前往设置" 按钮。
 *
 * "重新授权" 走系统权限请求弹窗；当系统判断已被永久拒绝时弹窗会被立即拒绝，此时
 * 用户可通过 "前往设置" 跳转到应用详情页手动授权。
 */
@Composable
private fun PermissionEmptyState(
    permissionState: AudioPermissionState,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.permission_audio_required_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = stringResource(R.string.permission_audio_required_message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = { permissionState.requestPermission() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Text(text = stringResource(R.string.action_retry_permission))
                }
                OutlinedButton(onClick = { permissionState.openAppSettings() }) {
                    Text(text = stringResource(R.string.action_open_settings))
                }
            }
        }
    }
}

/**
 * 授权后但 MediaStore 返回空结果时显示（Req 3.7、3.8）。
 */
@Composable
private fun EmptyLibraryState(
    section: LibrarySection = LibrarySection.RECENT,
    modifier: Modifier = Modifier,
) {
    val emptyText = when (section) {
        LibrarySection.RECENT -> "暂无最近播放歌曲"
        LibrarySection.FAVORITES -> "暂无收藏歌曲"
        else -> stringResource(R.string.empty_no_local_music)
    }
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = emptyText,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SourceFilterButtonGroup(
    selectedFilter: OnlineSourceFilter,
    localCount: Int,
    onlineResults: List<Song>,
    onSelectFilter: (OnlineSourceFilter) -> Unit,
    modifier: Modifier = Modifier,
    selectedColor: Color = Color(0xFF0455E5),
) {
    val filters = remember { OnlineSourceFilter.values().toList() }
    AppSingleChoiceTextButtonGroup(
        items = filters,
        selectedItem = selectedFilter,
        onItemSelected = onSelectFilter,
        itemLabel = { filter ->
            val count = when (filter) {
                OnlineSourceFilter.ALL -> localCount + onlineResults.size
                OnlineSourceFilter.LOCAL -> localCount
                else -> onlineResults.count { it.sourcePath.contains("/${filter.key}/") }
            }
            if (count > 0) "${filter.displayName} ($count)" else filter.displayName
        },
        selectedColor = selectedColor,
        fillMaxWidthEvenly = false,
        scrollable = true,
        modifier = modifier,
    )
}

private fun getPlatformBadge(sourcePath: String, isInSearch: Boolean = false): Pair<String, Color>? {
    if (!sourcePath.startsWith("online://")) {
        return if (isInSearch) "本地" to Color(0xFF2E7D32) else null
    }
    return when {
        sourcePath.contains("/netease/") || sourcePath.contains("/wy/") -> "网易云" to Color(0xFFD83B3B)
        sourcePath.contains("/qq/") || sourcePath.contains("/tx/") -> "QQ音乐" to Color(0xFF1DB954)
        sourcePath.contains("/bilibili/") || sourcePath.contains("/bili/") -> "哔哩" to Color(0xFFFB7299)
        sourcePath.contains("/ytmusic/") || sourcePath.contains("/youtube/") -> "YouTube" to Color(0xFFE53935)
        else -> "在线" to Color(0xFF7E57C2)
    }
}

// endregion

