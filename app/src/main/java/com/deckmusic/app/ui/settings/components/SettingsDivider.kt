package com.deckmusic.app.ui.settings.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 设置容器内项间分割线（克制、高雅、微透明、带缩进对齐标题起点）
 */
@Composable
fun SettingsDivider(
    modifier: Modifier = Modifier,
    startIndent: Dp = 58.dp,
    endIndent: Dp = 0.dp,
    thickness: Dp = 0.5.dp,
    color: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f),
) {
    HorizontalDivider(
        modifier = modifier.padding(start = startIndent, end = endIndent),
        thickness = thickness,
        color = color,
    )
}
