package com.deckmusic.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navOptions
import com.deckmusic.app.ui.components.MiniPlayer
import com.deckmusic.app.ui.components.SafeAreaScaffold
import com.deckmusic.app.ui.library.LibraryViewModel
import com.deckmusic.app.ui.navigation.BottomNavigationBar
import com.deckmusic.app.ui.navigation.LiquidGlassBottomBar
import com.styropyr0.prismal.sources.rememberPrismalGlassLayer
import com.styropyr0.prismal.sources.prismalGlassLayer
import com.deckmusic.app.ui.navigation.DeckmusicNavHost
import com.deckmusic.app.ui.navigation.NavRoutes
import com.deckmusic.app.ui.player.PlayerScreen
import com.deckmusic.app.ui.player.PlayerViewModel
import com.deckmusic.app.ui.theme.AccentColorPreset
import com.deckmusic.app.ui.theme.AppThemeMode
import com.deckmusic.app.ui.theme.AppThemeSettings
import com.deckmusic.app.ui.theme.MonetColorSource
import com.deckmusic.app.ui.theme.NotificationBarStyle

/**
 * 应用根 Composable（任务 14.3）。
 *
 * 在 `MainActivity.setContent { DeckmusicTheme { DeckmusicRoot() } }` 中作为 Compose 树
 * 的唯一入口（Req 14.2）。整体先用 [SafeAreaScaffold] 包裹以应用系统栏 / 刘海屏的内边距
 * （Req 11.4、11.5）。
 *
 * 内部按 Z 序自下而上叠放三层（与 design.md §1 一致）：
 *
 * 1. **底层** — [Scaffold]：`bottomBar = BottomNavigationBar`，`content = Box`：
 *    - 在 content 内首先放入 [DeckmusicNavHost]（音乐库 / 设置）。
 *    - 然后将 [MiniPlayer] 以 `Alignment.BottomCenter` 叠放在 content 内的最底部。这样
 *      MiniPlayer 自然位于底部导航之上、内容区域之内，无需对 NavigationBar 高度做硬编码
 *      偏移；其可见性由 [com.deckmusic.app.ui.player.PlayerUiState.isFullPlayerExpanded]
 *      取反控制（Req 7.1、7.9；Property 9 与抽屉互斥）。
 *
 * 2. **顶层** — [PlayerScreen] 抽屉：内部使用 `AnimatedVisibility` + 垂直滑入动画，可见性
 *    受同一 `isFullPlayerExpanded` 控制（Req 8.1、8.23）。它叠在 [Scaffold] 之上，因此
 *    展开时会覆盖底部导航与迷你播放器，符合"全屏抽屉"语义。
 *
 * [PlayerViewModel] 通过 [hiltViewModel] 在 Activity 的 `ViewModelStoreOwner` 作用域获取，
 * 并显式传递给 [PlayerScreen]，以保证 [MiniPlayer]、[BottomNavigationBar] 与 [PlayerScreen]
 * 共享同一份 [com.deckmusic.app.ui.player.PlayerUiState]（Req 13.4）。LibraryViewModel
 * 也在根层获取并传入 Library 与 PlayerScreen，使播放器队列弹窗能复用音乐库扫描结果。
 * Settings 的 ViewModel 由对应 `composable(...)` 使用 `hiltViewModel()` 获取。
 *
 * 路由切换通过 [navigateTopLevel] 设置 `launchSingleTop = true`、`restoreState = true` 并
 * `popUpTo(graph.startDestination) { saveState = true }`，避免重复实例化、保留 LazyList
 * 滚动位置与搜索关键字（Req 14.6）。
 */
@Composable
fun DeckmusicRoot(
    themeSettings: AppThemeSettings,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onAccentColorChange: (AccentColorPreset) -> Unit,
    onMonetColorSourceChange: (MonetColorSource) -> Unit,
    onCustomSeedColorChange: (Int) -> Unit,
    onImageSeedColorChange: (Int) -> Unit,
    onLockScreenEnabledChange: (Boolean) -> Unit,
    onNotificationStyleChange: (NotificationBarStyle) -> Unit,
    onAppleMusicStyleCoverChange: (Boolean) -> Unit = {},
    onBlurredPlayerBackgroundChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // Activity scope —— BottomNavigationBar / MiniPlayer / PlayerScreen 共享同一实例。
    val playerViewModel: PlayerViewModel = hiltViewModel()
    val libraryViewModel: LibraryViewModel = hiltViewModel()
    val playerState by playerViewModel.state.collectAsStateWithLifecycle()
    val visibleSongs by libraryViewModel.visibleSongs.collectAsStateWithLifecycle()
    var hasInitializedFirstSong by rememberSaveable { mutableStateOf(false) }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(playerState.isFullPlayerExpanded) {
        if (playerState.isFullPlayerExpanded) {
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
    }

    LaunchedEffect(visibleSongs, playerState.currentSong) {
        if (!hasInitializedFirstSong && playerState.currentSong == null && visibleSongs.isNotEmpty()) {
            playerViewModel.initializeQueueIfIdle(visibleSongs)
            hasInitializedFirstSong = true
        }
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: NavRoutes.LIBRARY
    var isSettingsSubPage by rememberSaveable { mutableStateOf(false) }
    val showBottomBar = !(currentRoute == NavRoutes.SETTINGS && isSettingsSubPage)
    val showMiniPlayer = showBottomBar && (!isSettingsSubPage)

    val glassBackdrop = rememberPrismalGlassLayer()

    val rootBackground = MaterialTheme.colorScheme.background

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(rootBackground),
    ) {
            SafeAreaScaffold {
                // 底层：Scaffold + 底部导航 + NavHost + 悬浮 MiniPlayer。
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = androidx.compose.ui.graphics.Color.Transparent,
                    contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
                    contentColor = MaterialTheme.colorScheme.onBackground,
                    bottomBar = {
                        if (showBottomBar) {
                            LiquidGlassBottomBar(
                                currentRoute = currentRoute,
                                isFullPlayerExpanded = playerState.isFullPlayerExpanded,
                                backdrop = glassBackdrop,
                                accentColor = Color(0xFF0455E5),
                                onLibraryClick = {
                                    navController.navigateTopLevel(NavRoutes.LIBRARY)
                                },
                                onExploreClick = {
                                    navController.navigateTopLevel(NavRoutes.EXPLORE)
                                },
                                onNowPlayingClick = playerViewModel::expandFullPlayer,
                                onSettingsClick = {
                                    navController.navigateTopLevel(NavRoutes.SETTINGS)
                                },
                            )
                        }
                    },
                ) { innerPadding: PaddingValues ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(rootBackground),
                    ) {
                        DeckmusicNavHost(
                            navController = navController,
                            libraryViewModel = libraryViewModel,
                            playerViewModel = playerViewModel,
                            themeSettings = themeSettings,
                            onThemeModeChange = onThemeModeChange,
                            onAccentColorChange = onAccentColorChange,
                            onMonetColorSourceChange = onMonetColorSourceChange,
                            onCustomSeedColorChange = onCustomSeedColorChange,
                            onImageSeedColorChange = onImageSeedColorChange,
                            onLockScreenEnabledChange = onLockScreenEnabledChange,
                            onNotificationStyleChange = onNotificationStyleChange,
                            onAppleMusicStyleCoverChange = onAppleMusicStyleCoverChange,
                            onBlurredPlayerBackgroundChange = onBlurredPlayerBackgroundChange,
                            onSettingsSubPageChange = { isSettingsSubPage = it },
                            modifier = Modifier
                                .fillMaxSize()
                                .prismalGlassLayer(glassBackdrop)
                                .padding(
                                    top = innerPadding.calculateTopPadding(),
                                    bottom = 0.dp
                                ),
                        )
                        if (showMiniPlayer) {
                            MiniPlayer(
                                state = playerState,
                                backdrop = glassBackdrop,
                                appleMusicStyleCoverEnabled = themeSettings.appleMusicStyleCoverEnabled,
                                onExpand = playerViewModel::expandFullPlayer,
                                onOpenQueue = playerViewModel::expandQueue,
                                onSeek = playerViewModel::seekTo,
                                onPlayPauseToggle = playerViewModel::togglePlayPause,
                                onNext = playerViewModel::next,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = if (showBottomBar) innerPadding.calculateBottomPadding() else 0.dp),
                            )
                        }
                    }
                }
            }

            // 顶层：全屏播放器抽屉。放在 SafeAreaScaffold 外层，使透明状态栏能显示播放器背景。
            PlayerScreen(
                modifier = Modifier.fillMaxSize(),
                viewModel = playerViewModel,
                librarySongs = visibleSongs,
                appleMusicStyleCoverEnabled = themeSettings.appleMusicStyleCoverEnabled,
                blurredPlayerBackgroundEnabled = themeSettings.blurredPlayerBackgroundEnabled,
            )
    }
}

/**
 * 在底部导航三个一级入口之间切换路由。
 *
 * 使用 `launchSingleTop = true` 避免对同一目的地重复入栈；`restoreState = true` 与
 * `popUpTo(startDestination) { saveState = true }` 共同保留每个入口子图的内部状态
 * （包含 `LibraryViewModel.searchQuery` 与 `LazyListState`，Req 14.6）。
 */
private fun NavHostController.navigateTopLevel(route: String) {
    if (currentDestination?.route == route) return
    val options = navOptions {
        launchSingleTop = true
        restoreState = true
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
    }
    navigate(route, options)
}
