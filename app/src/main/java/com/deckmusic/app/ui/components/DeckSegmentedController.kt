package com.deckmusic.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
 * 完全基于 Medium 文章第五个方案实现的 Fully Animated Segmented Controller：
 *
 * 1. 采用 RoundedCornerShape(50.dp) 的全胶囊外壳与滑块设计；
 * 2. 运行时通过 onGloballyPositioned 与 boundsInWindow() 测量容器及每个 Segment 尺寸；
 * 3. 采用 Animatable 与 spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessLow) 物理弹性动画平移；
 * 4. 滑块采用 MaterialTheme.colorScheme.inversePrimary 与 RoundedCornerShape(50.dp)；
 * 5. 内部每个分段高度固定 40.dp，左右带 4.dp 内边距与 SpaceEvenly 均分。
 */
@Composable
fun <T> DeckSegmentedController(
    items: List<T>,
    selectedItem: T,
    onItemSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    itemLabel: (T) -> String,
) {
    val selectedIndex = items.indexOf(selectedItem).coerceAtLeast(0)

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
                        stiffness = Spring.StiffnessLow
                    )
                )
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .background(
                MaterialTheme.colorScheme.surfaceVariant,
                RoundedCornerShape(50.dp)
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
                        RoundedCornerShape(50.dp)
                    )
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.Center),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { index, option ->
                val isSelected = index == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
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
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = itemLabel(option),
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }
        }
    }
}
