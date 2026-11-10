@file:Suppress("DEPRECATION_ERROR")

package com.deckmusic.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewHeadline
import androidx.compose.material.icons.filled.ViewModule
import androidx.compose.material.ripple.rememberRipple
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * 按钮数据描述对象，适用于操作型与数据驱动型按钮组。
 *
 * @param id 按钮唯一标识（如操作代号）
 * @param icon 图标向量
 * @param contentDescription 无障碍屏幕朗读描述，不可为空
 * @param enabled 是否可点击交互
 * @param tooltip 可选提示文本
 */
data class AppIconButtonData(
    val id: String,
    val icon: ImageVector,
    val contentDescription: String,
    val enabled: Boolean = true,
    val tooltip: String? = null,
)

/**
 * 独立的 Material 3 Button Group 风格图标按钮组件。
 *
 * 核心视觉特征：
 * 1. 独立圆角矩形按钮，默认 52dp 尺寸（保障 >= 48dp 无障碍触控热区与良好视觉占比），圆角 18dp；
 * 2. 默认状态采用 [containerColor]（如 [MaterialTheme.colorScheme.secondaryContainer]）浅色容器；
 * 3. 选中（Selected）状态下保持原有容器色底色，并在按钮内边缘渲染明显的 [selectedColor] 强调色描边（约 3.5~4dp），
 *    通过 Compose 内部描边绘制，绝不因描边出现而改变外部布局排版或挤压周围元素；
 * 4. 颜色与描边均采用物理弹簧过渡动画，状态切换平滑自然。
 */
@Composable
fun AppIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    selectedColor: Color = MaterialTheme.colorScheme.primary,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    size: Dp = 52.dp,
    iconSize: Dp = 22.dp,
    shape: Shape = RoundedCornerShape(18.dp),
    borderWidth: Dp = 3.5.dp,
    role: Role = Role.Button,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val targetContainerColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
        else -> containerColor
    }

    val targetContentColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        selected -> selectedColor
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }

    val targetBorderColor = when {
        !enabled -> Color.Transparent
        selected -> selectedColor
        else -> Color.Transparent
    }

    val targetBorderWidth = if (selected && enabled) borderWidth else 0.dp

    val animatedContainerColor by animateColorAsState(
        targetValue = targetContainerColor,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "AppIconButton_ContainerColor",
    )
    val animatedContentColor by animateColorAsState(
        targetValue = targetContentColor,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "AppIconButton_ContentColor",
    )
    val animatedBorderColor by animateColorAsState(
        targetValue = targetBorderColor,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "AppIconButton_BorderColor",
    )
    val animatedBorderWidth by animateDpAsState(
        targetValue = targetBorderWidth,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "AppIconButton_BorderWidth",
    )

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(color = animatedContainerColor, shape = shape)
            .border(
                width = animatedBorderWidth,
                color = animatedBorderColor,
                shape = shape,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = rememberRipple(),
                enabled = enabled,
                onClick = onClick,
            )
            .semantics {
                this.contentDescription = contentDescription
                this.role = role
                if (role == Role.RadioButton || role == Role.Tab) {
                    this.selected = selected
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = animatedContentColor,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * 独立的 Material 3 Button Group 风格文字按钮。
 *
 * 核心视觉特征与 [AppIconButton] 一致：
 * 独立圆角矩形，默认使用 [containerColor] 背景，选中时增加 [selectedColor] 明显描边，
 * 绝不改变按钮几何尺寸或破坏间距。
 */
@Composable
fun AppTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    selectedColor: Color = MaterialTheme.colorScheme.primary,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    selectedContentColor: Color = Color.Black,
    height: Dp = 44.dp,
    shape: Shape = RoundedCornerShape(16.dp),
    borderWidth: Dp = 0.dp,
    horizontalPadding: Dp = 12.dp,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val targetContainerColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
        selected -> selectedColor
        else -> containerColor
    }

    val targetContentColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        selected -> selectedContentColor
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }

    val targetBorderColor = when {
        !enabled -> Color.Transparent
        selected && borderWidth > 0.dp -> selectedColor
        else -> Color.Transparent
    }

    val targetBorderWidth = if (selected && enabled) borderWidth else 0.dp

    val animatedContainerColor by animateColorAsState(
        targetValue = targetContainerColor,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "AppTextButton_ContainerColor",
    )
    val animatedContentColor by animateColorAsState(
        targetValue = targetContentColor,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "AppTextButton_ContentColor",
    )
    val animatedBorderColor by animateColorAsState(
        targetValue = targetBorderColor,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "AppTextButton_BorderColor",
    )
    val animatedBorderWidth by animateDpAsState(
        targetValue = targetBorderWidth,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "AppTextButton_BorderWidth",
    )

    Box(
        modifier = modifier
            .height(height)
            .clip(shape)
            .background(color = animatedContainerColor, shape = shape)
            .border(
                width = animatedBorderWidth,
                color = animatedBorderColor,
                shape = shape,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = rememberRipple(),
                enabled = enabled,
                onClick = onClick,
            )
            .semantics {
                this.contentDescription = text
                this.role = Role.RadioButton
                this.selected = selected
            }
            .padding(horizontal = horizontalPadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Normal,
            color = animatedContentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 单选文字/分类按钮组（Single-Choice Text Button Group）。
 *
 * 适用于：
 * - 音乐库主界面分段标签（歌曲、专辑、文件夹、艺术家）—— 设置 [fillMaxWidthEvenly] = true 铺满
 * - 音乐库搜索界面的音源过滤栏（全部、网易云、QQ音乐、酷我、本地歌曲等）—— 设置 [scrollable] = true 滑动
 *
 * @param selectedColor 选中时的高亮色（可传入迷你播放器的动态取色）
 */
@Composable
fun <T> AppSingleChoiceTextButtonGroup(
    items: List<T>,
    selectedItem: T,
    onItemSelected: (T) -> Unit,
    itemLabel: (T) -> String,
    modifier: Modifier = Modifier,
    selectedColor: Color = MaterialTheme.colorScheme.primary,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    selectedContentColor: Color = Color.Black,
    enabled: Boolean = true,
    height: Dp = 44.dp,
    shape: Shape = RoundedCornerShape(16.dp),
    borderWidth: Dp = 0.dp,
    spacing: Dp = 8.dp,
    fillMaxWidthEvenly: Boolean = false,
    scrollable: Boolean = false,
) {
    val selectedIndex = items.indexOf(selectedItem).coerceAtLeast(0)
    val scrollState = rememberScrollState()

    var itemPositions by remember { mutableStateOf(listOf<Rect>()) }
    var containerPosition by remember { mutableStateOf(Rect.Zero) }

    if (scrollable) {
        LaunchedEffect(selectedIndex, itemPositions, containerPosition) {
            if (itemPositions.isNotEmpty() && selectedIndex < itemPositions.size) {
                val targetRect = itemPositions[selectedIndex]
                if (targetRect != Rect.Zero && containerPosition != Rect.Zero) {
                    val targetPosition = targetRect.left - containerPosition.left
                    val centerOffset = (targetPosition + targetRect.width / 2f) - 180f
                    if (centerOffset > 0f) {
                        scrollState.animateScrollTo(centerOffset.roundToInt())
                    } else {
                        scrollState.animateScrollTo(0)
                    }
                }
            }
        }
    }

    val rowModifier = if (scrollable) {
        modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .onGloballyPositioned { coordinates ->
                containerPosition = coordinates.boundsInWindow()
            }
    } else {
        modifier.fillMaxWidth()
    }

    Row(
        modifier = rowModifier,
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { index, item ->
            val isSelected = item == selectedItem
            val buttonModifier = if (fillMaxWidthEvenly) {
                Modifier.weight(1f)
            } else if (scrollable) {
                Modifier.onGloballyPositioned { coordinates ->
                    val rect = coordinates.boundsInWindow()
                    itemPositions = itemPositions.toMutableList().apply {
                        if (index < size) {
                            this[index] = rect
                        } else {
                            while (size < index) add(Rect.Zero)
                            add(rect)
                        }
                    }
                }
            } else {
                Modifier
            }

            AppTextButton(
                text = itemLabel(item),
                selected = isSelected,
                enabled = enabled,
                selectedColor = selectedColor,
                containerColor = containerColor,
                selectedContentColor = selectedContentColor,
                height = height,
                shape = shape,
                borderWidth = borderWidth,
                horizontalPadding = if (fillMaxWidthEvenly) 6.dp else 12.dp,
                onClick = { onItemSelected(item) },
                modifier = buttonModifier,
            )
        }
    }
}

/**
 * 单选模式图标按钮组（Single-Choice Icon Button Group）。
 *
 * 适用于：
 * - 列表 / 网格视图切换
 * - 排序模式单选等互斥选择场景
 */
@Composable
fun <T> AppSingleChoiceIconButtonGroup(
    items: List<T>,
    selectedItem: T,
    onItemSelected: (T) -> Unit,
    itemIcon: (T) -> ImageVector,
    itemDescription: (T) -> String,
    modifier: Modifier = Modifier,
    selectedColor: Color = MaterialTheme.colorScheme.primary,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    enabled: Boolean = true,
    size: Dp = 52.dp,
    iconSize: Dp = 22.dp,
    spacing: Dp = 10.dp,
    scrollable: Boolean = true,
    shape: Shape = RoundedCornerShape(18.dp),
    borderWidth: Dp = 3.5.dp,
) {
    val rowModifier = if (scrollable) {
        modifier.horizontalScroll(rememberScrollState())
    } else {
        modifier
    }

    Row(
        modifier = rowModifier,
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { item ->
            val isSelected = item == selectedItem
            AppIconButton(
                icon = itemIcon(item),
                contentDescription = itemDescription(item),
                selected = isSelected,
                enabled = enabled,
                selectedColor = selectedColor,
                containerColor = containerColor,
                size = size,
                iconSize = iconSize,
                shape = shape,
                borderWidth = borderWidth,
                role = Role.RadioButton,
                onClick = { onItemSelected(item) },
            )
        }
    }
}

/**
 * 多选模式图标按钮组（Multi-Choice Icon Button Group）。
 *
 * 适用于筛选过滤等可多项并存的场景。
 */
@Composable
fun <T> AppMultiChoiceIconButtonGroup(
    items: List<T>,
    selectedItems: Set<T>,
    onToggleItem: (T) -> Unit,
    itemIcon: (T) -> ImageVector,
    itemDescription: (T) -> String,
    modifier: Modifier = Modifier,
    selectedColor: Color = MaterialTheme.colorScheme.primary,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    enabled: Boolean = true,
    size: Dp = 52.dp,
    iconSize: Dp = 22.dp,
    spacing: Dp = 10.dp,
    scrollable: Boolean = true,
    shape: Shape = RoundedCornerShape(18.dp),
    borderWidth: Dp = 3.5.dp,
) {
    val rowModifier = if (scrollable) {
        modifier.horizontalScroll(rememberScrollState())
    } else {
        modifier
    }

    Row(
        modifier = rowModifier,
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { item ->
            val isSelected = item in selectedItems
            AppIconButton(
                icon = itemIcon(item),
                contentDescription = itemDescription(item),
                selected = isSelected,
                enabled = enabled,
                selectedColor = selectedColor,
                containerColor = containerColor,
                size = size,
                iconSize = iconSize,
                shape = shape,
                borderWidth = borderWidth,
                role = Role.Checkbox,
                onClick = { onToggleItem(item) },
            )
        }
    }
}

/**
 * 操作型图标按钮组（Action Icon Button Group）。
 *
 * 适用于：
 * - 批量操作栏（播放、收藏、下载、删除、取消等）
 * - 详情页操作组
 */
@Composable
fun AppActionIconButtonGroup(
    actions: List<AppIconButtonData>,
    onActionClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    selectedActionId: String? = null,
    selectedColor: Color = MaterialTheme.colorScheme.primary,
    containerColor: Color = MaterialTheme.colorScheme.secondaryContainer,
    size: Dp = 52.dp,
    iconSize: Dp = 22.dp,
    spacing: Dp = 10.dp,
    scrollable: Boolean = true,
    shape: Shape = RoundedCornerShape(18.dp),
    borderWidth: Dp = 3.5.dp,
) {
    val rowModifier = if (scrollable) {
        modifier.horizontalScroll(rememberScrollState())
    } else {
        modifier
    }

    Row(
        modifier = rowModifier,
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        actions.forEach { action ->
            AppIconButton(
                icon = action.icon,
                contentDescription = action.contentDescription,
                selected = action.id == selectedActionId,
                enabled = action.enabled,
                selectedColor = selectedColor,
                containerColor = containerColor,
                size = size,
                iconSize = iconSize,
                shape = shape,
                borderWidth = borderWidth,
                role = Role.Button,
                onClick = { onActionClick(action.id) },
            )
        }
    }
}

// region Previews

@Preview(name = "M3 Button Group - Actions (Reference Pattern)", showBackground = true)
@Composable
private fun AppActionIconButtonGroupPreview() {
    MaterialTheme {
        Surface(modifier = Modifier.size(width = 360.dp, height = 120.dp)) {
            var selectedId by remember { mutableStateOf("archive") }
            val actions = listOf(
                AppIconButtonData("archive", Icons.Filled.Archive, "归档 / 下载"),
                AppIconButtonData("delete", Icons.Filled.Delete, "删除"),
                AppIconButtonData("mail", Icons.Filled.Mail, "邮件 / 分享"),
                AppIconButtonData("more", Icons.Filled.MoreVert, "更多操作"),
            )

            Box(contentAlignment = Alignment.Center) {
                AppActionIconButtonGroup(
                    actions = actions,
                    selectedActionId = selectedId,
                    onActionClick = { selectedId = it },
                )
            }
        }
    }
}

@Preview(name = "M3 Button Group - Single Choice (View Modes)", showBackground = true)
@Composable
private fun AppSingleChoiceIconButtonGroupPreview() {
    MaterialTheme {
        Surface(modifier = Modifier.size(width = 360.dp, height = 120.dp)) {
            var selectedMode by remember { mutableStateOf("grid") }
            val modes = listOf("list", "headline", "grid")

            Box(contentAlignment = Alignment.Center) {
                AppSingleChoiceIconButtonGroup(
                    items = modes,
                    selectedItem = selectedMode,
                    onItemSelected = { selectedMode = it },
                    itemIcon = { mode ->
                        when (mode) {
                            "list" -> Icons.Filled.ViewHeadline
                            "headline" -> Icons.Filled.ViewAgenda
                            else -> Icons.Filled.ViewModule
                        }
                    },
                    itemDescription = { mode ->
                        when (mode) {
                            "list" -> "列表视图"
                            "headline" -> "大图视图"
                            else -> "网格视图"
                        }
                    },
                )
            }
        }
    }
}

@Preview(name = "M3 Button Group - Text Tabs (Library Sections)", showBackground = true)
@Composable
private fun AppSingleChoiceTextButtonGroupPreview() {
    MaterialTheme {
        Surface(modifier = Modifier.size(width = 360.dp, height = 120.dp)) {
            var selectedSection by remember { mutableStateOf("歌曲") }
            val sections = listOf("歌曲", "专辑", "文件夹", "艺术家")

            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(16.dp)) {
                AppSingleChoiceTextButtonGroup(
                    items = sections,
                    selectedItem = selectedSection,
                    onItemSelected = { selectedSection = it },
                    itemLabel = { it },
                    fillMaxWidthEvenly = true,
                )
            }
        }
    }
}

// endregion
