package com.deckmusic.app.ui.settings.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Deckmusic 标准设置容器 (20dp 圆角纯白/暗灰卡片)
 * 规范要求：全局底色为浅灰色，浅色模式下卡片背景固定为纯白色，深色模式下使用 surfaceContainer。
 * - 浅色模式: 纯白背景 (#FFFFFF) + 1dp 微投影 + 0.55 alpha 轮廓边框
 * - 深色模式: surfaceContainer (#161F2E)
 * - 默认圆角: 20dp (MainContainerCornerRadius)
 * - 内部 padding: 0dp，由子 Row 组件自行处理内边距与水波纹
 */
@Composable
fun SettingsContainer(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(SettingsTokens.MainContainerCornerRadius),
    color: Color? = null,
    tonalElevation: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.background.luminance() <= 0.5f
    val containerColor = color ?: if (isDark) colorScheme.surfaceContainer else Color.White
    val shadowElevation = if (isDark) 0.dp else 1.dp
    val border = if (isDark) null else BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.5f))

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape),
        shape = shape,
        color = containerColor,
        tonalElevation = tonalElevation,
        shadowElevation = shadowElevation,
        border = border,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            content = content,
        )
    }
}
