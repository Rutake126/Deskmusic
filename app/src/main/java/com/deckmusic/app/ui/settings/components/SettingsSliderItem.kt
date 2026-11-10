package com.deckmusic.app.ui.settings.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * 设置滑动调节项 (Slider Item)
 * 遵循设计规范 §26、§32：
 * - 适用于连续/步进数值调节（交叉淡化 0~12 秒、过滤时长 10~180 秒等）
 * - 顶部显示标题与实时数值高亮
 */
@Composable
fun SettingsSliderItem(
    title: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    valueFormatter: (Float) -> String,
    modifier: Modifier = Modifier,
    steps: Int = 0,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                horizontal = SettingsTokens.ItemHorizontalPadding,
                vertical = SettingsTokens.ItemVerticalPadding,
            ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = SettingsTokens.ItemTitleFontSize,
                    lineHeight = SettingsTokens.ItemTitleLineHeight,
                    fontWeight = FontWeight.Medium,
                ),
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            )
            Text(
                text = valueFormatter(value),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = SettingsTokens.ItemSubtitleFontSize,
                    lineHeight = SettingsTokens.ItemSubtitleLineHeight,
                    fontWeight = FontWeight.Bold,
                ),
                color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
            )
        }

        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = SettingsTokens.ItemSubtitleFontSize,
                    lineHeight = SettingsTokens.ItemSubtitleLineHeight,
                    fontWeight = FontWeight.Normal,
                ),
                color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                modifier = Modifier.padding(top = 2.dp, bottom = 4.dp),
            )
        }

        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
        )
    }
}
