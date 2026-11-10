package com.styropyr0.prismal.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.styropyr0.prismal.shapes.PrismalCapsule
import kotlin.math.abs

/**
 * 导航栏 Tab 渲染模式：
 * - [Base]: 普通可见导航栏层，由连续覆盖度平滑隐藏被液滴覆盖的内容，避免与液滴层出现重影。
 * - [GlassContent]: 液滴采样层，完整保留 Tab 内容供 GraphicsLayer 采样。
 */
enum class PrismalTabRenderMode {
    Base,
    GlassContent
}

val LocalPrismalTabRenderMode = staticCompositionLocalOf { PrismalTabRenderMode.Base }

internal val LocalPrismalBottomTabScale = staticCompositionLocalOf { { 1f } }

/** Continuous visual position of the droplet (0f..(tabsCount - 1)). */
val LocalPrismalBottomTabVisualIndex = staticCompositionLocalOf { { 0f } }

/** Index of the tab that should appear selected (follows the droplet while dragging). */
val LocalPrismalBottomTabHighlightedIndex = staticCompositionLocalOf { { 0 } }

/**
 * Single tab item for use inside [PrismalGlassBottomTabs].
 *
 * @param tabIndex 对应 Tab 的序号，用于在 [PrismalTabRenderMode.Base] 模式下平滑遮罩被液滴覆盖的内容。
 */
@Composable
fun RowScope.PrismalGlassBottomTab(
    tabIndex: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val scale = LocalPrismalBottomTabScale.current
    val renderMode = LocalPrismalTabRenderMode.current
    val visualIndex = LocalPrismalBottomTabVisualIndex.current()

    // 基于连续距离的平滑淡出，替代硬切二值 alpha，杜绝临界跳变与重影
    val contentAlpha = when (renderMode) {
        PrismalTabRenderMode.GlassContent -> 1f
        PrismalTabRenderMode.Base -> {
            if (tabIndex >= 0) {
                val distance = abs(visualIndex - tabIndex)
                // smoothstep 在 0.35f 到 0.85f 之间平滑淡入淡出
                val t = ((distance - 0.35f) / 0.50f).coerceIn(0f, 1f)
                val smooth = t * t * (3f - 2f * t)
                val dropletCoverage = 1f - smooth
                (1f - dropletCoverage).coerceIn(0f, 1f)
            } else {
                1f
            }
        }
    }

    val clickableModifier = if (renderMode == PrismalTabRenderMode.Base) {
        Modifier.clickable(
            interactionSource = null,
            indication = null,
            role = Role.Tab,
            onClick = onClick
        )
    } else {
        Modifier
    }

    Column(
        modifier
            .clip(PrismalCapsule())
            .then(clickableModifier)
            .fillMaxHeight()
            .weight(1f)
            .graphicsLayer {
                val s = scale()
                scaleX = s
                scaleY = s
                alpha = contentAlpha
            },
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content
    )
}

/**
 * 兼容未显式传 tabIndex 的调用。
 */
@Composable
fun RowScope.PrismalGlassBottomTab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    PrismalGlassBottomTab(
        tabIndex = -1,
        onClick = onClick,
        modifier = modifier,
        content = content
    )
}
