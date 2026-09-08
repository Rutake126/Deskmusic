package com.deckmusic.app.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deckmusic.app.R
import com.deckmusic.app.util.AppLogCollector

/**
 * 关于页二级子页面定义
 */
enum class AboutSubPage {
    LICENSE,
    BUILD_INFO,
    DEBUG_LOGS,
}

/**
 * Soft Minimal 风格调色板
 */
private data class AboutColorScheme(
    val surface: Color,
    val surface2: Color,
    val textPrimary: Color,
    val textMuted: Color,
    val accent: Color,
    val line: Color,
    val cardBorder: Color,
    val chevColor: Color,
)

@Composable
private fun rememberAboutColorScheme(): AboutColorScheme {
    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.background.luminance() <= 0.5f
    return remember(isDark, colorScheme) {
        if (isDark) {
            AboutColorScheme(
                surface = colorScheme.surfaceContainer,
                surface2 = colorScheme.surfaceContainerHigh,
                textPrimary = colorScheme.onBackground,
                textMuted = colorScheme.onSurfaceVariant,
                accent = colorScheme.primary,
                line = colorScheme.outlineVariant.copy(alpha = 0.35f),
                cardBorder = colorScheme.outlineVariant.copy(alpha = 0.20f),
                chevColor = colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            )
        } else {
            AboutColorScheme(
                surface = Color(0xFFFBFDF9),
                surface2 = Color(0xFFE5EEE6),
                textPrimary = Color(0xFF17231C),
                textMuted = Color(0xFF657168),
                accent = Color(0xFF3F5949),
                line = Color(0xFFDCE5DD),
                cardBorder = Color(0xFFE1E9E2),
                chevColor = Color(0xFF8A958D),
            )
        }
    }
}

/**
 * 关于页面主入口（支持三级子页面流转与系统返回拦截）
 */
@Composable
fun AboutSettingsPage(
    onBackToSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var subPage by rememberSaveable { mutableStateOf<AboutSubPage?>(null) }

    // 拦截物理返回键：子页面返回关于主页，关于主页返回设置主页
    BackHandler(enabled = true) {
        if (subPage != null) {
            subPage = null
        } else {
            onBackToSettings()
        }
    }

    AnimatedContent(
        targetState = subPage,
        modifier = modifier,
        transitionSpec = {
            if (targetState != null && initialState == null) {
                (slideInHorizontally { it } + fadeIn()).togetherWith(slideOutHorizontally { -it / 3 } + fadeOut())
            } else {
                (slideInHorizontally { -it / 3 } + fadeIn()).togetherWith(slideOutHorizontally { it } + fadeOut())
            }
        },
        label = "AboutPageTransition",
    ) { currentSubPage ->
        when (currentSubPage) {
            null -> AboutMainView(
                onBack = onBackToSettings,
                onNavigateTo = { subPage = it },
            )
            AboutSubPage.LICENSE -> AboutLicenseView(
                onBack = { subPage = null },
            )
            AboutSubPage.BUILD_INFO -> AboutBuildInfoView(
                onBack = { subPage = null },
            )
            AboutSubPage.DEBUG_LOGS -> AboutDebugLogsView(
                onBack = { subPage = null },
            )
        }
    }
}

// region 1. 关于主页 (About Main View)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AboutMainView(
    onBack: () -> Unit,
    onNavigateTo: (AboutSubPage) -> Unit,
) {
    val colors = rememberAboutColorScheme()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(modifier = Modifier.height(18.dp))
        // 顶部 Header
        AboutSubPageHeader(
            title = "关于",
            onBack = onBack,
            colors = colors,
        )

        // Hero 区域
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.app_name),
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                letterSpacing = (-0.7).sp,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "简单听歌，自由自在",
                fontSize = 15.sp,
                color = colors.textMuted,
                textAlign = TextAlign.Center,
            )
        }

        // Section 1: 应用
        AboutSection(title = "应用", colors = colors) {
            AboutRowItem(
                title = "版本",
                subtitle = "v" + stringResource(R.string.settings_version_value),
                showChevron = false,
                colors = colors,
                onClick = null,
            )
            AboutRowItem(
                title = "开源许可",
                subtitle = "GNU General Public License v3",
                showChevron = true,
                colors = colors,
                onClick = { onNavigateTo(AboutSubPage.LICENSE) },
                isLast = true,
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Section 2: 开发
        AboutSection(title = "开发", colors = colors) {
            AboutRowItem(
                title = "开发信息",
                subtitle = "构建时间、UUID、运行环境",
                showChevron = true,
                colors = colors,
                onClick = { onNavigateTo(AboutSubPage.BUILD_INFO) },
            )
            AboutRowItem(
                title = "调试日志",
                subtitle = "查看运行时状态与日志",
                showChevron = true,
                colors = colors,
                onClick = { onNavigateTo(AboutSubPage.DEBUG_LOGS) },
                isLast = true,
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Section 3: 致谢
        AboutSection(title = "致谢", colors = colors) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.cardBorder, RoundedCornerShape(20.dp))
                    .padding(16.dp),
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        "开源项目 · FuoEvolve",
                        "开源项目 · NeriPlayer",
                        "Gemini 3.8 Flash",
                        "ChatGPT 网页版",
                    ).forEach { tag ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(colors.surface2)
                                .border(1.dp, colors.cardBorder, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = tag,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.accent,
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(36.dp))

        // Footer
        Text(
            text = "Deckmusic · GPLv3 · Local Music Player",
            fontSize = 12.sp,
            color = colors.textMuted.copy(alpha = 0.85f),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 32.dp),
        )
        Spacer(modifier = Modifier.height(112.dp))
    }
}

// endregion

// region 2. 开源许可子页面 (License View)

@Composable
private fun AboutLicenseView(
    onBack: () -> Unit,
) {
    val colors = rememberAboutColorScheme()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(modifier = Modifier.height(18.dp))
        AboutSubPageHeader(
            title = "开源许可",
            onBack = onBack,
            colors = colors,
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Card 1: 关于开源许可
        AboutCard(colors = colors) {
            Text(
                text = "关于开源许可",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Deckmusic 基于 GNU General Public License Version 3 发布。你可以自由使用、修改和重新分发本软件，但需要遵循 GPLv3 的相关条款。",
                fontSize = 14.sp,
                lineHeight = 23.sp,
                color = colors.textMuted,
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Card 2: 许可证正文
        AboutCard(colors = colors) {
            Text(
                text = "许可证",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
            )
            Spacer(modifier = Modifier.height(10.dp))
            SelectionContainer {
                Text(
                    text = """
GNU GENERAL PUBLIC LICENSE
Version 3, 29 June 2007

Copyright © 2026 Deckmusic

Deckmusic is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation.

This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.

For the complete license text, please refer to the project's LICENSE file.
                    """.trimIndent(),
                    fontSize = 13.sp,
                    lineHeight = 22.sp,
                    fontFamily = FontFamily.Monospace,
                    color = colors.textMuted,
                )
            }
        }

        Spacer(modifier = Modifier.height(112.dp))
    }
}

// endregion

// region 3. 开发信息子页面 (Build Info View)

@Composable
private fun AboutBuildInfoView(
    onBack: () -> Unit,
) {
    val colors = rememberAboutColorScheme()
    val platformArch = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
    val androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(modifier = Modifier.height(18.dp))
        AboutSubPageHeader(
            title = "开发信息",
            onBack = onBack,
            colors = colors,
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Card 1: 构建
        AboutCard(colors = colors) {
            Text(
                text = "构建",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            AboutKvItem(key = "版本", value = "v" + stringResource(R.string.settings_version_value), colors = colors)
            AboutKvItem(key = "编译时间", value = "2026-08-31 17:00:00", colors = colors)
            AboutKvItem(key = "构建 UUID", value = "02a71293-00d8-47fe-b587-01...", colors = colors, isLast = true)
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Card 2: 运行环境
        AboutCard(colors = colors) {
            Text(
                text = "运行环境",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            AboutKvItem(key = "平台", value = androidVersion, colors = colors)
            AboutKvItem(key = "架构", value = platformArch, colors = colors)
            AboutKvItem(key = "播放器", value = "Media3 / ExoPlayer", colors = colors, isLast = true)
        }

        Spacer(modifier = Modifier.height(112.dp))
    }
}

// endregion

// region 4. 调试日志子页面 (Debug Logs View)

@Composable
private fun AboutDebugLogsView(
    onBack: () -> Unit,
) {
    val colors = rememberAboutColorScheme()
    val context = LocalContext.current
    var logs by remember { mutableStateOf(AppLogCollector.getAllLogs()) }
    var selectedFilter by rememberSaveable { mutableStateOf("全部") }
    val filters = listOf("全部", "信息", "警告", "错误")

    val filteredLogs = remember(logs, selectedFilter) {
        if (logs.isBlank()) ""
        else {
            val lines = logs.lines()
            when (selectedFilter) {
                "信息" -> lines.filter { it.contains("INFO", ignoreCase = true) || !it.contains("WARN", ignoreCase = true) && !it.contains("ERR", ignoreCase = true) }.joinToString("\n")
                "警告" -> lines.filter { it.contains("WARN", ignoreCase = true) }.joinToString("\n")
                "错误" -> lines.filter { it.contains("ERROR", ignoreCase = true) || it.contains("FATAL", ignoreCase = true) }.joinToString("\n")
                else -> logs
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(modifier = Modifier.height(18.dp))
        AboutSubPageHeader(
            title = "调试日志",
            onBack = onBack,
            colors = colors,
        )

        Spacer(modifier = Modifier.height(8.dp))

        // Actions 操作按钮
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AboutActionButton(
                text = "复制日志",
                colors = colors,
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val clip = ClipData.newPlainText("deckmusic_logs", logs)
                    clipboard.setPrimaryClip(clip)
                    Toast.makeText(context, "日志已成功复制到剪切板", Toast.LENGTH_SHORT).show()
                },
            )
            AboutActionButton(
                text = "清空",
                colors = colors,
                onClick = {
                    AppLogCollector.clear()
                    logs = ""
                    Toast.makeText(context, "日志已清空", Toast.LENGTH_SHORT).show()
                },
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Filters 筛选标签
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            filters.forEach { filter ->
                val isActive = filter == selectedFilter
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isActive) colors.accent else colors.surface2)
                        .clickable { selectedFilter = filter }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = filter,
                        fontSize = 12.sp,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                        color = if (isActive) Color.White else colors.textMuted,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Logbox 展示卡片
        AboutCard(colors = colors) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                if (filteredLogs.isBlank()) {
                    Text(
                        text = if (logs.isBlank()) "暂无日志记录。播放歌曲后返回此处查看。" else "当前筛选无匹配日志条目。",
                        fontSize = 13.sp,
                        color = colors.textMuted,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                } else {
                    SelectionContainer {
                        Text(
                            text = filteredLogs,
                            fontSize = 11.sp,
                            lineHeight = 18.sp,
                            fontFamily = FontFamily.Monospace,
                            color = colors.textPrimary.copy(alpha = 0.88f),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(112.dp))
    }
}

// endregion

// region 5. 通用 Soft Minimal UI 组件

@Composable
private fun AboutSubPageHeader(
    title: String,
    onBack: () -> Unit,
    colors: AboutColorScheme,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .offset(x = (-8).dp)
                .size(42.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.ChevronLeft,
                contentDescription = stringResource(R.string.action_cancel),
                tint = colors.textPrimary,
                modifier = Modifier.size(28.dp),
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = title,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary,
            letterSpacing = (-0.5).sp,
        )
    }
}

@Composable
private fun AboutSection(
    title: String,
    colors: AboutColorScheme,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
    ) {
        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = colors.textMuted,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
        )
        content()
    }
}

@Composable
private fun AboutRowItem(
    title: String,
    subtitle: String,
    showChevron: Boolean,
    colors: AboutColorScheme,
    onClick: (() -> Unit)?,
    isLast: Boolean = false,
) {
    val rowModifier = Modifier
        .fillMaxWidth()
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(horizontal = 8.dp, vertical = 12.dp)

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = rowModifier,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    fontSize = 13.sp,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (showChevron) {
                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = colors.chevColor,
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        if (!isLast) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.line),
            )
        }
    }
}

@Composable
private fun AboutCard(
    colors: AboutColorScheme,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .border(1.dp, colors.cardBorder, RoundedCornerShape(22.dp))
            .background(colors.surface)
            .padding(20.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun AboutKvItem(
    key: String,
    value: String,
    colors: AboutColorScheme,
    isLast: Boolean = false,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = key,
                fontSize = 14.sp,
                color = colors.textPrimary,
            )
            Text(
                text = value,
                fontSize = 14.sp,
                color = colors.textMuted,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).padding(start = 16.dp),
            )
        }

        if (!isLast) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(colors.line),
            )
        }
    }
}

@Composable
private fun AboutActionButton(
    text: String,
    colors: AboutColorScheme,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(13.dp))
            .background(colors.surface2)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = colors.accent,
        )
    }
}

// endregion
