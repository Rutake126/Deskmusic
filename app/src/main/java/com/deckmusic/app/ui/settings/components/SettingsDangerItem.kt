package com.deckmusic.app.ui.settings.components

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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * 危险/破坏性操作行 (Danger Item)
 * 遵循设计规范 §85：
 * - 明确采用 MaterialTheme.colorScheme.error 警示色
 * - 适用于退出登录、清除缓存、删除配置等高危操作
 */
@Composable
fun SettingsDangerItem(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = SettingsTokens.RowMinHeight)
            .clickable(enabled = enabled, onClick = onClick)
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
                    tint = if (enabled) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.error.copy(alpha = 0.38f),
                )
                Spacer(modifier = Modifier.width(16.dp))
            }
            Column(
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = SettingsTokens.ItemTitleFontSize,
                        lineHeight = SettingsTokens.ItemTitleLineHeight,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = if (enabled) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.error.copy(alpha = 0.38f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = SettingsTokens.ItemSubtitleFontSize,
                            lineHeight = SettingsTokens.ItemSubtitleLineHeight,
                            fontWeight = FontWeight.Normal,
                        ),
                        color = if (enabled) MaterialTheme.colorScheme.error.copy(alpha = 0.75f) else MaterialTheme.colorScheme.error.copy(alpha = 0.28f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
}
