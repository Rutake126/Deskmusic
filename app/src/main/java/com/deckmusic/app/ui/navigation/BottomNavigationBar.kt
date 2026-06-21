package com.deckmusic.app.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.deckmusic.app.R

/**
 * 应用底部三段式图标导航栏。
 *
 * 这是一个纯 UI Composable：它不感知 NavController 或 PlayerViewModel，仅暴露
 * `currentRoute`、`isFullPlayerExpanded` 与三个回调。实际的导航与抽屉展开动作由
 * [com.deckmusic.app.ui.DeckmusicRoot] 在装配层接线（任务 14.3）。
 *
 * 高亮规则（Req 4.5–4.7；Property 10）：
 * - `isFullPlayerExpanded == true` → 高亮“播放中”。
 * - 否则若 [currentRoute] 等于 [NavRoutes.LIBRARY] → 高亮“音乐库”。
 * - 否则若 [currentRoute] 等于 [NavRoutes.SETTINGS] → 高亮“设置”。
 * - 任意时刻三项中恰好一项被高亮。
 *
 * @param currentRoute 当前 NavHost 的路由（来自 `navController.currentBackStackEntryAsState`）。
 * @param isFullPlayerExpanded 全屏播放器抽屉是否处于展开状态（来自 [PlayerUiState.isFullPlayerExpanded]）。
 * @param onLibraryClick 点击“音乐库”入口的回调（应导航到 [NavRoutes.LIBRARY]，Req 4.2）。
 * @param onNowPlayingClick 点击“播放中”入口的回调（应展开全屏播放器，Req 4.4）。
 * @param onSettingsClick 点击“设置”入口的回调（应导航到 [NavRoutes.SETTINGS]）。
 */
@Composable
fun BottomNavigationBar(
    currentRoute: String,
    isFullPlayerExpanded: Boolean,
    onLibraryClick: () -> Unit,
    onNowPlayingClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val libraryHighlighted = !isFullPlayerExpanded && currentRoute == NavRoutes.LIBRARY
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
            colors = spotifyNavigationBarItemColors(),
            icon = {
                Icon(
                    imageVector = Icons.Filled.LibraryMusic,
                    contentDescription = stringResource(R.string.nav_library),
                )
            },
        )
        NavigationBarItem(
            selected = nowPlayingHighlighted,
            onClick = onNowPlayingClick,
            colors = spotifyNavigationBarItemColors(),
            icon = {
                Icon(
                    imageVector = Icons.Filled.PlayCircle,
                    contentDescription = stringResource(R.string.nav_now_playing),
                )
            },
        )
        NavigationBarItem(
            selected = settingsHighlighted,
            onClick = onSettingsClick,
            colors = spotifyNavigationBarItemColors(),
            icon = {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = stringResource(R.string.nav_settings),
                )
            },
        )
    }
}

@Composable
private fun spotifyNavigationBarItemColors() = NavigationBarItemDefaults.colors(
    selectedIconColor = MaterialTheme.colorScheme.primary,
    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
)
