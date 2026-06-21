package com.deckmusic.app.ui.library

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Person
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import com.deckmusic.app.R
import com.deckmusic.app.data.model.Song
import com.deckmusic.app.permission.AudioPermissionState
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
    var groupDetail by remember(state.selectedSection) { mutableStateOf<LibraryGroup?>(null) }
    var searchFocused by remember { mutableStateOf(false) }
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

    val listState = rememberLazyListState()
    LaunchedEffect(state.operationMessage) {
        state.operationMessage?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            viewModel.consumeOperationMessage()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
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
        )
        if (searchFocused) {
            SearchAssistRow(
                recentSearches = recentSearches,
                onRecentClick = viewModel::onSearchQueryChange,
            )
        }

        LibrarySectionTabs(
            selected = state.selectedSection,
            onSelect = viewModel::onSectionSelect,
        )

        LibraryActionBar(
            state = state,
            onFavoriteSelected = viewModel::favoriteSelected,
            onRemoveSelected = { viewModel.removeSelected(deleteSourceFile = false) },
            onPlaySelected = {
                val selectedSongs = visibleSongs.filter { it.id in state.selectedSongIds }
                if (selectedSongs.isNotEmpty()) {
                    playerViewModel.playFromQueue(selectedSongs, 0)
                    viewModel.clearSelection()
                }
            },
            onClearSelection = viewModel::clearSelection,
        )

        if (!permissionState.isGranted) {
            PermissionEmptyState(
                permissionState = permissionState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
        } else if (visibleSongs.isEmpty() && !state.hasScanned) {
            LoadingLibraryState(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
        } else if (visibleSongs.isEmpty()) {
            EmptyLibraryState(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
        } else if (state.selectedSection == LibrarySection.SONGS ||
            state.selectedSection == LibrarySection.FAVORITES ||
            state.selectedSection == LibrarySection.RECENT ||
            groupDetail != null
        ) {
            val displaySongs = groupDetail?.songs ?: visibleSongs
            if (groupDetail != null) {
                GroupDetailHeader(
                    title = groupDetail!!.title,
                    subtitle = groupDetail!!.subtitle,
                    onBack = { groupDetail = null },
                )
            }
            SongList(
                songs = displaySongs,
                listState = listState,
                playingSongId = playerState.currentSong?.id,
                favorites = state.favorites,
                selectedSongIds = state.selectedSongIds,
                onSongClick = { song ->
                    if (state.selectedSongIds.isNotEmpty()) {
                        viewModel.toggleSelection(song.id)
                    } else {
                        // 通过共享的 PlayerViewModel 播放，使其 currentQueue 与 currentSong
                        // 被正确填充——MiniPlayer / PlayerScreen 共享同一 PlayerViewModel，
                        // 这样播放栏才能立即显示歌名与艺术家。
                        val index = displaySongs.indexOfFirst { it.id == song.id }
                        if (index >= 0) {
                            playerViewModel.playFromQueue(displaySongs, index)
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
                onRenameSong = viewModel::renameSong,
                onDeleteSong = viewModel::removeSong,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            )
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

// region 顶部搜索 / 导入入口

@Composable
private fun SearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { onFocusChange(it.isFocused) },
        placeholder = { Text(text = stringResource(R.string.search_placeholder)) },
        leadingIcon = {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
            )
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        shape = RoundedCornerShape(24.dp),
    )
}

// endregion

// region 分类标签

@Composable
private fun LibrarySectionTabs(
    selected: LibrarySection,
    onSelect: (LibrarySection) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sections = listOf(
        LibrarySection.SONGS to stringResource(R.string.library_section_songs),
        LibrarySection.ALBUMS to stringResource(R.string.library_section_albums),
        LibrarySection.FOLDERS to stringResource(R.string.library_section_folders),
        LibrarySection.ARTISTS to stringResource(R.string.library_section_artists),
    )
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            sections.forEach { (section, label) ->
                val isSelected = section == selected
                Surface(
                    shape = RoundedCornerShape(15.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        Color.Transparent
                    },
                    contentColor = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    tonalElevation = if (isSelected) 2.dp else 0.dp,
                    shadowElevation = if (isSelected) 1.dp else 0.dp,
                    modifier = Modifier.clickable { onSelect(section) },
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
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
    val bottomPlayerClearance = dimensionResource(R.dimen.bottom_player_height) + 32.dp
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

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shape = RoundedCornerShape(14.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "已选 $selectedCount 首",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TextButton(onClick = onPlaySelected) { Text("播放") }
            TextButton(onClick = onFavoriteSelected) { Text("收藏") }
            TextButton(onClick = onRemoveSelected) { Text("移除") }
            TextButton(onClick = onClearSelection) { Text("取消") }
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
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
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

    Box(
        modifier = modifier
            .size(54.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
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
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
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
    onRenameSong: (Long, String, String) -> Unit,
    onDeleteSong: (Long, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bottomPlayerClearance = dimensionResource(R.dimen.bottom_player_height) + 32.dp

    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(
            top = 4.dp,
            bottom = bottomPlayerClearance,
        ),
    ) {
        items(items = songs, key = { it.id }) { song ->
            val isCurrent = song.id == playingSongId
            SongListItem(
                song = song,
                isCurrent = isCurrent,
                isFavorite = song.id in favorites,
                isSelected = song.id in selectedSongIds,
                onClick = { onSongClick(song) },
                onLongClick = { onSongLongClick(song) },
                onToggleFavorite = { onToggleFavorite(song.id) },
                onPlayNext = { onPlayNext(song) },
                onAddToQueue = { onAddToQueue(song) },
                onViewArtist = { onViewArtist(song) },
                onViewAlbum = { onViewAlbum(song) },
                onRename = { title, artist -> onRenameSong(song.id, title, artist) },
                onDelete = { deleteSourceFile -> onDeleteSong(song.id, deleteSourceFile) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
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
    onRename: (String, String) -> Unit,
    onDelete: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var renameText by remember(song.id, song.title) { mutableStateOf(song.title) }
    var renameArtistText by remember(song.id, song.artist) { mutableStateOf(song.artist) }
    var deleteSourceFile by remember(song.id) { mutableStateOf(false) }
    val rowInteractionSource = remember { MutableInteractionSource() }
    val rowHeight = dimensionResource(R.dimen.track_item_height)
    val rowShape = RoundedCornerShape(14.dp)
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
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
            ) {
                DropdownMenuItem(
                    text = { Text(text = if (isFavorite) "取消收藏" else "收藏") },
                    onClick = {
                        menuExpanded = false
                        onToggleFavorite()
                    },
                )
                DropdownMenuItem(
                    text = { Text(text = "下一首播放") },
                    onClick = {
                        menuExpanded = false
                        onPlayNext()
                    },
                )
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
                        renameText = song.title
                        renameArtistText = song.artist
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
            onDismissRequest = { showRenameDialog = false },
            title = { Text(text = stringResource(R.string.action_rename_song)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = renameText,
                        onValueChange = { renameText = it },
                        label = { Text(text = stringResource(R.string.rename_song_title_label)) },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = renameArtistText,
                        onValueChange = { renameArtistText = it },
                        label = { Text(text = stringResource(R.string.rename_song_artist_label)) },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRename(renameText, renameArtistText)
                        showRenameDialog = false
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
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(text = stringResource(R.string.cd_delete)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(text = stringResource(R.string.delete_song_confirm, song.title))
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
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete(deleteSourceFile)
                        showDeleteDialog = false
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
        modifier = modifier
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(16.dp),
            ),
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
private fun EmptyLibraryState(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.empty_no_local_music),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// endregion
