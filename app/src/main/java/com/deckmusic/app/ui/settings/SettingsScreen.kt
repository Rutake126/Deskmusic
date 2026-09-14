package com.deckmusic.app.ui.settings

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color.TRANSPARENT
import android.media.audiofx.AudioEffect
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Cached
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.OutlinedButton
import com.deckmusic.app.data.source.provider.OnlinePlatform
import com.deckmusic.app.data.source.provider.account.OnlineAccountManager
import com.deckmusic.app.data.source.provider.account.ProviderAccountState
import com.deckmusic.app.ui.login.ProviderWebLoginActivity
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.deckmusic.app.data.model.CustomSource
import com.deckmusic.app.data.model.SourceChannel
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import com.deckmusic.app.ui.components.DeskSwitch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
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
import com.deckmusic.app.ui.theme.AccentColorPreset
import com.deckmusic.app.ui.theme.AppThemeMode
import com.deckmusic.app.ui.theme.AppThemeSettings
import com.deckmusic.app.ui.theme.MonetColorSource
import com.deckmusic.app.ui.theme.NotificationBarStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val SettingsBackButtonVisualOffset = (-8).dp
private val SettingsBackIconSize = 32.dp
private val SettingsCardShape = RoundedCornerShape(20.dp)
private val SettingsIconShape = RoundedCornerShape(12.dp)

/**
 * 设置界面：现代卡片分组风格架构，支持实时搜索与深浅色快速切换。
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
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    onSubPageChange: (Boolean) -> Unit = {},
    lyricsApiSettingsViewModel: LyricsApiSettingsViewModel = hiltViewModel(),
    playbackSettingsViewModel: PlaybackSettingsViewModel = hiltViewModel(),
    musicScanSettingsViewModel: MusicScanSettingsViewModel = hiltViewModel(),
) {
    val lyricsApiSettings by lyricsApiSettingsViewModel.settings.collectAsStateWithLifecycle()
    val customSources by lyricsApiSettingsViewModel.customSources.collectAsStateWithLifecycle()
    val activeCustomSource by lyricsApiSettingsViewModel.activeCustomSource.collectAsStateWithLifecycle()
    val isImportingSource by lyricsApiSettingsViewModel.isImporting.collectAsStateWithLifecycle()
    val sourceStatusMap by lyricsApiSettingsViewModel.sourceStatusMap.collectAsStateWithLifecycle()
    val isTestingSource by lyricsApiSettingsViewModel.isTestingSource.collectAsStateWithLifecycle()
    val jsEngineStatus by lyricsApiSettingsViewModel.jsEngineStatus.collectAsStateWithLifecycle()
    val isJsReady by lyricsApiSettingsViewModel.isJsReady.collectAsStateWithLifecycle()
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

    DisposableEffect(Unit) {
        onDispose {
            onSubPageChange(false)
        }
    }

    DisposableEffect(context, view, useDarkStatusBarIcons) {
        val window = context.findActivity()?.window
        if (window != null) {
            window.statusBarColor = TRANSPARENT
            WindowCompat.getInsetsController(window, view)
                .isAppearanceLightStatusBars = useDarkStatusBarIcons
        }
        onDispose {
            if (window != null) {
                WindowCompat.getInsetsController(window, view)
                    .isAppearanceLightStatusBars = useDarkStatusBarIcons
            }
        }
    }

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
                val isViewingAccount = currentPage == SettingsPage.ThirdPartyPlatforms && viewingAccountPlatform != null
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
                    SettingsPage.ThirdPartyPlatforms -> ThirdPartyPlatformsSettingsPage(
                        viewingAccountPlatform = viewingAccountPlatform,
                        onViewingAccountPlatformChange = { viewingAccountPlatform = it },
                        onlineAccountManager = lyricsApiSettingsViewModel.onlineAccountManager,
                        settings = lyricsApiSettings,
                        customSources = customSources,
                        activeCustomSource = activeCustomSource,
                        isImporting = isImportingSource,
                        sourceStatusMap = sourceStatusMap,
                        isTestingSource = isTestingSource,
                        jsEngineStatus = jsEngineStatus,
                        isJsReady = isJsReady,
                        onTestSource = lyricsApiSettingsViewModel::testCurrentSource,
                        onProviderEnabledChange = lyricsApiSettingsViewModel::setProviderEnabled,
                        onImportSource = lyricsApiSettingsViewModel::importSourceFromUrl,
                        onSelectActiveSource = lyricsApiSettingsViewModel::setActiveCustomSource,
                        onDeleteSource = lyricsApiSettingsViewModel::deleteCustomSource,
                    )
                    SettingsPage.General -> GeneralSettingsPage(
                        settings = playbackSettings,
                        onDuckOnTransientLossChange = playbackSettingsViewModel::setDuckOnTransientLoss,
                    )
                    SettingsPage.Theme -> ThemeSettingsPage(
                        themeSettings = themeSettings,
                        onThemeModeChange = onThemeModeChange,
                        onAccentColorChange = onAccentColorChange,
                        onMonetColorSourceChange = onMonetColorSourceChange,
                        onImageSeedColorChange = onImageSeedColorChange,
                    )
                    SettingsPage.Personalization -> PersonalizationSettingsPage(
                        themeSettings = themeSettings,
                        onLockScreenEnabledChange = onLockScreenEnabledChange,
                        onNotificationStyleChange = onNotificationStyleChange,
                    )
                    SettingsPage.Motion -> MotionSettingsPage(
                        settings = playbackSettings,
                        onGaplessPlaybackChange = playbackSettingsViewModel::setGaplessPlaybackEnabled,
                        onFadeDurationChange = playbackSettingsViewModel::setFadeDurationSeconds,
                    )
                    SettingsPage.Scan -> ScanSettingsPage(
                        settings = musicScanSettings,
                        onAutoScanChange = musicScanSettingsViewModel::setAutoScanEnabled,
                        onDurationFilterChange = musicScanSettingsViewModel::setDurationFilterEnabled,
                        onSizeFilterChange = musicScanSettingsViewModel::setSizeFilterEnabled,
                        onScanDirectoryChange = musicScanSettingsViewModel::setScanDirectory,
                        onRescan = {
                            musicScanSettingsViewModel.rescan {
                                Toast.makeText(context, context.getString(R.string.settings_scan_rescan_subtitle), Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                    SettingsPage.About -> Unit
                    null -> Unit
                }
            }
            Spacer(modifier = Modifier.height(112.dp))
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * 一级主页：大标题 + 深浅模式切换 + 搜索栏 + 3 个优雅圆角分组卡片。
 */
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

        // 内容展示区：搜索模式 vs 正常卡片分组模式
        if (searchQuery.isNotBlank()) {
            val allItems = remember(context) {
                listOf(
                    SearchableSettingItem(
                        title = context.getString(R.string.settings_platforms_title),
                        subtitle = context.getString(R.string.settings_platforms_subtitle),
                        icon = Icons.Filled.AccountCircle,
                        page = SettingsPage.ThirdPartyPlatforms,
                    ),
                    SearchableSettingItem(
                        title = context.getString(R.string.settings_lyrics_provider_lrclib),
                        subtitle = context.getString(R.string.settings_lyrics_provider_lrclib_subtitle),
                        icon = Icons.Filled.MusicNote,
                        page = SettingsPage.ThirdPartyPlatforms,
                    ),
                    SearchableSettingItem(
                        title = context.getString(R.string.settings_lyrics_provider_netease_native),
                        subtitle = context.getString(R.string.settings_lyrics_provider_netease_native_subtitle),
                        icon = Icons.Filled.Sync,
                        page = SettingsPage.ThirdPartyPlatforms,
                    ),
                    SearchableSettingItem(
                        title = context.getString(R.string.settings_lyrics_provider_qq_native),
                        subtitle = context.getString(R.string.settings_lyrics_provider_qq_native_subtitle),
                        icon = Icons.Filled.LibraryMusic,
                        page = SettingsPage.ThirdPartyPlatforms,
                    ),
                    SearchableSettingItem(
                        title = "哔哩哔哩 (Bilibili 音频源)",
                        subtitle = "支持 WBI 动态签名、视频音频流提取 (192k DASH) 与音乐榜单",
                        icon = Icons.Filled.CheckCircle,
                        page = SettingsPage.ThirdPartyPlatforms,
                    ),
                    SearchableSettingItem(
                        title = "YouTube (ytmusic 音频源)",
                        subtitle = "支持 InnerTube 协议跨域检索与高质量音频提取",
                        icon = Icons.Filled.CheckCircle,
                        page = SettingsPage.ThirdPartyPlatforms,
                    ),
                    SearchableSettingItem(
                        title = "网易云音乐 (Netease 音频源)",
                        subtitle = "支持 WeAPI 加密解析、320k 码率与双语同步歌词",
                        icon = Icons.Filled.CheckCircle,
                        page = SettingsPage.ThirdPartyPlatforms,
                    ),
                    SearchableSettingItem(
                        title = "QQ 音乐 (QQ 音频源)",
                        subtitle = "支持 CgiGetVkey 鉴权流与 QRC 逐字加密歌词解密",
                        icon = Icons.Filled.CheckCircle,
                        page = SettingsPage.ThirdPartyPlatforms,
                    ),
                    SearchableSettingItem(
                        title = context.getString(R.string.settings_general_title),
                        subtitle = context.getString(R.string.settings_general_subtitle),
                        icon = Icons.Filled.Settings,
                        page = SettingsPage.General,
                    ),
                    SearchableSettingItem(
                        title = context.getString(R.string.settings_audio_output_title),
                        subtitle = context.getString(R.string.settings_audio_output_subtitle),
                        icon = Icons.Filled.GraphicEq,
                        page = SettingsPage.General,
                    ),
                    SearchableSettingItem(
                        title = context.getString(R.string.settings_system_equalizer_title),
                        subtitle = context.getString(R.string.settings_system_equalizer_subtitle),
                        icon = Icons.Filled.GraphicEq,
                        page = SettingsPage.General,
                    ),
                    SearchableSettingItem(
                        title = context.getString(R.string.settings_theme_title),
                        subtitle = context.getString(R.string.settings_theme_subtitle),
                        icon = Icons.Filled.Palette,
                        page = SettingsPage.Theme,
                    ),
                    SearchableSettingItem(
                        title = context.getString(R.string.settings_theme_mode_title),
                        subtitle = context.getString(R.string.settings_theme_mode_subtitle),
                        icon = Icons.Filled.Palette,
                        page = SettingsPage.Theme,
                    ),
                    SearchableSettingItem(
                        title = context.getString(R.string.settings_accent_color_title),
                        subtitle = context.getString(R.string.settings_accent_color_subtitle),
                        icon = Icons.Filled.ColorLens,
                        page = SettingsPage.Theme,
                    ),
                    SearchableSettingItem(
                        title = context.getString(R.string.settings_dynamic_color_title),
                        subtitle = context.getString(R.string.settings_dynamic_color_subtitle),
                        icon = Icons.Filled.ColorLens,
                        page = SettingsPage.Theme,
                    ),
                    SearchableSettingItem(
                        title = context.getString(R.string.settings_personalization_title),
                        subtitle = context.getString(R.string.settings_personalization_subtitle),
                        icon = Icons.Filled.Tune,
                        page = SettingsPage.Personalization,
                    ),
                    SearchableSettingItem(
                        title = context.getString(R.string.settings_lock_screen_title),
                        subtitle = context.getString(R.string.settings_lock_screen_subtitle),
                        icon = Icons.Filled.Tune,
                        page = SettingsPage.Personalization,
                    ),
                    SearchableSettingItem(
                        title = context.getString(R.string.settings_notification_style_title),
                        subtitle = context.getString(R.string.settings_notification_style_subtitle),
                        icon = Icons.Filled.Notifications,
                        page = SettingsPage.Personalization,
                    ),
                    SearchableSettingItem(
                        title = context.getString(R.string.settings_motion_title),
                        subtitle = context.getString(R.string.settings_motion_subtitle),
                        icon = Icons.Filled.GraphicEq,
                        page = SettingsPage.Motion,
                    ),
                    SearchableSettingItem(
                        title = context.getString(R.string.settings_gapless_title),
                        subtitle = context.getString(R.string.settings_gapless_subtitle),
                        icon = Icons.Filled.Sync,
                        page = SettingsPage.Motion,
                    ),
                    SearchableSettingItem(
                        title = context.getString(R.string.settings_crossfade_title),
                        subtitle = context.getString(R.string.settings_crossfade_subtitle),
                        icon = Icons.Filled.Cached,
                        page = SettingsPage.Motion,
                    ),
                    SearchableSettingItem(
                        title = context.getString(R.string.settings_scan_title),
                        subtitle = context.getString(R.string.settings_scan_subtitle),
                        icon = Icons.Filled.LibraryMusic,
                        page = SettingsPage.Scan,
                    ),
                    SearchableSettingItem(
                        title = context.getString(R.string.settings_scan_directories_title),
                        subtitle = context.getString(R.string.settings_scan_directories_subtitle),
                        icon = Icons.Filled.FolderOpen,
                        page = SettingsPage.Scan,
                    ),
                    SearchableSettingItem(
                        title = context.getString(R.string.settings_filter_duration_title),
                        subtitle = context.getString(R.string.settings_filter_duration_subtitle),
                        icon = Icons.Filled.Timer,
                        page = SettingsPage.Scan,
                    ),
                    SearchableSettingItem(
                        title = context.getString(R.string.settings_filter_size_title),
                        subtitle = context.getString(R.string.settings_filter_size_subtitle),
                        icon = Icons.Filled.CleaningServices,
                        page = SettingsPage.Scan,
                    ),
                    SearchableSettingItem(
                        title = context.getString(R.string.settings_about_title_group),
                        subtitle = context.getString(R.string.settings_about_subtitle_group),
                        icon = Icons.Filled.Info,
                        page = SettingsPage.About,
                    ),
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
                            onClick = {
                                onPageSelected(item.page)
                            },
                        )
                        if (index != filtered.lastIndex) {
                            SettingsDivider()
                        }
                    }
                }
            } else {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = SettingsCardShape,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp, horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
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
            // 第一组卡片：第三方平台登录、通用
            SettingsSection {
                MenuEntryRow(
                    icon = Icons.Filled.AccountCircle,
                    titleRes = R.string.settings_platforms_title,
                    subtitleRes = R.string.settings_platforms_subtitle,
                    onClick = { onPageSelected(SettingsPage.ThirdPartyPlatforms) },
                )
                SettingsDivider()
                MenuEntryRow(
                    icon = Icons.Filled.Settings,
                    titleRes = R.string.settings_general_title,
                    subtitleRes = R.string.settings_general_subtitle,
                    onClick = { onPageSelected(SettingsPage.General) },
                )
            }

            // 第二组卡片：主题设置、个性化、动效设置
            SettingsSection {
                MenuEntryRow(
                    icon = Icons.Filled.Palette,
                    titleRes = R.string.settings_theme_title,
                    subtitleRes = R.string.settings_theme_subtitle,
                    onClick = { onPageSelected(SettingsPage.Theme) },
                )
                SettingsDivider()
                MenuEntryRow(
                    icon = Icons.Filled.Tune,
                    titleRes = R.string.settings_personalization_title,
                    subtitleRes = R.string.settings_personalization_subtitle,
                    onClick = { onPageSelected(SettingsPage.Personalization) },
                )
                SettingsDivider()
                MenuEntryRow(
                    icon = Icons.Filled.GraphicEq,
                    titleRes = R.string.settings_motion_title,
                    subtitleRes = R.string.settings_motion_subtitle,
                    onClick = { onPageSelected(SettingsPage.Motion) },
                )
            }

            // 第三组卡片：歌曲扫描、关于与支持
            SettingsSection {
                MenuEntryRow(
                    icon = Icons.Filled.LibraryMusic,
                    titleRes = R.string.settings_scan_title,
                    subtitleRes = R.string.settings_scan_subtitle,
                    onClick = { onPageSelected(SettingsPage.Scan) },
                )
                SettingsDivider()
                MenuEntryRow(
                    icon = Icons.Filled.Info,
                    titleRes = R.string.settings_about_title_group,
                    subtitleRes = R.string.settings_about_subtitle_group,
                    onClick = { onPageSelected(SettingsPage.About) },
                )
            }
        }
    }
}

/**
 * 现代圆角胶囊搜索栏
 */
@Composable
private fun SettingsSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(25.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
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
    page: SettingsPage,
    onBack: () -> Unit,
) {
    SettingsSubPageHeader(
        title = stringResource(page.titleRes),
        onBack = onBack,
    )
}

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
    @StringRes titleRes: Int? = null,
    title: String? = null,
    action: (@Composable () -> Unit)? = null,
    cardVisible: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val text = when {
            titleRes != null -> stringResource(titleRes)
            title != null -> title
            else -> null
        }
        if (text != null || action != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                if (text != null) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold,
                    )
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
                if (action != null) {
                    action()
                }
            }
        }
        AnimatedVisibility(visible = cardVisible) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = SettingsCardShape,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun SettingsDivider(modifier: Modifier = Modifier) {
    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 66.dp, end = 16.dp)
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
    )
}

@Composable
private fun MenuEntryRow(
    icon: ImageVector,
    @StringRes titleRes: Int? = null,
    @StringRes subtitleRes: Int? = null,
    title: String? = null,
    subtitle: String? = null,
    onClick: () -> Unit,
) {
    val displayTitle = title ?: titleRes?.let { stringResource(it) }.orEmpty()
    val displaySubtitle = subtitle ?: subtitleRes?.let { stringResource(it) }.orEmpty()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), SettingsIconShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (displaySubtitle.isNotEmpty()) {
                Text(
                    text = displaySubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    @StringRes titleRes: Int? = null,
    @StringRes subtitleRes: Int? = null,
    title: String? = null,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
) {
    val displayTitle = title ?: titleRes?.let { stringResource(it) }.orEmpty()
    val displaySubtitle = subtitle ?: subtitleRes?.let { stringResource(it) }.orEmpty()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), SettingsIconShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (displaySubtitle.isNotBlank()) {
                Text(
                    text = displaySubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            trailing()
        }
    }
}

@Composable
private fun SettingSwitchRow(
    icon: ImageVector,
    @StringRes titleRes: Int? = null,
    @StringRes subtitleRes: Int? = null,
    title: String? = null,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    SettingRow(
        icon = icon,
        titleRes = titleRes,
        subtitleRes = subtitleRes,
        title = title,
        subtitle = subtitle,
        modifier = Modifier.clickable { onCheckedChange(!checked) },
    ) {
        DeskSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                uncheckedBorderColor = MaterialTheme.colorScheme.outline,
            ),
        )
    }
}

@Composable
private fun SettingValueRow(
    icon: ImageVector,
    @StringRes titleRes: Int? = null,
    @StringRes subtitleRes: Int? = null,
    title: String? = null,
    subtitle: String? = null,
    value: String? = null,
    onClick: () -> Unit = {},
) {
    SettingRow(
        icon = icon,
        titleRes = titleRes,
        subtitleRes = subtitleRes,
        title = title,
        subtitle = subtitle,
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        if (value != null) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.width(2.dp))
        }
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.62f),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun RadioOptionRow(
    selected: Boolean,
    @StringRes titleRes: Int,
    @StringRes subtitleRes: Int,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(
                selectedColor = MaterialTheme.colorScheme.primary,
                unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.titleSmall,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            )
            Text(
                text = stringResource(subtitleRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 二级菜单 1：第三方源
 */
@Composable
private fun ThirdPartyPlatformsSettingsPage(
    viewingAccountPlatform: OnlinePlatform?,
    onViewingAccountPlatformChange: (OnlinePlatform?) -> Unit,
    onlineAccountManager: OnlineAccountManager,
    settings: LyricsApiSettings,
    customSources: List<CustomSource>,
    activeCustomSource: CustomSource?,
    isImporting: Boolean,
    sourceStatusMap: Map<String, com.deckmusic.app.data.source.ChannelTestResult>,
    isTestingSource: Boolean,
    jsEngineStatus: String,
    isJsReady: Boolean,
    onTestSource: () -> Unit,
    onProviderEnabledChange: (LyricProvider, Boolean) -> Unit,
    onImportSource: (String, (Boolean, String) -> Unit) -> Unit,
    onSelectActiveSource: (String) -> Unit,
    onDeleteSource: (String) -> Unit,
) {
    val accountsState by onlineAccountManager.accountsState.collectAsStateWithLifecycle()
    var configuringScopesPlatform by rememberSaveable { mutableStateOf<OnlinePlatform?>(null) }
    var showBackupRestoreDialog by rememberSaveable { mutableStateOf(false) }
    var showEditUrlDialog by rememberSaveable { mutableStateOf(false) }
    var showManageDialog by rememberSaveable { mutableStateOf(false) }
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

    // 账号详情二级页面（对应截图 1）
    if (viewingAccountPlatform != null) {
        val platform = viewingAccountPlatform
        val acc = accountsState[platform] ?: ProviderAccountState(platform, isEnabled = false, isLoggedIn = false)
        ProviderAccountDetailPage(
            platform = platform,
            accountState = acc,
            onlineAccountManager = onlineAccountManager,
            onStartWebLogin = {
                webLoginLauncher.launch(ProviderWebLoginActivity.createIntent(context, platform))
            },
        )
        return
    }

    // 显示范围弹窗（对应截图 2）
    if (configuringScopesPlatform != null) {
        val platform = configuringScopesPlatform!!
        val acc = accountsState[platform] ?: ProviderAccountState(platform, isEnabled = false, isLoggedIn = false)
        ProviderScopeConfigDialog(
            platform = platform,
            accountState = acc,
            onlineAccountManager = onlineAccountManager,
            onDismiss = { configuringScopesPlatform = null },
        )
    }

    // 凭证备份与恢复弹窗
    if (showBackupRestoreDialog) {
        ProviderBackupRestoreDialog(
            accountsState = accountsState,
            onlineAccountManager = onlineAccountManager,
            onDismiss = { showBackupRestoreDialog = false },
        )
    }

    // 主页面内容（对应截图 3）
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 第一组：音源（网易云音乐、QQ 音乐、哔哩哔哩、YouTube Music）
        SettingsSection(title = "音源") {
            val providers = listOf(
                OnlinePlatform.NETEASE,
                OnlinePlatform.QQ,
                OnlinePlatform.BILIBILI,
                OnlinePlatform.YOUTUBE,
            )

            providers.forEachIndexed { index, platform ->
                val acc = accountsState[platform] ?: ProviderAccountState(platform, isEnabled = false, isLoggedIn = false)
                val statusText = buildString {
                    if (acc.isLoggedIn) {
                        append("已登录 · ")
                    }
                    if (acc.isEnabled) {
                        append("已启用 · ")
                        val scopeLabels = mutableListOf<String>()
                        if (acc.scopes.contains("search")) scopeLabels.add("搜索")
                        if (acc.scopes.contains("recommend")) scopeLabels.add("推荐")
                        if (acc.scopes.contains("explore")) scopeLabels.add("探索")
                        append(scopeLabels.joinToString("、").ifEmpty { "未选择范围" })
                    } else {
                        append("未启用 · 未显示")
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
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
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        IconButton(onClick = { configuringScopesPlatform = platform }) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = "配置${platform.displayName}显示范围",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        IconButton(onClick = { onViewingAccountPlatformChange(platform) }) {
                            Icon(
                                imageVector = Icons.Filled.ManageAccounts,
                                contentDescription = "管理${platform.displayName}账号",
                                tint = if (acc.isLoggedIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        DeskSwitch(
                            checked = acc.isEnabled,
                            onCheckedChange = { onlineAccountManager.setPlatformEnabled(platform, it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                                uncheckedBorderColor = MaterialTheme.colorScheme.outline,
                            ),
                        )
                    }
                }

                if (index < providers.lastIndex) {
                    SettingsDivider()
                }
            }
        }

        // 第二组：登录凭证
        SettingsSection(title = "登录凭证") {
            MenuEntryRow(
                icon = Icons.Filled.ManageAccounts,
                title = "备份与恢复",
                subtitle = "导出或导入各平台官方账号凭证",
                onClick = { showBackupRestoreDialog = true },
            )
        }

        // 说明提示
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            ),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "说明",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "配置按钮单独管理搜索、推荐和探索显示范围；账号按钮用于登录与授权。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 20.sp,
                )
            }
        }

        // 在线歌词源
        SettingsSection(titleRes = R.string.settings_lyrics_api_group_title) {
            SettingSwitchRow(
                icon = Icons.Filled.MusicNote,
                titleRes = R.string.settings_lyrics_provider_lrclib,
                subtitleRes = R.string.settings_lyrics_provider_lrclib_subtitle,
                checked = settings.lrclibEnabled,
                onCheckedChange = { onProviderEnabledChange(LyricProvider.LRCLIB, it) },
            )
            SettingsDivider()
            SettingSwitchRow(
                icon = Icons.Filled.Sync,
                titleRes = R.string.settings_lyrics_provider_netease_native,
                subtitleRes = R.string.settings_lyrics_provider_netease_native_subtitle,
                checked = settings.neteaseNativeEnabled,
                onCheckedChange = { onProviderEnabledChange(LyricProvider.NETEASE_NATIVE, it) },
            )
            SettingsDivider()
            SettingSwitchRow(
                icon = Icons.Filled.LibraryMusic,
                titleRes = R.string.settings_lyrics_provider_qq_native,
                subtitleRes = R.string.settings_lyrics_provider_qq_native_subtitle,
                checked = settings.qqNativeEnabled,
                onCheckedChange = { onProviderEnabledChange(LyricProvider.QQ_NATIVE, it) },
            )
        }

        // 自定义在线音源 (JS)
        SettingsSection(titleRes = R.string.settings_custom_source_section_title) {
            SettingValueRow(
                icon = if (isJsReady) Icons.Filled.Verified else Icons.Filled.Bolt,
                title = "JavaScript 虚拟机执行引擎",
                subtitle = if (isJsReady) "状态：已就绪 (支持动态签名与解密解析)" else "状态：$jsEngineStatus",
                value = if (isJsReady) "运行中" else "准备中",
                onClick = {},
            )
            SettingsDivider()
            SettingValueRow(
                icon = Icons.Filled.Link,
                titleRes = R.string.settings_custom_source_url_title,
                subtitleRes = R.string.settings_custom_source_dialog_title,
                value = "已配置",
                onClick = { showEditUrlDialog = true },
            )
            SettingsDivider()
            SettingValueRow(
                icon = Icons.Filled.FolderOpen,
                title = "音源管理",
                subtitle = "当前选中：${activeCustomSource?.name ?: "默认音源"}${activeCustomSource?.version?.let { " v$it" }.orEmpty()}",
                value = "${customSources.size} 个音源",
                onClick = { showManageDialog = true },
            )
            SettingsDivider()
            SettingValueRow(
                icon = Icons.Filled.Refresh,
                title = "一键测试音源连通性",
                subtitle = if (isTestingSource) "正在并发探测各大音源节点..." else "点击向 5 大渠道发送测试请求",
                value = if (isTestingSource) "测试中..." else "立即测试",
                onClick = onTestSource,
            )
        }

        // 已加载音源渠道列表（固定 5 大渠道）
        SettingsSection(titleRes = R.string.settings_custom_source_list_title) {
            val kwStatus = sourceStatusMap["kw"]?.statusText ?: stringResource(R.string.settings_source_kw_subtitle)
            val wyStatus = sourceStatusMap["wy"]?.statusText ?: stringResource(R.string.settings_source_wy_subtitle)
            val txStatus = sourceStatusMap["tx"]?.statusText ?: stringResource(R.string.settings_source_tx_subtitle)
            val kgStatus = sourceStatusMap["kg"]?.statusText ?: stringResource(R.string.settings_source_kg_subtitle)
            val mgStatus = sourceStatusMap["mg"]?.statusText ?: stringResource(R.string.settings_source_mg_subtitle)

            MenuEntryRow(
                icon = Icons.Filled.MusicNote,
                title = stringResource(R.string.settings_source_kw_title),
                subtitle = kwStatus,
                onClick = {},
            )
            SettingsDivider()
            MenuEntryRow(
                icon = Icons.Filled.MusicNote,
                title = stringResource(R.string.settings_source_wy_title),
                subtitle = wyStatus,
                onClick = {},
            )
            SettingsDivider()
            MenuEntryRow(
                icon = Icons.Filled.MusicNote,
                title = stringResource(R.string.settings_source_tx_title),
                subtitle = txStatus,
                onClick = {},
            )
            SettingsDivider()
            MenuEntryRow(
                icon = Icons.Filled.MusicNote,
                title = stringResource(R.string.settings_source_kg_title),
                subtitle = kgStatus,
                onClick = {},
            )
            SettingsDivider()
            MenuEntryRow(
                icon = Icons.Filled.MusicNote,
                title = stringResource(R.string.settings_source_mg_title),
                subtitle = mgStatus,
                onClick = {},
            )
        }
    }

    if (showEditUrlDialog) {
        CustomSourceUrlDialog(
            initialUrl = activeCustomSource?.url.orEmpty(),
            isImporting = isImporting,
            onDismiss = { showEditUrlDialog = false },
            onConfirm = { url ->
                onImportSource(url) { _, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
                showEditUrlDialog = false
            },
        )
    }

    if (showManageDialog) {
        CustomSourceManagerDialog(
            customSources = customSources,
            activeCustomSource = activeCustomSource,
            onDismiss = { showManageDialog = false },
            onSelectActive = onSelectActiveSource,
            onDeleteSource = onDeleteSource,
        )
    }
}

/**
 * 音源账号详情页（对应截图 1）
 */
@Composable
private fun ProviderAccountDetailPage(
    platform: OnlinePlatform,
    accountState: ProviderAccountState,
    onlineAccountManager: OnlineAccountManager,
    onStartWebLogin: () -> Unit,
) {
    val context = LocalContext.current
    var showManualInputDialog by rememberSaveable { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 账号状态
        SettingsSection(title = "账号状态") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.ManageAccounts,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp),
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = if (accountState.isLoggedIn) "已登录" else "未登录",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = accountState.userName ?: platform.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            SettingsDivider()

            Box(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                if (accountState.isLoggedIn) {
                    Button(
                        onClick = {
                            onlineAccountManager.logout(platform)
                            Toast.makeText(context, "已退出 ${platform.displayName}", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        shape = RoundedCornerShape(24.dp),
                    ) {
                        Text("退出登录", fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onStartWebLogin,
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(24.dp),
                        ) {
                            Text("网页登录", fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = { showManualInputDialog = true },
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(24.dp),
                        ) {
                            Text("输入凭证", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // 登录凭证
        SettingsSection(title = "登录凭证") {
            MenuEntryRow(
                icon = Icons.Filled.Download,
                title = "导出登录凭证",
                subtitle = "导出当前账号授权凭证为 JSON",
                onClick = {
                    val cred = onlineAccountManager.exportCredentials(platform)
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Credentials", cred))
                    Toast.makeText(context, "已复制登录凭证至剪贴板", Toast.LENGTH_SHORT).show()
                },
            )
            SettingsDivider()
            MenuEntryRow(
                icon = Icons.Filled.Sync,
                title = "导入登录凭证",
                subtitle = "粘贴已有凭证 JSON 恢复授权",
                onClick = { showManualInputDialog = true },
            )
        }
    }

    if (showManualInputDialog) {
        var input by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showManualInputDialog = false },
            title = { Text("导入 ${platform.displayName} 凭证") },
            text = {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("粘贴 Cookie 或凭证 JSON...") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (input.isNotBlank()) {
                            val success = onlineAccountManager.importCredentials(platform, input)
                            if (success) {
                                Toast.makeText(context, "凭证导入成功", Toast.LENGTH_SHORT).show()
                                showManualInputDialog = false
                            } else {
                                Toast.makeText(context, "凭证格式无效", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                ) {
                    Text("导入")
                }
            },
            dismissButton = {
                TextButton(onClick = { showManualInputDialog = false }) {
                    Text("取消")
                }
            },
        )
    }
}

/**
 * 显示范围配置弹窗（对应截图 2）
 */
@Composable
private fun ProviderScopeConfigDialog(
    platform: OnlinePlatform,
    accountState: ProviderAccountState,
    onlineAccountManager: OnlineAccountManager,
    onDismiss: () -> Unit,
) {
    val scopes = accountState.scopes
    val allScopes = listOf(
        "search" to "搜索",
        "recommend" to "推荐",
        "explore" to "探索",
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = platform.displayName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "显示范围",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                allScopes.forEach { (key, label) ->
                    val isChecked = scopes.contains(key)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                val nextScopes = if (isChecked) scopes - key else scopes + key
                                onlineAccountManager.setPlatformScopes(platform, nextScopes)
                            }
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (isChecked) "已显示" else "未显示",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        if (isChecked) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("完成", fontWeight = FontWeight.Bold)
            }
        },
    )
}

/**
 * 凭证全局备份与恢复弹窗
 */
@Composable
private fun ProviderBackupRestoreDialog(
    accountsState: Map<OnlinePlatform, ProviderAccountState>,
    onlineAccountManager: OnlineAccountManager,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var importText by remember { mutableStateOf("") }
    var isImportMode by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isImportMode) "导入所有音源凭证" else "音源凭证备份与恢复") },
        text = {
            if (isImportMode) {
                OutlinedTextField(
                    value = importText,
                    onValueChange = { importText = it },
                    placeholder = { Text("在此粘贴备份 JSON...") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "可将当前已登录的所有平台 Cookie 凭证导出备份，或从已有备份中一键恢复。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = {
                            val array = org.json.JSONArray()
                            accountsState.forEach { (platform, acc) ->
                                if (acc.isLoggedIn && !acc.cookiesJson.isNullOrBlank()) {
                                    val obj = org.json.JSONObject()
                                    obj.put("platform", platform.name)
                                    obj.put("userName", acc.userName ?: "")
                                    obj.put("cookies", acc.cookiesJson)
                                    array.put(obj)
                                }
                            }
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            clipboard.setPrimaryClip(android.content.ClipData.newPlainText("All Credentials", array.toString(2)))
                            Toast.makeText(context, "已导出并复制所有凭证", Toast.LENGTH_SHORT).show()
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("导出全部凭证至剪贴板")
                    }
                    OutlinedButton(
                        onClick = { isImportMode = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("从 JSON 恢复凭证")
                    }
                }
            }
        },
        confirmButton = {
            if (isImportMode) {
                TextButton(
                    onClick = {
                        try {
                            val array = org.json.JSONArray(importText)
                            for (i in 0 until array.length()) {
                                val item = array.getJSONObject(i)
                                val platform = OnlinePlatform.valueOf(item.getString("platform"))
                                val cookies = item.getString("cookies")
                                val userName = item.optString("userName")
                                onlineAccountManager.login(platform, cookies, userName)
                            }
                            Toast.makeText(context, "凭证恢复成功", Toast.LENGTH_SHORT).show()
                            onDismiss()
                        } catch (e: Exception) {
                            Toast.makeText(context, "备份 JSON 格式错误", Toast.LENGTH_SHORT).show()
                        }
                    },
                ) {
                    Text("恢复")
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text("关闭")
                }
            }
        },
        dismissButton = {
            if (isImportMode) {
                TextButton(onClick = { isImportMode = false }) {
                    Text("返回")
                }
            }
        },
    )
}


@Composable
private fun CustomSourceUrlDialog(
    initialUrl: String,
    isImporting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var urlText by rememberSaveable(initialUrl) { mutableStateOf(initialUrl) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = stringResource(R.string.settings_custom_source_dialog_title))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "输入或粘贴 JS 音源链接：",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = urlText,
                    onValueChange = { urlText = it },
                    singleLine = false,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(urlText) },
                enabled = urlText.isNotBlank() && !isImporting,
            ) {
                Text(text = stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
private fun CustomSourceManagerDialog(
    customSources: List<CustomSource>,
    activeCustomSource: CustomSource?,
    onDismiss: () -> Unit,
    onSelectActive: (String) -> Unit,
    onDeleteSource: (String) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "音源管理",
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "已导入的音源列表（点击切换，支持删除）：",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                customSources.forEach { source ->
                    val isSelected = source.id == activeCustomSource?.id
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectActive(source.id) },
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            }
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = source.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "v${source.version} · ${source.author} · 共 ${source.channels.size} 个渠道",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (customSources.size > 1) {
                                IconButton(
                                    onClick = { onDeleteSource(source.id) },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = "删除音源",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "完成")
            }
        },
    )
}

/**
 * 二级菜单 2：通用设置
 */
@Composable
private fun GeneralSettingsPage(
    settings: PlaybackSettings,
    onDuckOnTransientLossChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SettingsSection(titleRes = R.string.settings_audio_output_title) {
            SettingSwitchRow(
                icon = Icons.Filled.GraphicEq,
                titleRes = R.string.settings_audio_output_title,
                subtitleRes = R.string.settings_audio_output_subtitle,
                checked = settings.duckOnTransientLoss,
                onCheckedChange = onDuckOnTransientLossChange,
            )
        }

        // 调用 Android 系统原生均衡器
        SettingsSection(titleRes = R.string.settings_system_equalizer_title) {
            SettingValueRow(
                icon = Icons.Filled.GraphicEq,
                titleRes = R.string.settings_system_equalizer_title,
                subtitleRes = R.string.settings_system_equalizer_subtitle,
                onClick = {
                    val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
                        putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                    }
                    try {
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        try {
                            context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS))
                        } catch (_: Exception) {
                            Toast.makeText(context, context.getString(R.string.settings_system_equalizer_not_found), Toast.LENGTH_SHORT).show()
                        }
                    }
                },
            )
        }
    }
}

/**
 * 二级菜单 3：主题设置（深浅模式、动态取色、调色板）
 */
@Composable
private fun ThemeSettingsPage(
    themeSettings: AppThemeSettings,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onAccentColorChange: (AccentColorPreset) -> Unit,
    onMonetColorSourceChange: (MonetColorSource) -> Unit,
    onImageSeedColorChange: (Int) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            extractSeedColorFromImage(context, uri)?.let(onImageSeedColorChange)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 深浅外观
        SettingsSection(titleRes = R.string.settings_theme_mode_title) {
            AppThemeMode.values().forEachIndexed { index, mode ->
                RadioOptionRow(
                    selected = themeSettings.themeMode == mode,
                    titleRes = mode.labelRes(),
                    subtitleRes = mode.descriptionRes(),
                    onClick = { onThemeModeChange(mode) },
                )
                if (index != AppThemeMode.values().lastIndex) {
                    SettingsDivider(modifier = Modifier.padding(start = 54.dp))
                }
            }
        }

        // 自定义图片提取主题
        SettingsSection(titleRes = R.string.settings_monet_image_title) {
            SettingValueRow(
                icon = Icons.Filled.ColorLens,
                titleRes = R.string.settings_monet_image_title,
                subtitleRes = R.string.settings_monet_image_subtitle,
                value = themeSettings.imageSeedColorArgb?.toHexColor() ?: stringResource(R.string.settings_monet_image_empty),
                onClick = { imagePicker.launch("image/*") },
            )
        }

        // 跟随壁纸动态取色（移动到从图片提取颜色的下方）
        SettingsSection(titleRes = R.string.settings_dynamic_color_title) {
            SettingSwitchRow(
                icon = Icons.Filled.Palette,
                titleRes = R.string.settings_monet_source_wallpaper,
                subtitleRes = R.string.settings_monet_source_wallpaper_desc,
                checked = themeSettings.monetColorSource == MonetColorSource.WALLPAPER,
                onCheckedChange = { isChecked ->
                    onMonetColorSourceChange(if (isChecked) MonetColorSource.WALLPAPER else MonetColorSource.OFF)
                },
            )
        }
    }
}

/**
 * 二级菜单 4：个性化设置（锁屏、通知栏）
 */
@Composable
private fun PersonalizationSettingsPage(
    themeSettings: AppThemeSettings,
    onLockScreenEnabledChange: (Boolean) -> Unit,
    onNotificationStyleChange: (NotificationBarStyle) -> Unit,
) {
    val context = LocalContext.current

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SettingsSection(titleRes = R.string.settings_lock_screen_title) {
            SettingSwitchRow(
                icon = Icons.Filled.Tune,
                titleRes = R.string.settings_lock_screen_title,
                subtitleRes = R.string.settings_lock_screen_subtitle,
                checked = themeSettings.lockScreenEnabled,
                onCheckedChange = onLockScreenEnabledChange,
            )
        }

        SettingsSection(titleRes = R.string.settings_notification_style_title) {
            RadioOptionRow(
                selected = themeSettings.notificationStyle == NotificationBarStyle.FULL,
                titleRes = R.string.settings_notification_style_full,
                subtitleRes = R.string.settings_notification_style_full_desc,
                onClick = { onNotificationStyleChange(NotificationBarStyle.FULL) },
            )
            SettingsDivider(modifier = Modifier.padding(start = 54.dp))
            RadioOptionRow(
                selected = themeSettings.notificationStyle == NotificationBarStyle.COMPACT,
                titleRes = R.string.settings_notification_style_compact,
                subtitleRes = R.string.settings_notification_style_compact_desc,
                onClick = { onNotificationStyleChange(NotificationBarStyle.COMPACT) },
            )
        }

        // 系统通知栏设置跳转
        SettingsSection(titleRes = R.string.settings_notifications_title) {
            SettingValueRow(
                icon = Icons.Filled.Notifications,
                titleRes = R.string.settings_notifications_title,
                subtitleRes = R.string.settings_notifications_subtitle,
                onClick = {
                    try {
                        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        }
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                        context.startActivity(intent)
                    }
                },
            )
        }
    }
}

/**
 * 二级菜单 5：动效设置（淡入淡出、无缝播放）
 */
@Composable
private fun MotionSettingsPage(
    settings: PlaybackSettings,
    onGaplessPlaybackChange: (Boolean) -> Unit,
    onFadeDurationChange: (Int) -> Unit,
) {
    var showFadeDialog by rememberSaveable { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SettingsSection(titleRes = R.string.settings_motion_title) {
            SettingSwitchRow(
                icon = Icons.Filled.Sync,
                titleRes = R.string.settings_gapless_title,
                subtitleRes = R.string.settings_gapless_subtitle,
                checked = settings.gaplessPlaybackEnabled,
                onCheckedChange = onGaplessPlaybackChange,
            )
            SettingsDivider()
            SettingValueRow(
                icon = Icons.Filled.Cached,
                titleRes = R.string.settings_crossfade_title,
                subtitleRes = R.string.settings_crossfade_subtitle,
                value = stringResource(R.string.settings_crossfade_value_seconds, settings.fadeDurationSeconds),
                onClick = { showFadeDialog = true },
            )
        }
    }

    if (showFadeDialog) {
        FadeDurationDialog(
            initialSeconds = settings.fadeDurationSeconds,
            onDismiss = { showFadeDialog = false },
            onConfirm = {
                onFadeDurationChange(it)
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
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                )
                Slider(
                    value = selectedSeconds.toFloat(),
                    onValueChange = { selectedSeconds = it.toInt().coerceIn(0, 12) },
                    valueRange = 0f..12f,
                    steps = 11,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.settings_crossfade_min),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.settings_crossfade_max),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selectedSeconds) }) {
                Text(text = stringResource(R.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}

/**
 * 二级菜单 6：歌曲扫描
 */
@Composable
private fun ScanSettingsPage(
    settings: MusicScanSettings,
    onAutoScanChange: (Boolean) -> Unit,
    onDurationFilterChange: (Boolean) -> Unit,
    onSizeFilterChange: (Boolean) -> Unit,
    onScanDirectoryChange: (String?) -> Unit,
    onRescan: () -> Unit,
) {
    val context = LocalContext.current
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val docId = try {
                android.provider.DocumentsContract.getTreeDocumentId(uri)
            } catch (_: Exception) {
                null
            }
            val realPath = if (docId != null) {
                if (docId.startsWith("raw:")) {
                    docId.removePrefix("raw:")
                } else {
                    val parts = docId.split(":")
                    if (parts.size >= 2) {
                        val volume = parts[0]
                        val relative = parts[1]
                        if (volume.equals("primary", ignoreCase = true)) {
                            "/storage/emulated/0/$relative"
                        } else {
                            "/storage/$volume/$relative"
                        }
                    } else {
                        uri.path ?: docId
                    }
                }
            } else {
                uri.path ?: uri.toString()
            }
            onScanDirectoryChange(realPath)
            Toast.makeText(context, "已指定扫描目录: $realPath", Toast.LENGTH_SHORT).show()
            onRescan()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SettingsSection(titleRes = R.string.settings_song_scan_title) {
            SettingSwitchRow(
                icon = Icons.Filled.LibraryMusic,
                titleRes = R.string.settings_auto_scan_title,
                subtitleRes = R.string.settings_auto_scan_subtitle,
                checked = settings.autoScanEnabled,
                onCheckedChange = onAutoScanChange,
            )
            SettingsDivider()
            SettingSwitchRow(
                icon = Icons.Filled.Timer,
                titleRes = R.string.settings_filter_duration_title,
                subtitleRes = R.string.settings_filter_duration_subtitle,
                checked = settings.durationFilterEnabled,
                onCheckedChange = onDurationFilterChange,
            )
            SettingsDivider()
            SettingSwitchRow(
                icon = Icons.Filled.CleaningServices,
                titleRes = R.string.settings_filter_size_title,
                subtitleRes = R.string.settings_filter_size_subtitle,
                checked = settings.sizeFilterEnabled,
                onCheckedChange = onSizeFilterChange,
            )
        }

        SettingsSection(titleRes = R.string.settings_scan_directories_title) {
            SettingValueRow(
                icon = Icons.Filled.FolderOpen,
                titleRes = R.string.settings_scan_select_directory_title,
                subtitleRes = R.string.settings_scan_select_directory_subtitle,
                value = settings.scanDirectory ?: "全部音频目录",
                onClick = { folderPicker.launch(null) },
            )
            if (settings.scanDirectory != null) {
                SettingsDivider()
                SettingValueRow(
                    icon = Icons.Filled.Clear,
                    title = "清除指定目录",
                    subtitle = "重置为扫描设备全部音频文件",
                    value = "重置",
                    onClick = {
                        onScanDirectoryChange(null)
                        Toast.makeText(context, "已恢复全盘扫描", Toast.LENGTH_SHORT).show()
                        onRescan()
                    },
                )
            }
            SettingsDivider()
            SettingValueRow(
                icon = Icons.Filled.Refresh,
                titleRes = R.string.settings_scan_rescan_title,
                subtitleRes = R.string.settings_scan_rescan_subtitle,
                onClick = onRescan,
            )
        }

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            val hasAllFilesAccess = com.deckmusic.app.util.StoragePermissionUtils.hasAllFilesAccessPermission()
            SettingsSection(title = "存储与文件管理权限") {
                SettingValueRow(
                    icon = Icons.Filled.FolderOpen,
                    title = "所有文件访问权限",
                    subtitle = if (hasAllFilesAccess) "已开启，直接修改与重命名源文件无需系统拦截确认" else "未开启，直接重命名源文件需在系统设置中开启此权限",
                    value = if (hasAllFilesAccess) "已开启" else "去开启",
                    onClick = { com.deckmusic.app.util.StoragePermissionUtils.openAllFilesAccessSettings(context) },
                )
            }
        }
    }
}



private suspend fun extractSeedColorFromImage(context: Context, uri: Uri): Int? = withContext(Dispatchers.Default) {
    try {
        val bitmap = context.contentResolver.openInputStream(uri)?.use { input ->
            BitmapFactory.decodeStream(input)
        } ?: return@withContext null
        val palette = Palette.from(bitmap)
            .resizeBitmapArea(128 * 128)
            .maximumColorCount(16)
            .generate()
        palette.vibrantSwatch?.rgb
            ?: palette.dominantSwatch?.rgb
            ?: palette.mutedSwatch?.rgb
            ?: palette.lightVibrantSwatch?.rgb
            ?: palette.darkVibrantSwatch?.rgb
    } catch (_: Throwable) {
        null
    }
}

private fun Int.toHexColor(): String = "#%06X".format(0xFFFFFF and this)

private enum class SettingsPage(
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int,
    val icon: ImageVector,
) {
    ThirdPartyPlatforms(
        titleRes = R.string.settings_platforms_title,
        subtitleRes = R.string.settings_platforms_subtitle,
        icon = Icons.Filled.AccountCircle,
    ),
    General(
        titleRes = R.string.settings_general_title,
        subtitleRes = R.string.settings_general_subtitle,
        icon = Icons.Filled.Settings,
    ),
    Theme(
        titleRes = R.string.settings_theme_title,
        subtitleRes = R.string.settings_theme_subtitle,
        icon = Icons.Filled.Palette,
    ),
    Personalization(
        titleRes = R.string.settings_personalization_title,
        subtitleRes = R.string.settings_personalization_subtitle,
        icon = Icons.Filled.Tune,
    ),
    Motion(
        titleRes = R.string.settings_motion_title,
        subtitleRes = R.string.settings_motion_subtitle,
        icon = Icons.Filled.GraphicEq,
    ),
    Scan(
        titleRes = R.string.settings_scan_title,
        subtitleRes = R.string.settings_scan_subtitle,
        icon = Icons.Filled.LibraryMusic,
    ),
    About(
        titleRes = R.string.settings_about_title_group,
        subtitleRes = R.string.settings_about_subtitle_group,
        icon = Icons.Filled.Info,
    ),
}

@StringRes
private fun AppThemeMode.labelRes(): Int = when (this) {
    AppThemeMode.SYSTEM -> R.string.settings_theme_mode_system
    AppThemeMode.DARK -> R.string.settings_theme_mode_dark
    AppThemeMode.LIGHT -> R.string.settings_theme_mode_light
}

@StringRes
private fun AppThemeMode.descriptionRes(): Int = when (this) {
    AppThemeMode.SYSTEM -> R.string.settings_theme_mode_system_desc
    AppThemeMode.DARK -> R.string.settings_theme_mode_dark_desc
    AppThemeMode.LIGHT -> R.string.settings_theme_mode_light_desc
}
