package com.deckmusic.app.ui.navigation

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.deckmusic.app.R
import com.styropyr0.prismal.PrismalBackdrop
import com.styropyr0.prismal.components.LocalPrismalBottomTabHighlightedIndex
import com.styropyr0.prismal.components.LocalPrismalTabRenderMode
import com.styropyr0.prismal.components.PrismalGlassBottomTab
import com.styropyr0.prismal.components.PrismalGlassBottomTabs
import com.styropyr0.prismal.components.PrismalTabRenderMode
import com.styropyr0.prismal.specular.PrismalSpecular

/**
 * 通用液态玻璃导航栏容器 [LiquidGlassBottomNavigation]。
 *
 * 包装 [PrismalGlassBottomTabs]，预设针对音乐播放器场景调优的折射率、色散强度与物理水滴反馈。
 */
@Composable
fun LiquidGlassBottomNavigation(
    selectedIndex: () -> Int,
    onTabSelected: (Int) -> Unit,
    backdrop: PrismalBackdrop,
    tabsCount: Int,
    modifier: Modifier = Modifier,
    accentColor: Color = Color(0xFF0455E5),
    blurRadius: Dp = 6.dp,
    refractionHeight: Dp = 16.dp,
    refractionAmount: Dp = 24.dp,
    dropletChromaticAberration: Float = 0.45f,
    dropletRefractionHeight: Dp = 14.dp,
    dropletRefractionAmount: Dp = 16.dp,
    pressGlow: Float = 0.65f,
    content: @Composable RowScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        PrismalGlassBottomTabs(
            selectedTabIndex = selectedIndex,
            onTabSelected = onTabSelected,
            backdrop = backdrop,
            tabsCount = tabsCount,
            blurRadius = blurRadius,
            refractionHeight = refractionHeight,
            refractionAmount = refractionAmount,
            dropletBlurRadius = blurRadius,
            dropletContentScaleY = 0.90f,
            dropletContentScaleX = 0.92f,
            dropletChromaticAberration = dropletChromaticAberration,
            dropletRefractionHeight = 14.dp,
            dropletRefractionAmount = 14.dp,
            pressGlow = pressGlow,
            tintDropletContent = true,
            dropletContentTint = accentColor,
            specular = { PrismalSpecular.Default },
            renderWithLowOverhead = true,
            content = content,
        )
    }
}

/**
 * DeskMusic 专属液态玻璃底部导航栏。
 *
 * 包含 4 个 Tab（音乐库、发现、播放中、设置），与当前路由和全屏播放器联动。
 */
@Composable
fun LiquidGlassBottomBar(
    currentRoute: String,
    isFullPlayerExpanded: Boolean,
    backdrop: PrismalBackdrop,
    onLibraryClick: () -> Unit,
    onExploreClick: () -> Unit,
    onNowPlayingClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = Color(0xFF0455E5),
) {
    val selectedIndex = remember(currentRoute, isFullPlayerExpanded) {
        when {
            isFullPlayerExpanded -> 2 // 播放中
            currentRoute == NavRoutes.LIBRARY -> 0 // 音乐库
            currentRoute == NavRoutes.EXPLORE -> 1 // 发现
            currentRoute == NavRoutes.SETTINGS -> 3 // 设置
            else -> 0
        }
    }

    LiquidGlassBottomNavigation(
        selectedIndex = { selectedIndex },
        onTabSelected = { index ->
            when (index) {
                0 -> onLibraryClick()
                1 -> onExploreClick()
                2 -> onNowPlayingClick()
                3 -> onSettingsClick()
            }
        },
        backdrop = backdrop,
        tabsCount = 4,
        accentColor = accentColor,
        modifier = modifier,
    ) {
        // Tab 0: 音乐库
        LiquidGlassTabItem(
            tabIndex = 0,
            selectedIcon = Icons.Filled.LibraryMusic,
            unselectedIcon = Icons.Outlined.LibraryMusic,
            label = stringResource(R.string.nav_library),
            onClick = onLibraryClick,
        )

        // Tab 1: 发现
        LiquidGlassTabItem(
            tabIndex = 1,
            selectedIcon = Icons.Filled.Explore,
            unselectedIcon = Icons.Outlined.Explore,
            label = "发现",
            onClick = onExploreClick,
        )

        // Tab 2: 播放中
        LiquidGlassTabItem(
            tabIndex = 2,
            selectedIcon = Icons.Filled.PlayCircle,
            unselectedIcon = Icons.Outlined.PlayCircle,
            label = stringResource(R.string.nav_now_playing),
            onClick = onNowPlayingClick,
        )

        // Tab 3: 设置
        LiquidGlassTabItem(
            tabIndex = 3,
            selectedIcon = Icons.Filled.Settings,
            unselectedIcon = Icons.Outlined.Settings,
            label = stringResource(R.string.nav_settings),
            onClick = onSettingsClick,
        )
    }
}

@Composable
private fun RowScope.LiquidGlassTabItem(
    tabIndex: Int,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val renderMode = LocalPrismalTabRenderMode.current
    val highlightedIndex = LocalPrismalBottomTabHighlightedIndex.current()
    val isHighlighted = tabIndex == highlightedIndex

    // 选中图标专属蓝色（#0455E5），未选中图标沉稳素雅
    val iconColor = when {
        renderMode == PrismalTabRenderMode.GlassContent -> Color(0xFF0455E5)
        isHighlighted -> Color(0xFF0455E5)
        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.70f)
    }

    val iconVector = when (renderMode) {
        PrismalTabRenderMode.GlassContent -> selectedIcon
        PrismalTabRenderMode.Base -> if (isHighlighted) selectedIcon else unselectedIcon
    }

    PrismalGlassBottomTab(
        tabIndex = tabIndex,
        onClick = onClick,
    ) {
        Icon(
            imageVector = iconVector,
            contentDescription = label,
            tint = iconColor,
            modifier = Modifier.size(26.dp),
        )
    }
}
