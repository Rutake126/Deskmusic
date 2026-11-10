package com.deckmusic.app.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import com.styropyr0.prismal.interactive.PrismalSpringMotion
import kotlinx.coroutines.flow.drop
import kotlin.math.abs

/**
 * 极简通透风格的分段选择器 [LiquidGlassSegmentedTabs]。
 *
 * 核心交互与视觉规范（完全对齐底部导航栏）：
 * 1. 轨道底座：轻薄微灰半透胶囊（深色模式为深灰半透），外轮廓带 0.5dp 微弱边线；
 * 2. 悬浮滑块：**淡蓝透明**的高质感胶囊（与底部导航栏常态指示器色调 1:1 一致）；
 * 3. 拖拽逻辑：**滑动指示块内部绝不包含文字**。所有文字均固定在轨道网格上；
 *    指示块在文字下方自由滑行，滑块滑到哪，哪个文字就平滑高亮为科技蓝加粗；
 * 4. 弹性物理：搭载 [PrismalSpringMotion] 阻尼弹性弹簧与切换触感振动反馈。
 */
@Composable
fun <T> LiquidGlassSegmentedTabs(
    items: List<T>,
    selectedItem: T,
    onItemSelected: (T) -> Unit,
    itemLabel: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    accentColor: Color = Color(0xFF0455E5),
    height: Dp = 44.dp,
) {
    val tabsCount = items.size
    if (tabsCount == 0) return

    val selectedIndex = remember(items, selectedItem) {
        items.indexOf(selectedItem).coerceAtLeast(0)
    }

    val labels = items.map { itemLabel(it) }

    val isLightTheme = !isSystemInDarkTheme()
    val density = LocalDensity.current

    // 轨道底座颜色
    val trackBackgroundColor = if (isLightTheme) {
        Color(0xFF787880).copy(alpha = 0.10f)
    } else {
        Color(0xFF2C2C2E).copy(alpha = 0.50f)
    }
    val trackBorderColor = if (isLightTheme) {
        Color(0xFF000000).copy(alpha = 0.05f)
    } else {
        Color(0xFFFFFFFF).copy(alpha = 0.08f)
    }

    // 选中态淡蓝透明滑块颜色（与底部导航栏常态 1:1 一致）
    val indicatorColor = if (isLightTheme) {
        accentColor.copy(alpha = 0.12f)
    } else {
        accentColor.copy(alpha = 0.22f)
    }
    val indicatorBorderColor = if (isLightTheme) {
        accentColor.copy(alpha = 0.18f)
    } else {
        accentColor.copy(alpha = 0.32f)
    }

    val unselectedTextColor = if (isLightTheme) Color(0xFF6B7280) else Color(0xFF9CA3AF)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
        contentAlignment = Alignment.CenterStart,
    ) {
        val totalWidth = constraints.maxWidth.toFloat()
        val insetPx = with(density) { 3.dp.toPx() }
        val availableWidth = (totalWidth - insetPx * 2f).coerceAtLeast(1f)
        val tabWidth = availableWidth / tabsCount

        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val animationScope = rememberCoroutineScope()

        val dampedDragAnimation = remember(animationScope, tabsCount, tabWidth, isLtr) {
            PrismalSpringMotion(
                animationScope = animationScope,
                initialValue = selectedIndex.toFloat(),
                valueRange = 0f..(tabsCount - 1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = 1.06f,
                onDragStarted = {},
                onDragStopped = {
                    val target = targetValue.fastRoundToInt().coerceIn(0, tabsCount - 1)
                    animateToValue(target.toFloat())
                    onItemSelected(items[target])
                },
                onDrag = { _, dragAmount ->
                    val nextValue = (targetValue + dragAmount.x / tabWidth * if (isLtr) 1f else -1f)
                        .fastCoerceIn(0f, (tabsCount - 1).toFloat())
                    updateValue(nextValue)
                }
            )
        }

        val visualIndex = dampedDragAnimation.value
        val highlightedIndex = visualIndex.fastRoundToInt().coerceIn(0, tabsCount - 1)

        val view = LocalView.current
        LaunchedEffect(view) {
            snapshotFlow { highlightedIndex }
                .drop(1)
                .collect {
                    view.performHapticFeedback(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
                            HapticFeedbackConstants.SEGMENT_TICK
                        else HapticFeedbackConstants.CLOCK_TICK
                    )
                }
        }

        LaunchedEffect(selectedIndex) {
            if (selectedIndex != dampedDragAnimation.targetValue.fastRoundToInt()) {
                dampedDragAnimation.animateToValue(selectedIndex.toFloat())
            }
        }

        // -----------------------------------------------------------------
        // 1. 轨道底座（胶囊容器）
        // -----------------------------------------------------------------
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(trackBackgroundColor)
                .border(0.5.dp, trackBorderColor, CircleShape)
        )

        // -----------------------------------------------------------------
        // 2. 纯净淡蓝透明悬浮滑块（无任何文字，滑动逻辑对齐底部导航栏）
        // -----------------------------------------------------------------
        val indicatorHeight = (height - 6.dp).coerceAtLeast(24.dp)
        Box(
            modifier = Modifier
                .padding(horizontal = 3.dp, vertical = 3.dp)
                .graphicsLayer {
                    val x = if (isLtr) visualIndex * tabWidth else totalWidth - insetPx * 2f - (visualIndex + 1f) * tabWidth
                    translationX = x
                }
                .then(dampedDragAnimation.modifier)
                .width(with(density) { tabWidth.toDp() })
                .height(indicatorHeight)
                .shadow(
                    elevation = if (isLightTheme) 1.dp else 2.dp,
                    shape = CircleShape,
                    ambientColor = accentColor.copy(alpha = 0.20f),
                    spotColor = accentColor.copy(alpha = 0.20f),
                )
                .clip(CircleShape)
                .background(indicatorColor)
                .border(1.dp, indicatorBorderColor, CircleShape)
        )

        // -----------------------------------------------------------------
        // 3. 固定在轨道上的文字标签行（滑块滑过时平滑高亮为科技蓝）
        // -----------------------------------------------------------------
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { index, item ->
                val distance = abs(visualIndex - index).coerceIn(0f, 1f)
                val activeFraction = (1f - distance).coerceIn(0f, 1f)
                val textColor = lerp(unselectedTextColor, accentColor, activeFraction)
                val isBold = distance < 0.45f

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = null,
                            indication = null,
                        ) {
                            dampedDragAnimation.animateToValue(index.toFloat())
                            onItemSelected(item)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = labels[index],
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isBold) FontWeight.Bold else FontWeight.Medium,
                        color = textColor,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
