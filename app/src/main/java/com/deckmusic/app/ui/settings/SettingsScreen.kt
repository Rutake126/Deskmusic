package com.deckmusic.app.ui.settings

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.audiofx.AudioEffect
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.palette.graphics.Palette
import com.deckmusic.app.R
import com.deckmusic.app.data.model.LyricProvider
import com.deckmusic.app.data.model.LyricsApiSettings
import com.deckmusic.app.data.model.MusicScanSettings
import com.deckmusic.app.data.model.PlaybackSettings
import com.deckmusic.app.data.source.provider.OnlinePlatform
import com.deckmusic.app.data.source.provider.account.OnlineAccountManager
import com.deckmusic.app.data.source.provider.account.ProviderAccountState
import com.deckmusic.app.data.source.provider.account.QQMusicAuthContext
import com.deckmusic.app.ui.components.DeskSwitch
import com.deckmusic.app.ui.login.ProviderWebLoginActivity
import com.deckmusic.app.ui.theme.AccentColorPreset
import com.deckmusic.app.ui.theme.AppThemeMode
import com.deckmusic.app.ui.theme.AppThemeSettings
import com.deckmusic.app.ui.theme.MonetColorSource
import com.deckmusic.app.ui.theme.NotificationBarStyle
import com.deckmusic.app.util.AppLogCollector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val SettingsBackButtonVisualOffset = (-8).dp
private val SettingsBackIconSize = 32.dp
private val SettingsCardShape = RoundedCornerShape(20.dp)
private val SettingsIconShape = RoundedCornerShape(12.dp)

/**
 * 设置界面：现代卡片分组风格架构，支持实时搜索。
 */
@Composable
fun SettingsScreen(
    themeSettings: AppThemeSettings,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onAccentColorChange: (AccentColorPreset) -> Unit,
    onMonetColorSourceChange: (MonetColorSource) -> Unit,
    onCustomSeedColorChange: (Int) -> Unit,
    onImageSeedColorChange: (Int) -> Unit,
    onLockScreenEnabledChange: (Boolean) -> Unit,
    onNotificationStyleChange: (NotificationBarStyle) -> Unit,
    onAppleMusicStyleCoverChange: (Boolean) -> Unit = {},
    onBlurredPlayerBackgroundChange: (Boolean) -> Unit = {},
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    onSubPageChange: (Boolean) -> Unit = {},
    lyricsApiSettingsViewModel: LyricsApiSettingsViewModel = hiltViewModel(),
    playbackSettingsViewModel: PlaybackSettingsViewModel = hiltViewModel(),
    musicScanSettingsViewModel: MusicScanSettingsViewModel = hiltViewModel(),
) {
    val lyricsApiSettings by lyricsApiSettingsViewModel.settings.collectAsStateWithLifecycle()
    val playbackSettings by playbackSettingsViewModel.settings.collectAsStateWithLifecycle()
    val musicScanSettings by musicScanSettingsViewModel.settings.collectAsStateWithLifecycle()
    var currentPage by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    var viewingAccountPlatform by rememberSaveable { mutableStateOf<OnlinePlatform?>(null) }
    val context = LocalContext.current
    val view = LocalView.current
    val pageBackground = MaterialTheme.colorScheme.background
    val useDarkStatusBarIcons = pageBackground.luminance() > 0.5f

    BackHandler(enabled = currentPage != null) {
        if (viewingAccountPlatform != null) {
            viewingAccountPlatform = null
        } else {
            currentPage = null
        }
    }

    LaunchedEffect(currentPage) {
        onSubPageChange(currentPage != null)
    }

    DisposableEffect(useDarkStatusBarIcons) {
        val window = context.findActivity()?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = useDarkStatusBarIcons
        }
        onDispose {}
    }

    val currentColorScheme = MaterialTheme.colorScheme
    val isDark = currentColorScheme.background.luminance() <= 0.5f
    // 设置界面专属调色板：浅色模式下将所有纯黑字体统一替换为优雅深炭灰 Zinc 700 (#3F3F46)，主色调与强调色对齐底部导航栏科技蓝
    val settingsColorScheme = if (isDark) {
        currentColorScheme.copy(
            primary = Color(0xFF0455E5),
        )
    } else {
        currentColorScheme.copy(
            primary = Color(0xFF0455E5),
            onBackground = Color(0xFF3F3F46),
            onSurface = Color(0xFF3F3F46),
        )
    }

    MaterialTheme(colorScheme = settingsColorScheme) {
        if (currentPage == SettingsPage.About) {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .background(pageBackground)
                    .padding(horizontal = 20.dp),
            ) {
                AboutSettingsPage(
                    onBackToSettings = { currentPage = null },
                )
            }
        } else {
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .background(pageBackground)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
            ) {
                Spacer(modifier = Modifier.height(18.dp))
                if (currentPage == null) {
                    SettingsHome(
                        onPageSelected = {
                            currentPage = it
                            viewingAccountPlatform = null
                        },
                    )
                } else {
                    val isViewingAccount = currentPage == SettingsPage.AccountAndSources && viewingAccountPlatform != null
                    val headerTitle = if (isViewingAccount) {
                        viewingAccountPlatform?.displayName ?: ""
                    } else {
                        stringResource(currentPage!!.titleRes)
                    }
                    val onHeaderBack: () -> Unit = if (isViewingAccount) {
                        { viewingAccountPlatform = null }
                    } else {
                        {
                            viewingAccountPlatform = null
                            currentPage = null
                        }
                    }

                    SettingsSubPageHeader(
                        title = headerTitle,
                        onBack = onHeaderBack,
                    )

                    when (currentPage) {
                        SettingsPage.AccountAndSources -> ThirdPartyPlatformsSettingsPage(
                            viewingAccountPlatform = viewingAccountPlatform,
                            onViewingAccountPlatformChange = { viewingAccountPlatform = it },
                            onlineAccountManager = lyricsApiSettingsViewModel.onlineAccountManager,
                            settings = lyricsApiSettings,
                            onProviderEnabledChange = lyricsApiSettingsViewModel::setProviderEnabled,
                        )
                        SettingsPage.Playback -> PlaybackManagementSettingsPage(
                            settings = playbackSettings,
                            playbackSettingsViewModel = playbackSettingsViewModel,
                        )
                        SettingsPage.MusicManagement -> MusicManagementSettingsPage(
                            settings = musicScanSettings,
                            musicScanSettingsViewModel = musicScanSettingsViewModel,
                            lyricsApiSettingsViewModel = lyricsApiSettingsViewModel,
                        )
                        SettingsPage.Theme -> ThemeSettingsPage(
                            themeSettings = themeSettings,
                            onThemeModeChange = onThemeModeChange,
                            onAccentColorChange = onAccentColorChange,
                            onMonetColorSourceChange = onMonetColorSourceChange,
                            onImageSeedColorChange = onImageSeedColorChange,
                            onAppleMusicStyleCoverChange = onAppleMusicStyleCoverChange,
                            onBlurredPlayerBackgroundChange = onBlurredPlayerBackgroundChange,
                        )
                        SettingsPage.Notification -> NotificationManagementSettingsPage(
                            themeSettings = themeSettings,
                            onLockScreenEnabledChange = onLockScreenEnabledChange,
                            onNotificationStyleChange = onNotificationStyleChange,
                        )
                        SettingsPage.Experimental -> ExperimentalSettingsPage(
                            onBack = { currentPage = null },
                        )
                        SettingsPage.About -> Unit
                        null -> Unit
                    }
                }
                Spacer(modifier = Modifier.height(168.dp))
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

// ==================== 一级界面 (主页) ====================

@Composable
private fun SettingsHome(
    onPageSelected: (SettingsPage) -> Unit,
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 顶部大标题
        Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.headlineMedium.copy(
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
            ),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(vertical = 4.dp),
        )

        // 搜索框
        SettingsSearchBar(
            query = searchQuery,
            onQueryChange = { searchQuery = it },
        )

        if (searchQuery.isNotBlank()) {
            val allItems = remember(context) {
                listOf(
                    SearchableSettingItem("账户和音源", "多平台音源、登录账号与歌词服务", Icons.Outlined.Cloud, SettingsPage.AccountAndSources),
                    SearchableSettingItem("播放管理", "系统均衡器、无缝播放与淡入淡出", Icons.Outlined.GraphicEq, SettingsPage.Playback),
                    SearchableSettingItem("音乐管理", "自动扫描、目录配置、过滤规则与缓存清理", Icons.Outlined.LibraryMusic, SettingsPage.MusicManagement),
                    SearchableSettingItem("主题设置", "深浅外观、色彩模式与液态玻璃", Icons.Outlined.Palette, SettingsPage.Theme),
                    SearchableSettingItem("通知管理", "锁屏播放控制、通知栏样式与后台保活", Icons.Outlined.Notifications, SettingsPage.Notification),
                    SearchableSettingItem("实验功能", "调试日志与诊断工具", Icons.Outlined.Science, SettingsPage.Experimental),
                    SearchableSettingItem("关于软件", "版本信息、开源许可证与 GitHub 源码主页", Icons.Outlined.Info, SettingsPage.About),
                )
            }

            val queryClean = searchQuery.trim()
            val filtered = remember(queryClean) {
                allItems.filter {
                    it.title.contains(queryClean, ignoreCase = true) ||
                        it.subtitle.contains(queryClean, ignoreCase = true)
                }
            }

            if (filtered.isNotEmpty()) {
                SettingsSection {
                    filtered.forEachIndexed { index, item ->
                        MenuEntryRow(
                            icon = item.icon,
                            title = item.title,
                            subtitle = item.subtitle,
                            onClick = { onPageSelected(item.page) },
                        )
                        if (index != filtered.lastIndex) {
                            SettingsDivider()
                        }
                    }
                }
            } else {
                val colorScheme = MaterialTheme.colorScheme
                val isDark = colorScheme.background.luminance() <= 0.5f
                val emptyShape = SettingsCardShape
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(if (isDark) 0.dp else 1.dp, emptyShape)
                        .clip(emptyShape)
                        .background(if (isDark) colorScheme.surfaceContainer else Color.White)
                        .then(
                            if (isDark) Modifier
                            else Modifier.border(1.dp, colorScheme.outlineVariant.copy(alpha = 0.5f), emptyShape)
                        ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp, horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(36.dp),
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.settings_search_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        } else {
            // 第一组：账户和音源、播放管理、音乐管理
            SettingsSection {
                MenuEntryRow(
                    icon = Icons.Outlined.Cloud,
                    title = "账户和音源",
                    onClick = { onPageSelected(SettingsPage.AccountAndSources) },
                )
                SettingsDivider()
                MenuEntryRow(
                    icon = Icons.Outlined.GraphicEq,
                    title = "播放管理",
                    onClick = { onPageSelected(SettingsPage.Playback) },
                )
                SettingsDivider()
                MenuEntryRow(
                    icon = Icons.Outlined.LibraryMusic,
                    title = "音乐管理",
                    onClick = { onPageSelected(SettingsPage.MusicManagement) },
                )
            }

            // 第二组：主题设置、通知管理、实验功能
            SettingsSection {
                MenuEntryRow(
                    icon = Icons.Outlined.Palette,
                    title = "主题设置",
                    onClick = { onPageSelected(SettingsPage.Theme) },
                )
                SettingsDivider()
                MenuEntryRow(
                    icon = Icons.Outlined.Notifications,
                    title = "通知管理",
                    onClick = { onPageSelected(SettingsPage.Notification) },
                )
                SettingsDivider()
                MenuEntryRow(
                    icon = Icons.Outlined.Science,
                    title = "实验功能",
                    onClick = { onPageSelected(SettingsPage.Experimental) },
                )
            }

            // 第三组：关于软件
            SettingsSection {
                MenuEntryRow(
                    icon = Icons.Outlined.Info,
                    title = "关于软件",
                    onClick = { onPageSelected(SettingsPage.About) },
                )
            }

            // 预留底部浮动底栏与 MiniPlayer 清除高度，确保内容可穿透滑动到底栏后景且不遮挡操作
            Spacer(modifier = Modifier.height(140.dp))
        }
    }
}

@Composable
private fun SettingsSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.background.luminance() <= 0.5f
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .shadow(if (isDark) 0.dp else 1.dp, RoundedCornerShape(25.dp))
            .clip(RoundedCornerShape(25.dp))
            .background(if (isDark) colorScheme.surfaceVariant.copy(alpha = 0.5f) else Color.White)
            .then(
                if (isDark) Modifier
                else Modifier.border(1.dp, colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(25.dp))
            )
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.settings_search_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 15.sp,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Clear,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

private data class SearchableSettingItem(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val page: SettingsPage,
)

@Composable
private fun SettingsSubPageHeader(
    title: String,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SettingsBackButton(onClick = onBack)
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SettingsBackButton(
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.offset(x = SettingsBackButtonVisualOffset),
    ) {
        Icon(
            imageVector = Icons.Filled.ChevronLeft,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(SettingsBackIconSize),
        )
    }
}

@Composable
private fun SettingsSection(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.background.luminance() <= 0.5f
    val shape = SettingsCardShape
    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(if (isDark) 0.dp else 1.dp, shape)
            .clip(shape)
            .background(if (isDark) colorScheme.surfaceContainer else Color.White)
            .then(
                if (isDark) Modifier
                else Modifier.border(1.dp, colorScheme.outlineVariant.copy(alpha = 0.5f), shape)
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
private fun SettingsDivider(modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 54.dp, end = 16.dp)
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
    )
}

@Composable
private fun MenuEntryRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    subtitle: String = "",
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(24.dp),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.size(20.dp),
        )
    }
}

// ==================== 卡片胶囊风格核心组件 (Card-Pill Primitives) ====================

@Composable
private fun SettingsCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(18.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.background.luminance() <= 0.5f
    val cardColor = if (isDark) colorScheme.surfaceContainer else Color.White

    val clickModifier = if (onClick != null) {
        Modifier
            .clip(shape)
            .clickable(enabled = enabled, onClick = onClick)
    } else {
        Modifier.clip(shape)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(if (isDark) 0.dp else 1.dp, shape)
            .clip(shape)
            .background(cardColor)
            .then(
                if (isDark) Modifier
                else Modifier.border(1.dp, colorScheme.outlineVariant.copy(alpha = 0.5f), shape)
            )
            .then(clickModifier)
            .padding(horizontal = 18.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

@Composable
private fun SettingsGroupTitle(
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
private fun SettingsRadioCard(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    @StringRes titleRes: Int? = null,
    subtitle: String? = null,
    @StringRes subtitleRes: Int? = null,
) {
    val displayTitle = title ?: titleRes?.let { stringResource(it) }.orEmpty()
    val displaySubtitle = subtitle ?: subtitleRes?.let { stringResource(it) }

    SettingsCard(modifier = modifier, onClick = onClick) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(
                selectedColor = MaterialTheme.colorScheme.primary,
                unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            ),
            modifier = Modifier.padding(end = 12.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!displaySubtitle.isNullOrBlank()) {
                Text(
                    text = displaySubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SettingsSwitchCard(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    @StringRes titleRes: Int? = null,
    subtitle: String? = null,
    @StringRes subtitleRes: Int? = null,
    enabled: Boolean = true,
) {
    val displayTitle = title ?: titleRes?.let { stringResource(it) }.orEmpty()
    val displaySubtitle = subtitle ?: subtitleRes?.let { stringResource(it) }

    SettingsCard(
        modifier = modifier,
        onClick = if (enabled) { { onCheckedChange(!checked) } } else null,
        enabled = enabled,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            )
            if (!displaySubtitle.isNullOrBlank()) {
                Text(
                    text = displaySubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                )
            }
        }
        DeskSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}

@Composable
private fun SettingsActionCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    @StringRes titleRes: Int? = null,
    subtitle: String? = null,
    @StringRes subtitleRes: Int? = null,
    value: String? = null,
    showArrow: Boolean = false,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    val displayTitle = title ?: titleRes?.let { stringResource(it) }.orEmpty()
    val displaySubtitle = subtitle ?: subtitleRes?.let { stringResource(it) }

    SettingsCard(
        modifier = modifier,
        onClick = if (enabled) onClick else null,
        enabled = enabled,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            )
            if (!displaySubtitle.isNullOrBlank()) {
                Text(
                    text = displaySubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                )
            }
        }
        if (!value.isNullOrBlank()) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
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
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

// ==================== 二级子页面 ====================

/**
 * 1. 账户和音源二级页面 (Card-Pill 风格)
 */
@Composable
private fun ThirdPartyPlatformsSettingsPage(
    viewingAccountPlatform: OnlinePlatform?,
    onViewingAccountPlatformChange: (OnlinePlatform?) -> Unit,
    onlineAccountManager: OnlineAccountManager,
    settings: LyricsApiSettings,
    onProviderEnabledChange: (LyricProvider, Boolean) -> Unit,
) {
    val accountsMap by onlineAccountManager.accountsState.collectAsStateWithLifecycle()
    var showBackupRestoreDialog by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current

    val webLoginLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val cookiesJson = result.data?.getStringExtra(ProviderWebLoginActivity.EXTRA_COOKIES_JSON)
            val platformName = result.data?.getStringExtra(ProviderWebLoginActivity.EXTRA_PLATFORM)
            val sessionId = result.data?.getStringExtra(ProviderWebLoginActivity.EXTRA_SESSION_ID)
            if (!sessionId.isNullOrBlank()) {
                com.deckmusic.app.data.source.provider.account.QQLoginDiagnostics.setSessionId(sessionId)
            }
            if (!cookiesJson.isNullOrBlank() && !platformName.isNullOrBlank()) {
                val platform = runCatching { OnlinePlatform.valueOf(platformName) }.getOrNull()
                if (platform != null) {
                    onlineAccountManager.login(platform, cookiesJson)
                    Toast.makeText(context, "${platform.displayName} 登录成功", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsGroupTitle("音源", modifier = Modifier.padding(top = 0.dp))

        OnlinePlatform.values().forEach { platform ->
            val account = accountsMap[platform]
            val isLoggedIn = account?.isLoggedIn == true
            val isEnabled = account?.isEnabled == true
            val subtitleText = when {
                !isLoggedIn -> "未登录"
                platform == OnlinePlatform.QQ -> {
                    val uin = account?.cookiesJson?.let { json ->
                        runCatching {
                            QQMusicAuthContext.buildFromCookies(json, guid = "", isExplicitlyLoggedIn = true).uin
                        }.getOrNull()
                    } ?: account?.userName?.let { name ->
                        Regex("\\d{5,12}").find(name)?.value
                    } ?: account?.userName ?: "未登录"
                    uin
                }
                else -> account?.userName ?: "已登录"
            }

            SettingsCard {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = platform.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = subtitleText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isLoggedIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (isLoggedIn) {
                        OutlinedButton(
                            onClick = { onlineAccountManager.logout(platform) },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp),
                        ) {
                            Text(text = "退出", fontSize = 12.sp)
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(context, ProviderWebLoginActivity::class.java).apply {
                                    putExtra(ProviderWebLoginActivity.EXTRA_PLATFORM, platform.name)
                                }
                                webLoginLauncher.launch(intent)
                            },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp),
                        ) {
                            Text(text = "登录", fontSize = 12.sp)
                        }
                    }

                    DeskSwitch(
                        checked = isEnabled,
                        onCheckedChange = { onlineAccountManager.setPlatformEnabled(platform, it) },
                    )
                }
            }
        }

        SettingsGroupTitle("登录凭证")

        SettingsActionCard(
            title = "备份与恢复",
            subtitle = "导出或导入各平台 Cookie 凭证",
            showArrow = true,
            onClick = { showBackupRestoreDialog = true },
        )

        SettingsGroupTitle("在线歌词源")

        SettingsSwitchCard(
            title = "LrcLib 歌词库",
            subtitle = "开源开放的全球歌词同步数据库",
            checked = settings.isEnabled(LyricProvider.LRCLIB),
            onCheckedChange = { onProviderEnabledChange(LyricProvider.LRCLIB, it) },
        )
        SettingsSwitchCard(
            title = "网易云音乐歌词",
            subtitle = "匹配网易云音乐平台同步歌词与翻译",
            checked = settings.isEnabled(LyricProvider.NETEASE_NATIVE),
            onCheckedChange = { onProviderEnabledChange(LyricProvider.NETEASE_NATIVE, it) },
        )
        SettingsSwitchCard(
            title = "QQ 音乐歌词",
            subtitle = "匹配 QQ 音乐平台同步歌词与逐字逐句翻译",
            checked = settings.isEnabled(LyricProvider.QQ_NATIVE),
            onCheckedChange = { onProviderEnabledChange(LyricProvider.QQ_NATIVE, it) },
        )
    }

    if (showBackupRestoreDialog) {
        BackupRestoreDialog(
            onDismiss = { showBackupRestoreDialog = false },
            onExport = {
                val array = JSONArray()
                OnlinePlatform.values().forEach { p ->
                    val acc = onlineAccountManager.getAccountState(p)
                    if (acc.isLoggedIn) {
                        array.put(JSONObject().apply {
                            put("platform", p.name)
                            put("userName", acc.userName ?: "")
                            put("cookies", acc.cookiesJson ?: "{}")
                        })
                    }
                }
                val json = array.toString(2)
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("deckmusic_accounts", json))
                Toast.makeText(context, "凭证已导出并复制到剪贴板", Toast.LENGTH_SHORT).show()
                showBackupRestoreDialog = false
            },
            onImport = { json ->
                var successCount = 0
                try {
                    val array = JSONArray(json)
                    for (i in 0 until array.length()) {
                        val item = array.getJSONObject(i)
                        val pName = item.optString("platform")
                        val platform = runCatching { OnlinePlatform.valueOf(pName) }.getOrNull()
                        if (platform != null) {
                            val cookies = item.optString("cookies")
                            val user = item.optString("userName").takeIf { it.isNotBlank() }
                            if (cookies.isNotBlank()) {
                                onlineAccountManager.login(platform, cookies, user)
                                successCount++
                            }
                        }
                    }
                } catch (_: Exception) {}
                Toast.makeText(context, if (successCount > 0) "已成功导入 $successCount 个平台凭证" else "凭证导入失败，格式错误", Toast.LENGTH_SHORT).show()
                if (successCount > 0) showBackupRestoreDialog = false
            },
        )
    }
}

@Composable
private fun BackupRestoreDialog(
    onDismiss: () -> Unit,
    onExport: () -> Unit,
    onImport: (String) -> Unit,
) {
    var importText by rememberSaveable { mutableStateOf("") }
    var isImportMode by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = if (isImportMode) "导入账号凭证" else "备份与恢复凭证") },
        text = {
            if (isImportMode) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "请粘贴之前导出的凭证 JSON 内容：",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    BasicTextField(
                        value = importText,
                        onValueChange = { importText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            .padding(8.dp),
                    )
                }
            } else {
                Text(
                    text = "导出功能会将所有已登录平台的 Cookie 编码为文本并复制到剪贴板。导入功能可恢复凭证。",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
        confirmButton = {
            if (isImportMode) {
                TextButton(
                    onClick = { onImport(importText) },
                    enabled = importText.isNotBlank(),
                ) {
                    Text(text = "确认导入")
                }
            } else {
                TextButton(onClick = onExport) {
                    Text(text = "导出至剪贴板")
                }
            }
        },
        dismissButton = {
            if (isImportMode) {
                TextButton(onClick = { isImportMode = false }) {
                    Text(text = "返回")
                }
            } else {
                Row {
                    TextButton(onClick = { isImportMode = true }) {
                        Text(text = "导入凭证")
                    }
                    TextButton(onClick = onDismiss) {
                        Text(text = "取消")
                    }
                }
            }
        },
    )
}

/**
 * 2. 播放管理二级页面 (Card-Pill 风格)
 */
@Composable
private fun PlaybackManagementSettingsPage(
    settings: PlaybackSettings,
    playbackSettingsViewModel: PlaybackSettingsViewModel,
) {
    val context = LocalContext.current
    var showFadeDialog by rememberSaveable { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsGroupTitle("音频输出", modifier = Modifier.padding(top = 0.dp))

        SettingsActionCard(
            title = "系统均衡器",
            subtitle = null,
            showArrow = true,
            onClick = {
                val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
                    putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                    putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                }
                try {
                    context.startActivity(intent)
                } catch (_: Exception) {
                    Toast.makeText(context, "未检测到系统支持的均衡器面板", Toast.LENGTH_SHORT).show()
                }
            },
        )

        SettingsGroupTitle("播放设置")

        SettingsSwitchCard(
            title = "无缝播放",
            subtitle = "消除相邻曲目之间的静音空白与停顿",
            checked = settings.gaplessPlaybackEnabled,
            onCheckedChange = playbackSettingsViewModel::setGaplessPlaybackEnabled,
        )

        SettingsActionCard(
            title = "淡入淡出",
            subtitle = "设置手动切歌时的音量过渡时长",
            value = "${settings.fadeDurationSeconds} 秒",
            showArrow = true,
            onClick = { showFadeDialog = true },
        )
    }

    if (showFadeDialog) {
        FadeDurationDialog(
            initialSeconds = settings.fadeDurationSeconds,
            onDismiss = { showFadeDialog = false },
            onConfirm = {
                playbackSettingsViewModel.setFadeDurationSeconds(it)
                showFadeDialog = false
            },
        )
    }
}

@Composable
private fun FadeDurationDialog(
    initialSeconds: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var selectedSeconds by rememberSaveable(initialSeconds) { mutableStateOf(initialSeconds) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = stringResource(R.string.settings_crossfade_dialog_title))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.settings_crossfade_value_seconds, selectedSeconds),
                )
                Slider(
                    value = selectedSeconds.toFloat(),
                    onValueChange = { selectedSeconds = it.toInt() },
                    valueRange = 0f..12f,
                    steps = 11,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selectedSeconds) }) {
                Text(text = stringResource(android.R.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(android.R.string.cancel))
            }
        },
    )
}

/**
 * 3. 音乐管理二级页面 (Card-Pill 风格)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MusicManagementSettingsPage(
    settings: MusicScanSettings,
    musicScanSettingsViewModel: MusicScanSettingsViewModel,
    lyricsApiSettingsViewModel: LyricsApiSettingsViewModel,
) {
    val context = LocalContext.current
    var showClearCacheSheet by rememberSaveable { mutableStateOf(false) }
    var cacheSizeText by remember { mutableStateOf("计算中...") }

    val storagePermissionGranted = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.checkSelfPermission(android.Manifest.permission.READ_MEDIA_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
        } else {
            context.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED
        }
    }
    val storageSummary = if (storagePermissionGranted) "已授权" else "需要授权"

    LaunchedEffect(Unit) {
        val totalBytes = withContext(Dispatchers.IO) {
            val cacheDir = context.cacheDir
            cacheDir.walkTopDown().filter { it.isFile }.map { it.length() }.sum()
        }
        val mb = totalBytes / (1024.0 * 1024.0)
        cacheSizeText = if (mb >= 1.0) String.format("%.1f MB", mb) else String.format("%d KB", totalBytes / 1024)
    }

    val dirPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            musicScanSettingsViewModel.setScanDirectory(uri.toString())
            Toast.makeText(context, "扫描目录已更新", Toast.LENGTH_SHORT).show()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsGroupTitle("本地音乐扫描", modifier = Modifier.padding(top = 0.dp))

        SettingsSwitchCard(
            title = "自动扫描",
            subtitle = "在应用启动时自动检测媒体库变化",
            checked = settings.autoScanEnabled,
            onCheckedChange = musicScanSettingsViewModel::setAutoScanEnabled,
        )

        SettingsActionCard(
            title = "扫描目录",
            subtitle = "限制本地音乐扫描的指定路径",
            value = if (settings.scanDirectory.isNullOrBlank()) "全盘扫描" else settings.scanDirectory,
            showArrow = true,
            onClick = { dirPickerLauncher.launch(null) },
        )

        SettingsActionCard(
            title = "立即全量扫描",
            subtitle = "重新读取设备中的全部本地音频文件",
            showArrow = true,
            onClick = {
                musicScanSettingsViewModel.rescan {
                    Toast.makeText(context, "扫描完毕", Toast.LENGTH_SHORT).show()
                }
            },
        )

        SettingsGroupTitle("过滤规则")

        SettingsSwitchCard(
            title = "按时长过滤",
            subtitle = "自动隐藏小于 60 秒的短音频文件",
            checked = settings.durationFilterEnabled,
            onCheckedChange = musicScanSettingsViewModel::setDurationFilterEnabled,
        )

        SettingsSwitchCard(
            title = "按大小过滤",
            subtitle = "自动隐藏小于 1 MB 的音频文件",
            checked = settings.sizeFilterEnabled,
            onCheckedChange = musicScanSettingsViewModel::setSizeFilterEnabled,
        )

        SettingsGroupTitle("存储与缓存")

        SettingsActionCard(
            title = "存储访问权限",
            subtitle = null,
            value = storageSummary,
            showArrow = true,
            onClick = {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                }
                try {
                    context.startActivity(intent)
                } catch (_: Exception) {
                    Toast.makeText(context, "请在系统设置中授予存储权限", Toast.LENGTH_SHORT).show()
                }
            },
        )

        SettingsActionCard(
            title = "缓存占用",
            subtitle = "网络音频分片、离线歌词与专辑封面缓存",
            value = cacheSizeText,
        )

        SettingsActionCard(
            title = "清理应用缓存",
            subtitle = "释放本地存储空间",
            showArrow = true,
            onClick = { showClearCacheSheet = true },
        )
    }

    if (showClearCacheSheet) {
        val sheetState = rememberModalBottomSheetState()
        val scope = rememberCoroutineScope()
        ModalBottomSheet(
            onDismissRequest = { showClearCacheSheet = false },
            sheetState = sheetState,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    text = "清理缓存",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "当前累计占用存储约 $cacheSizeText。清理临时缓存不会影响本地已下载音乐和歌单记录。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(
                    onClick = {
                        lyricsApiSettingsViewModel.clearCache {
                            Toast.makeText(context, "缓存清理完毕", Toast.LENGTH_SHORT).show()
                            cacheSizeText = "0 KB"
                        }
                        scope.launch { sheetState.hide() }.invokeOnCompletion {
                            showClearCacheSheet = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(text = "立即清理全部临时缓存", fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

/**
 * 4. 主题设置二级页面 (Card-Pill 风格，完全匹配参考图片)
 */
@Composable
private fun ThemeSettingsPage(
    themeSettings: AppThemeSettings,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onAccentColorChange: (AccentColorPreset) -> Unit = {},
    onMonetColorSourceChange: (MonetColorSource) -> Unit,
    onImageSeedColorChange: (Int) -> Unit = {},
    onAppleMusicStyleCoverChange: (Boolean) -> Unit = {},
    onBlurredPlayerBackgroundChange: (Boolean) -> Unit = {},
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsGroupTitle("主题模式", modifier = Modifier.padding(top = 0.dp))

        SettingsRadioCard(
            selected = themeSettings.themeMode == AppThemeMode.SYSTEM,
            title = "跟随系统",
            subtitle = "根据系统深浅色自动切换",
            onClick = { onThemeModeChange(AppThemeMode.SYSTEM) },
        )

        SettingsRadioCard(
            selected = themeSettings.themeMode == AppThemeMode.DARK,
            title = "深色模式",
            subtitle = "固定使用黑色背景，适合夜间听歌",
            onClick = { onThemeModeChange(AppThemeMode.DARK) },
        )

        SettingsRadioCard(
            selected = themeSettings.themeMode == AppThemeMode.LIGHT,
            title = "浅色模式",
            subtitle = "固定使用浅色背景，适合户外强光",
            onClick = { onThemeModeChange(AppThemeMode.LIGHT) },
        )

        SettingsGroupTitle("色彩模式")

        SettingsSwitchCard(
            title = "跟随壁纸",
            subtitle = "Android 12+ 使用系统 Material You 动态色",
            checked = themeSettings.monetColorSource == MonetColorSource.WALLPAPER,
            onCheckedChange = { isChecked ->
                onMonetColorSourceChange(if (isChecked) MonetColorSource.WALLPAPER else MonetColorSource.OFF)
            },
        )

        SettingsSwitchCard(
            title = "方形封面",
            subtitle = "使用圆角方形专辑封面，应用于播放器和迷你播放栏",
            checked = themeSettings.appleMusicStyleCoverEnabled,
            onCheckedChange = onAppleMusicStyleCoverChange,
        )

        SettingsGroupTitle("背景风格")

        SettingsSwitchCard(
            title = "模糊背景",
            subtitle = "将专辑封面进行220%模糊化，铺满播放界面背景",
            checked = themeSettings.blurredPlayerBackgroundEnabled,
            onCheckedChange = onBlurredPlayerBackgroundChange,
        )
    }
}

/**
 * 5. 通知管理二级页面 (Card-Pill 风格)
 */
@Composable
private fun NotificationManagementSettingsPage(
    themeSettings: AppThemeSettings,
    onLockScreenEnabledChange: (Boolean) -> Unit,
    onNotificationStyleChange: (NotificationBarStyle) -> Unit,
) {
    val context = LocalContext.current
    val notificationManager = remember { context.getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager }
    val hasNotificationPermission = remember { notificationManager?.areNotificationsEnabled() ?: true }
    val notificationPermissionSummary = if (hasNotificationPermission) "已允许" else "需要授权"

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SettingsGroupTitle("锁屏显示", modifier = Modifier.padding(top = 0.dp))

        SettingsSwitchCard(
            title = "锁屏播放器",
            subtitle = "在系统锁屏界面显示专辑封面与播放控制",
            checked = themeSettings.lockScreenEnabled,
            onCheckedChange = onLockScreenEnabledChange,
        )

        SettingsGroupTitle("状态栏与通知栏样式")

        SettingsRadioCard(
            selected = themeSettings.notificationStyle == NotificationBarStyle.FULL,
            title = "完整样式",
            subtitle = "显示完整播放控制与封面海报大图",
            onClick = { onNotificationStyleChange(NotificationBarStyle.FULL) },
        )

        SettingsRadioCard(
            selected = themeSettings.notificationStyle == NotificationBarStyle.COMPACT,
            title = "紧凑样式",
            subtitle = "精简控件排布，仅保留核心控制键",
            onClick = { onNotificationStyleChange(NotificationBarStyle.COMPACT) },
        )

        SettingsGroupTitle("系统权限与后台保活")

        SettingsActionCard(
            title = "系统通知权限",
            value = notificationPermissionSummary,
            showArrow = true,
            onClick = {
                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                }
                try {
                    context.startActivity(intent)
                } catch (_: Exception) {
                    Toast.makeText(context, "请在系统设置中管理通知权限", Toast.LENGTH_SHORT).show()
                }
            },
        )

        SettingsActionCard(
            title = "后台保活建议",
            subtitle = "建议在系统设置中允许 Deckmusic 后台自启并锁定后台卡片",
            showArrow = true,
            onClick = {
                try {
                    context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                } catch (_: Exception) {
                    Toast.makeText(context, "请前往系统电池管理设置无限制后台", Toast.LENGTH_SHORT).show()
                }
            },
        )
    }
}

/**
 * 6. 实验功能二级页面 (Card-Pill 风格)
 */
@Composable
private fun ExperimentalSettingsPage(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var showLogDetails by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = showLogDetails) {
        showLogDetails = false
    }

    if (!showLogDetails) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsGroupTitle("调试与诊断", modifier = Modifier.padding(top = 0.dp))

            SettingsActionCard(
                title = "调试日志",
                subtitle = "查看应用运行状态与日志流",
                showArrow = true,
                onClick = { showLogDetails = true },
            )
        }
    } else {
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

        val colorScheme = MaterialTheme.colorScheme
        val isDark = colorScheme.background.luminance() <= 0.5f
        val surfaceColor = if (isDark) colorScheme.surfaceContainer else Color.White
        val surface2Color = if (isDark) colorScheme.surfaceContainerHigh else Color(0xFFF3F4F6)
        val textPrimaryColor = if (isDark) colorScheme.onBackground else Color(0xFF3F3F46)
        val textMutedColor = if (isDark) colorScheme.onSurfaceVariant else Color(0xFF657168)
        val accentColor = if (isDark) colorScheme.primary else Color(0xFF3F5949)
        val cardBorderColor = if (isDark) colorScheme.outlineVariant.copy(alpha = 0.20f) else Color(0xFFE5E7EB)

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Actions 操作按钮
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = ClipData.newPlainText("deckmusic_logs", logs)
                        clipboard.setPrimaryClip(clip)
                        Toast.makeText(context, "日志已成功复制到剪贴板", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(text = "复制日志")
                }
                OutlinedButton(
                    onClick = {
                        AppLogCollector.clear()
                        logs = ""
                        Toast.makeText(context, "日志已清空", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(text = "清空")
                }
            }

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
                            .background(if (isActive) accentColor else surface2Color)
                            .clickable { selectedFilter = filter }
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = filter,
                            fontSize = 12.sp,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                            color = if (isActive) Color.White else textMutedColor,
                        )
                    }
                }
            }

            // Logbox 展示卡片
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(surfaceColor)
                    .border(1.dp, cardBorderColor, RoundedCornerShape(16.dp))
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                if (filteredLogs.isBlank()) {
                    Text(
                        text = if (logs.isBlank()) "暂无日志记录。播放歌曲后返回此处查看。" else "当前筛选无匹配日志条目。",
                        fontSize = 13.sp,
                        color = textMutedColor,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                } else {
                    SelectionContainer {
                        Text(
                            text = filteredLogs,
                            fontSize = 11.sp,
                            lineHeight = 18.sp,
                            fontFamily = FontFamily.Monospace,
                            color = textPrimaryColor.copy(alpha = 0.88f),
                        )
                    }
                }
            }
        }
    }
}

// ==================== 页面枚举 ====================

private enum class SettingsPage(
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int,
    val icon: ImageVector,
) {
    AccountAndSources(
        titleRes = R.string.settings_account_and_sources_title,
        subtitleRes = R.string.settings_account_and_sources_subtitle,
        icon = Icons.Outlined.Cloud,
    ),
    Playback(
        titleRes = R.string.settings_playback_management_title,
        subtitleRes = R.string.settings_playback_management_subtitle,
        icon = Icons.Outlined.GraphicEq,
    ),
    MusicManagement(
        titleRes = R.string.settings_music_management_title,
        subtitleRes = R.string.settings_music_management_subtitle,
        icon = Icons.Outlined.LibraryMusic,
    ),
    Theme(
        titleRes = R.string.settings_theme_settings_title,
        subtitleRes = R.string.settings_theme_settings_subtitle,
        icon = Icons.Outlined.Palette,
    ),
    Notification(
        titleRes = R.string.settings_notification_management_title,
        subtitleRes = R.string.settings_notification_management_subtitle,
        icon = Icons.Outlined.Notifications,
    ),
    Experimental(
        titleRes = R.string.settings_experimental_features_title,
        subtitleRes = R.string.settings_experimental_features_subtitle,
        icon = Icons.Outlined.Science,
    ),
    About(
        titleRes = R.string.settings_about_software_title,
        subtitleRes = R.string.settings_about_software_subtitle,
        icon = Icons.Outlined.Info,
    ),
}
