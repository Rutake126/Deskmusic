package com.deckmusic.app.ui.settings.components

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.deckmusic.app.ui.components.DeskSwitch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * 设置开关行 (Switch Row)
 * 严格对齐设计规范 §11、§71：
 * - 整个 Row 整行均可响应点击，自动取反 checked 状态
 * - 最小触控区域: 48dp × 48dp (Row 最小高 64dp)
 * - Switch 具备完备的语义与 contentDescription 无障碍支持
 * - 左右 20dp padding，标题 16sp，副标题 14sp onSurfaceVariant
 */
@Composable
fun SettingsSwitchItem(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = SettingsTokens.RowMinHeight)
            .clickable(
                enabled = enabled,
                onClick = { onCheckedChange(!checked) },
            )
            .padding(
                horizontal = SettingsTokens.ItemHorizontalPadding,
                vertical = SettingsTokens.ItemVerticalPadding,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f, fill = false),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(SettingsTokens.IconSize),
                    tint = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                )
                Spacer(modifier = Modifier.width(16.dp))
            }
            Column(
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.Start,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = SettingsTokens.ItemTitleFontSize,
                        lineHeight = SettingsTokens.ItemTitleLineHeight,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Start,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = SettingsTokens.ItemSubtitleFontSize,
                            lineHeight = SettingsTokens.ItemSubtitleLineHeight,
                            fontWeight = FontWeight.Normal,
                        ),
                        color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        DeskSwitch(
            checked = checked,
            onCheckedChange = null, // 委托给整行点击统一响应
            enabled = enabled,
            modifier = Modifier.defaultMinSize(minWidth = SettingsTokens.MinTouchTargetSize, minHeight = SettingsTokens.MinTouchTargetSize),
        )
    }
}

@Composable
fun SettingsSwitchItem(
    @StringRes titleRes: Int,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    @StringRes subtitleRes: Int? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    SettingsSwitchItem(
        title = stringResource(titleRes),
        subtitle = subtitleRes?.let { stringResource(it) },
        checked = checked,
        onCheckedChange = onCheckedChange,
        icon = icon,
        enabled = enabled,
        modifier = modifier,
    )
}
