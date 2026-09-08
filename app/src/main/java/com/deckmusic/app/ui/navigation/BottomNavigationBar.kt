package com.deckmusic.app.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.deckmusic.app.R

/**
 * 应用底部三段式图标导航栏。
 *
 * 这是一个纯 UI Composable：它不感知 NavController 或 PlayerViewModel，仅暴露
 * `currentRoute`、`isFullPlayerExpanded` 与三个回调。实际的导航与抽屉展开动作由
 * [com.deckmusic.app.ui.DeckmusicRoot] 在装配层接线。
 *
 * 选中规则：
 * - 没选中显示描边图标（Outlined），选中显示实心图标（Filled）。
 * - 移除原有指示器背景胶囊，保持极简选中态。
 *
 * @param currentRoute 当前 NavHost 的路由（来自 `navController.currentBackStackEntryAsState`）。
 * @param isFullPlayerExpanded 全屏播放器抽屉是否处于展开状态（来自 [com.deckmusic.app.ui.player.PlayerUiState.isFullPlayerExpanded]）。
 * @param onLibraryClick 点击“音乐库”入口的回调。
 * @param onNowPlayingClick 点击“播放中”入口的回调。
 * @param onSettingsClick 点击“设置”入口的回调。
 */
@Composable
fun BottomNavigationBar(
    currentRoute: String,
    isFullPlayerExpanded: Boolean,
    onLibraryClick: () -> Unit,
    onExploreClick: () -> Unit,
    onNowPlayingClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val libraryHighlighted = !isFullPlayerExpanded && currentRoute == NavRoutes.LIBRARY
    val exploreHighlighted = !isFullPlayerExpanded && currentRoute == NavRoutes.EXPLORE
    val nowPlayingHighlighted = isFullPlayerExpanded
    val settingsHighlighted = !isFullPlayerExpanded && currentRoute == NavRoutes.SETTINGS

    NavigationBar(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        NavigationBarItem(
            selected = libraryHighlighted,
            onClick = onLibraryClick,
            colors = navigationBarItemColors(),
            icon = {
                Icon(
                    imageVector = if (libraryHighlighted) Icons.Filled.LibraryMusic else Icons.Outlined.LibraryMusic,
                    contentDescription = stringResource(R.string.nav_library),
                )
            },
        )
        NavigationBarItem(
            selected = exploreHighlighted,
            onClick = onExploreClick,
            colors = navigationBarItemColors(),
            icon = {
                Icon(
                    imageVector = if (exploreHighlighted) Icons.Filled.Explore else Icons.Outlined.Explore,
                    contentDescription = "发现",
                )
            },
        )
        NavigationBarItem(
            selected = nowPlayingHighlighted,
            onClick = onNowPlayingClick,
            colors = navigationBarItemColors(),
            icon = {
                Icon(
                    imageVector = if (nowPlayingHighlighted) Icons.Filled.PlayCircle else Icons.Outlined.PlayCircle,
                    contentDescription = stringResource(R.string.nav_now_playing),
                )
            },
        )
        NavigationBarItem(
            selected = settingsHighlighted,
            onClick = onSettingsClick,
            colors = navigationBarItemColors(),
            icon = {
                Icon(
                    imageVector = if (settingsHighlighted) Icons.Filled.Settings else Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.nav_settings),
                )
            },
        )
    }
}

@Composable
private fun navigationBarItemColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = MaterialTheme.colorScheme.primary,
    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    indicatorColor = Color.Transparent,
)
