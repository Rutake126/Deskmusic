package com.deckmusic.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * 可水平滑动的胶囊分段控制器组件（Scrollable Deck Segmented Controller）。
 *
 * 延续 [DeckSegmentedController] 的核心设计规范：
 * 1. 外层表面为全胶囊形状 (RoundedCornerShape(50.dp))，底色为 [MaterialTheme.colorScheme.surfaceVariant]；
 * 2. 滑块指示器底色为 [MaterialTheme.colorScheme.inversePrimary]，同样为全胶囊形状；
 * 3. 采用 Animatable + spring 弹性物理动画平移滑块；
 * 4. 适配多项选项（支持水平平滑滑动），并在选中时自动滚动至可视范围。
 */
@Composable
fun <T> ScrollableDeckSegmentedController(
    items: List<T>,
    selectedItem: T,
    onItemSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    itemLabel: (T) -> String,
) {
    val selectedIndex = items.indexOf(selectedItem).coerceAtLeast(0)
    val scrollState = rememberScrollState()

    var itemPositions by remember { mutableStateOf(listOf<Rect>()) }
    var containerPosition by remember { mutableStateOf(Rect.Zero) }
    val animatedPosition = remember { Animatable(0f) }
    var selectedWidth by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(selectedIndex, itemPositions, containerPosition) {
        if (itemPositions.isNotEmpty() && selectedIndex < itemPositions.size) {
            val targetRect = itemPositions[selectedIndex]
            if (targetRect != Rect.Zero && containerPosition != Rect.Zero) {
                val targetPosition = targetRect.left - containerPosition.left
                selectedWidth = targetRect.width
                animatedPosition.animateTo(
                    targetValue = targetPosition,
                    animationSpec = spring(
                        dampingRatio = 0.8f,
                        stiffness = Spring.StiffnessLow,
                    ),
                )
                // 自动平滑滚动使得当前选中的 Tab 处于可视中心偏左位置
                val centerOffset = (targetPosition + targetRect.width / 2f) - 180f
                if (centerOffset > 0f) {
                    scrollState.animateScrollTo(centerOffset.roundToInt())
                } else {
                    scrollState.animateScrollTo(0)
                }
            }
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .background(
                    MaterialTheme.colorScheme.surfaceVariant,
                    RoundedCornerShape(50.dp),
                )
                .onGloballyPositioned { coordinates ->
                    containerPosition = coordinates.boundsInWindow()
                },
        ) {
            val indicatorPadding = 4.dp

            if (itemPositions.isNotEmpty() && selectedWidth > 0f) {
                val density = LocalDensity.current

                Box(
                    modifier = Modifier
                        .offset { IntOffset(animatedPosition.value.roundToInt(), 0) }
                        .width(with(density) { selectedWidth.toDp() })
                        .padding(vertical = indicatorPadding)
                        .height(40.dp)
                        .shadow(1.5.dp, RoundedCornerShape(50.dp))
                        .background(
                            MaterialTheme.colorScheme.inversePrimary,
                            RoundedCornerShape(50.dp),
                        ),
                )
            }

            Row(
                modifier = Modifier.align(Alignment.CenterStart),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEachIndexed { index, option ->
                    val isSelected = index == selectedIndex
                    Box(
                        modifier = Modifier
                            .height(40.dp)
                            .padding(horizontal = indicatorPadding)
                            .onGloballyPositioned { coordinates ->
                                val rect = coordinates.boundsInWindow()
                                itemPositions = itemPositions.toMutableList().apply {
                                    if (index < size) {
                                        this[index] = rect
                                    } else {
                                        while (size < index) {
                                            add(Rect.Zero)
                                        }
                                        add(rect)
                                    }
                                }
                            }
                            .clip(RoundedCornerShape(50.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                onItemSelected(option)
                            }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = itemLabel(option),
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.Center),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
