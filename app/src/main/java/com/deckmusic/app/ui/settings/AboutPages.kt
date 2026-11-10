package com.deckmusic.app.ui.settings

import android.os.Build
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deckmusic.app.R

/**
 * 关于页二级子页面定义
 */
enum class AboutSubPage {
    LICENSE,
    BUILD_INFO,
}

/**
 * 关于页面主入口（设置顶级界面卡片分组风格）
 */
@Composable
fun AboutSettingsPage(
    onBackToSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var subPage by rememberSaveable { mutableStateOf<AboutSubPage?>(null) }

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
        }
    }
}

// region 1. 关于主页 (About Main View)

@Composable
private fun AboutMainView(
    onBack: () -> Unit,
    onNavigateTo: (AboutSubPage) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(modifier = Modifier.height(18.dp))

        // 顶部 Header
        AboutSubPageHeader(
            title = "关于软件",
            onBack = onBack,
        )

        // Hero 品牌区域
        val isDark = MaterialTheme.colorScheme.background.luminance() <= 0.5f
        val brandColor = if (isDark) MaterialTheme.colorScheme.onBackground else Zinc700

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = brandColor,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "简单听歌，自由自在",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }

        // Section 1: 应用（白框卡片，版本与开源许可放在一起，带分割线）
        AboutGroupTitle("应用", modifier = Modifier.padding(top = 0.dp))
        AboutSection {
            AboutItemRow(
                title = "版本",
                value = "v" + stringResource(R.string.settings_version_value),
            )
            AboutDivider()
            AboutItemRow(
                title = "开源许可",
                showArrow = true,
                onClick = { onNavigateTo(AboutSubPage.LICENSE) },
            )
        }

        // Section 2: 开发（白框卡片，开发信息去掉副标题灰字）
        AboutGroupTitle("开发")
        AboutSection {
            AboutItemRow(
                title = "开发信息",
                showArrow = true,
                onClick = { onNavigateTo(AboutSubPage.BUILD_INFO) },
            )
        }

        // Section 3: 致谢（合并为一个白框栏，去掉“开源项目”与“AI 协同”小字，两个开源在前、两个AI在后，共四个内容）
        AboutGroupTitle("致谢")
        AboutSection {
            AboutTextRow(text = "PrismalAGSL")
            AboutDivider()
            AboutTextRow(text = "FuoEvolve")
            AboutDivider()
            AboutTextRow(text = "NeriPlayer")
            AboutDivider()
            AboutTextRow(text = "Gemini 3.8 Flash")
            AboutDivider()
            AboutTextRow(text = "ChatGPT 网页版")
        }

        Spacer(modifier = Modifier.height(112.dp))
    }
}

// endregion

// region 2. 开源许可子页面 (License View)

@Composable
private fun AboutLicenseView(
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(modifier = Modifier.height(18.dp))

        AboutSubPageHeader(
            title = "开源许可",
            onBack = onBack,
        )

        AboutGroupTitle("关于开源许可", modifier = Modifier.padding(top = 0.dp))

        AboutSection {
            Text(
                text = "Deckmusic 基于 GNU General Public License Version 3 发布。你可以自由使用、修改和重新分发本软件，但需要遵循 GPLv3 的相关条款。",
                style = MaterialTheme.typography.bodyMedium,
                lineHeight = 22.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            )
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
        )

        AboutGroupTitle("构建", modifier = Modifier.padding(top = 0.dp))
        AboutSection {
            AboutItemRow(
                title = "版本",
                value = "v" + stringResource(R.string.settings_version_value),
            )
            AboutDivider()
            AboutItemRow(
                title = "编译时间",
                value = "2026-08-31 17:00:00",
            )
            AboutDivider()
            AboutItemRow(
                title = "构建 UUID",
                value = "02a71293-00d8-47fe-b587-01...",
            )
        }

        AboutGroupTitle("运行环境")
        AboutSection {
            AboutItemRow(
                title = "平台",
                value = androidVersion,
            )
            AboutDivider()
            AboutItemRow(
                title = "架构",
                value = platformArch,
            )
            AboutDivider()
            AboutItemRow(
                title = "播放器",
                value = "Media3 / ExoPlayer",
            )
        }

        Spacer(modifier = Modifier.height(112.dp))
    }
}

// endregion

// region 4. 设置顶级界面风格核心卡片组件 (Card Primitives)

// 顶级设置主字色 (Zinc 700 优雅深炭灰)
private val Zinc700 = Color(0xFF3F3F46)

private val AboutCardShape = RoundedCornerShape(20.dp)

@Composable
private fun AboutSection(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.background.luminance() <= 0.5f
    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(if (isDark) 0.dp else 1.dp, AboutCardShape)
            .clip(AboutCardShape)
            .background(if (isDark) colorScheme.surfaceContainer else Color.White)
            .then(
                if (isDark) Modifier
                else Modifier.border(1.dp, colorScheme.outlineVariant.copy(alpha = 0.5f), AboutCardShape)
            )
            .padding(vertical = 4.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            content = content,
        )
    }
}

@Composable
private fun AboutDivider(modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
    )
}

@Composable
private fun AboutGroupTitle(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 4.dp, top = 20.dp, bottom = 8.dp),
    )
}

@Composable
private fun AboutItemRow(
    title: String,
    modifier: Modifier = Modifier,
    value: String? = null,
    showArrow: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val clickModifier = if (onClick != null) {
        Modifier.clickable(onClick = onClick)
    } else {
        Modifier
    }

    val isDark = MaterialTheme.colorScheme.background.luminance() <= 0.5f
    val titleColor = if (isDark) MaterialTheme.colorScheme.onSurface else Zinc700

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(clickModifier)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = titleColor,
            modifier = Modifier.weight(1f),
        )
        if (!value.isNullOrBlank()) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (showArrow) {
            if (!value.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(6.dp))
            }
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun AboutTextRow(
    text: String,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() <= 0.5f
    val contentColor = if (isDark) MaterialTheme.colorScheme.onSurface else Zinc700

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
        )
    }
}

@Composable
private fun AboutSubPageHeader(
    title: String,
    onBack: () -> Unit,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() <= 0.5f
    val headerColor = if (isDark) MaterialTheme.colorScheme.onBackground else Zinc700

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier.offset(x = (-8).dp),
        ) {
            Icon(
                imageVector = Icons.Filled.ChevronLeft,
                contentDescription = null,
                tint = headerColor,
                modifier = Modifier.size(32.dp),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = headerColor,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// endregion
