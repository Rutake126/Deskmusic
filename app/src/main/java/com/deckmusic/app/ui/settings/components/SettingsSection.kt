package com.deckmusic.app.ui.settings.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Deckmusic 分组标题与内容组
 * 遵循设计规范 §5、§6、§10：
 * - 标题字体: 14sp Medium, onSurfaceVariant
 * - 标题与容器间距: 12dp
 * - 下外边距: 28dp (SectionSpacing)
 */
@Composable
fun SettingsSection(
    modifier: Modifier = Modifier,
    title: String? = null,
    @StringRes titleRes: Int? = null,
    icon: ImageVector? = null,
    action: (@Composable () -> Unit)? = null,
    cardVisible: Boolean = true,
    bottomSpacing: Dp = SettingsTokens.SectionSpacing,
    titleSpacing: Dp = SettingsTokens.SectionTitleToContainer,
    content: @Composable ColumnScope.() -> Unit,
) {
    val displayTitle = title ?: titleRes?.let { stringResource(it) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = bottomSpacing),
    ) {
        if (displayTitle != null || icon != null || action != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = 4.dp,
                        vertical = 0.dp,
                    )
                    .padding(bottom = titleSpacing),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (icon != null) {
                        Icon(
                            imageVector = icon,
                            contentDescription = displayTitle,
                            modifier = Modifier.size(SettingsTokens.IconSize),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (displayTitle != null) {
                        Text(
                            text = displayTitle,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = SettingsTokens.SectionHeaderFontSize,
                                lineHeight = SettingsTokens.SectionHeaderLineHeight,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (action != null) {
                    action()
                }
            }
        }

        if (cardVisible) {
            SettingsContainer(content = content)
        }
    }
}
