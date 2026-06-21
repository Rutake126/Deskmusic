package com.deckmusic.app.ui.settings

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.BitmapFactory
import android.graphics.Color.TRANSPARENT
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Cached
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Colorize
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SettingsRemote
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.deckmusic.app.R
import com.deckmusic.app.data.model.LyricProvider
import com.deckmusic.app.data.model.LyricsApiSettings
import com.deckmusic.app.data.model.MusicScanMode
import com.deckmusic.app.data.model.MusicScanSettings
import com.deckmusic.app.data.model.PlaybackSettings
import com.deckmusic.app.ui.theme.AccentColorPreset
import com.deckmusic.app.ui.theme.AppThemeMode
import com.deckmusic.app.ui.theme.AppThemeSettings
import com.deckmusic.app.ui.theme.MonetColorSource
import com.deckmusic.app.ui.theme.NotificationBarStyle
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val SettingsBackButtonVisualOffset = (-8).dp
private val SettingsBackIconSize = 32.dp
private val SettingsRowHorizontalPadding = 4.dp
private val SettingsHomeCardShape = RoundedCornerShape(18.dp)
private val SettingsHomeIconShape = RoundedCornerShape(12.dp)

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
    lyricsApiSettingsViewModel: LyricsApiSettingsViewModel = hiltViewModel(),
    playbackSettingsViewModel: PlaybackSettingsViewModel = hiltViewModel(),
    musicScanSettingsViewModel: MusicScanSettingsViewModel = hiltViewModel(),
) {
    val lyricsApiSettings by lyricsApiSettingsViewModel.settings.collectAsStateWithLifecycle()
    val playbackSettings by playbackSettingsViewModel.settings.collectAsStateWithLifecycle()
    val musicScanSettings by musicScanSettingsViewModel.settings.collectAsStateWithLifecycle()
    var currentPage by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    val context = LocalContext.current
    val view = LocalView.current
    val pageBackground = MaterialTheme.colorScheme.background
    val useDarkStatusBarIcons = pageBackground.luminance() > 0.5f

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
                onBack = onNavigateBack,
                onPageSelected = { currentPage = it },
            )
        } else {
            SettingsSubPageHeader(
                page = currentPage!!,
                onBack = { currentPage = null },
            )
            when (currentPage) {
                SettingsPage.Playback -> PlaybackSettingsPage(
                    settings = playbackSettings,
                    onGaplessPlaybackChange = playbackSettingsViewModel::setGaplessPlaybackEnabled,
                    onFadeDurationChange = playbackSettingsViewModel::setFadeDurationSeconds,
                    onDuckOnTransientLossChange = playbackSettingsViewModel::setDuckOnTransientLoss,
                )
                SettingsPage.Scan -> ScanSettingsPage(
                    settings = musicScanSettings,
                    onAutoScanChange = musicScanSettingsViewModel::setAutoScanEnabled,
                    onDurationFilterChange = musicScanSettingsViewModel::setDurationFilterEnabled,
                    onSizeFilterChange = musicScanSettingsViewModel::setSizeFilterEnabled,
                    onScanModeChange = { mode ->
                        musicScanSettingsViewModel.setScanMode(mode.toRepositoryMode())
                        if (mode == ScanMode.MetadataOnly) {
                            musicScanSettingsViewModel.setDurationFilterEnabled(false)
                            musicScanSettingsViewModel.setSizeFilterEnabled(false)
                        } else {
                            musicScanSettingsViewModel.setDurationFilterEnabled(true)
                            musicScanSettingsViewModel.setSizeFilterEnabled(true)
                        }
                    },
                )
                SettingsPage.Theme -> ThemeSettingsPage(
                    themeSettings = themeSettings,
                    onThemeModeChange = onThemeModeChange,
                    onAccentColorChange = onAccentColorChange,
                    onLockScreenEnabledChange = onLockScreenEnabledChange,
                    onNotificationStyleChange = onNotificationStyleChange,
                )
                SettingsPage.Monet -> MonetSettingsPage(
                    themeSettings = themeSettings,
                    onMonetColorSourceChange = onMonetColorSourceChange,
                    onCustomSeedColorChange = onCustomSeedColorChange,
                    onImageSeedColorChange = onImageSeedColorChange,
                )
                SettingsPage.Api -> ApiSettingsPage(
                    settings = lyricsApiSettings,
                    onProviderEnabledChange = lyricsApiSettingsViewModel::setProviderEnabled,
                )
                SettingsPage.About -> AboutSettingsPage()
                null -> Unit
            }
        }
        Spacer(modifier = Modifier.height(112.dp))
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun SettingsHome(
    onBack: () -> Unit,
    onPageSelected: (SettingsPage) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SettingsHomeHeader(onBack = onBack)
        SettingsHomeGroup(
            titleRes = R.string.settings_home_group_general,
            pages = listOf(SettingsPage.Playback, SettingsPage.Scan),
            onPageSelected = onPageSelected,
        )
        SettingsHomeGroup(
            titleRes = R.string.settings_home_group_personalization,
            pages = listOf(SettingsPage.Theme, SettingsPage.Monet),
            onPageSelected = onPageSelected,
        )
        SettingsHomeGroup(
            titleRes = R.string.settings_home_group_advanced_about,
            pages = listOf(SettingsPage.Api, SettingsPage.About),
            onPageSelected = onPageSelected,
        )
    }
}

@Composable
private fun SettingsHomeHeader(
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsBackButton(onClick = onBack)
    }
}

@Composable
private fun SettingsHomeGroup(
    @StringRes titleRes: Int,
    pages: List<SettingsPage>,
    onPageSelected: (SettingsPage) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(titleRes),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 8.dp),
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = SettingsHomeCardShape,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
            ) {
                pages.forEachIndexed { index, page ->
                    MenuEntryRow(
                        icon = page.icon,
                        titleRes = page.titleRes,
                        subtitleRes = page.subtitleRes,
                        onClick = { onPageSelected(page) },
                    )
                    if (index != pages.lastIndex) {
                        Spacer(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 72.dp, end = 20.dp)
                                .height(1.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSubPageHeader(
    page: SettingsPage,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsBackButton(onClick = onBack)
        Text(
            text = stringResource(page.titleRes),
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
private fun PlaybackSettingsPage(
    settings: PlaybackSettings,
    onGaplessPlaybackChange: (Boolean) -> Unit,
    onFadeDurationChange: (Int) -> Unit,
    onDuckOnTransientLossChange: (Boolean) -> Unit,
) {
    var showFadeDialog by rememberSaveable { mutableStateOf(false) }
    SettingsList {
        SettingOptionHeader(
            icon = Icons.Filled.GraphicEq,
            titleRes = R.string.settings_audio_output_title,
            subtitleRes = R.string.settings_audio_output_subtitle,
        )
        SettingSwitchRow(
            icon = Icons.Filled.Sync,
            titleRes = R.string.settings_gapless_title,
            subtitleRes = R.string.settings_gapless_subtitle,
            checked = settings.gaplessPlaybackEnabled,
            onCheckedChange = onGaplessPlaybackChange,
        )
        SettingValueRow(
            icon = Icons.Filled.Cached,
            titleRes = R.string.settings_crossfade_title,
            subtitleRes = R.string.settings_crossfade_subtitle,
            value = stringResource(R.string.settings_crossfade_value_seconds, settings.fadeDurationSeconds),
            onClick = { showFadeDialog = true },
        )
        SettingSwitchRow(
            icon = Icons.Filled.GraphicEq,
            titleRes = R.string.settings_audio_output_title,
            subtitleRes = R.string.settings_audio_output_subtitle,
            checked = settings.duckOnTransientLoss,
            onCheckedChange = onDuckOnTransientLossChange,
        )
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

@Composable
private fun ScanSettingsPage(
    settings: MusicScanSettings,
    onAutoScanChange: (Boolean) -> Unit,
    onDurationFilterChange: (Boolean) -> Unit,
    onSizeFilterChange: (Boolean) -> Unit,
    onScanModeChange: (ScanMode) -> Unit,
) {
    val selectedScanMode = settings.toUiScanMode()
    SettingsList {
        SettingSwitchRow(
            icon = Icons.Filled.LibraryMusic,
            titleRes = R.string.settings_auto_scan_title,
            subtitleRes = R.string.settings_auto_scan_subtitle,
            checked = settings.autoScanEnabled,
            onCheckedChange = onAutoScanChange,
        )
        SettingValueRow(
            icon = Icons.Filled.FolderOpen,
            titleRes = R.string.settings_scan_directories_title,
            subtitleRes = R.string.settings_scan_directories_subtitle,
        )
        SettingSwitchRow(
            icon = Icons.Filled.Timer,
            titleRes = R.string.settings_filter_duration_title,
            subtitleRes = R.string.settings_filter_duration_subtitle,
            checked = settings.durationFilterEnabled,
            onCheckedChange = onDurationFilterChange,
        )
        SettingSwitchRow(
            icon = Icons.Filled.Brush,
            titleRes = R.string.settings_filter_size_title,
            subtitleRes = R.string.settings_filter_size_subtitle,
            checked = settings.sizeFilterEnabled,
            onCheckedChange = onSizeFilterChange,
        )
        ScanModeRadioGroup(
            selectedMode = selectedScanMode,
            onModeSelected = onScanModeChange,
        )
    }
}

@Composable
private fun ThemeSettingsPage(
    themeSettings: AppThemeSettings,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onAccentColorChange: (AccentColorPreset) -> Unit,
    onLockScreenEnabledChange: (Boolean) -> Unit,
    onNotificationStyleChange: (NotificationBarStyle) -> Unit,
) {
    SettingsList {
        SettingOptionHeader(
            icon = Icons.Filled.Palette,
            titleRes = R.string.settings_theme_mode_title,
            subtitleRes = R.string.settings_theme_mode_subtitle,
        )
        AppThemeMode.values().forEach { mode ->
            RadioOptionRow(
                selected = themeSettings.themeMode == mode,
                titleRes = mode.labelRes(),
                subtitleRes = mode.descriptionRes(),
                onClick = { onThemeModeChange(mode) },
            )
        }

        SettingOptionHeader(
            icon = Icons.Filled.Brush,
            titleRes = R.string.settings_accent_color_title,
            subtitleRes = R.string.settings_accent_color_subtitle,
        )
        AccentColorPreset.values().forEach { accent ->
            RadioOptionRow(
                selected = themeSettings.monetColorSource == MonetColorSource.OFF &&
                    themeSettings.accentColor == accent,
                titleRes = accent.labelRes(),
                subtitleRes = accent.descriptionRes(),
                onClick = { onAccentColorChange(accent) },
            )
        }

        @Suppress("UNUSED_EXPRESSION")
        themeSettings.lockScreenEnabled
        @Suppress("UNUSED_EXPRESSION")
        themeSettings.notificationStyle
        @Suppress("UNUSED_EXPRESSION")
        onLockScreenEnabledChange
        @Suppress("UNUSED_EXPRESSION")
        onNotificationStyleChange
    }
}

@Composable
private fun MonetSettingsPage(
    themeSettings: AppThemeSettings,
    onMonetColorSourceChange: (MonetColorSource) -> Unit,
    onCustomSeedColorChange: (Int) -> Unit,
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

    SettingsList {
        SettingOptionHeader(
            icon = Icons.Filled.Wallpaper,
            titleRes = R.string.settings_monet_source_title,
            subtitleRes = R.string.settings_monet_source_subtitle,
        )
        MonetColorSource.values().forEach { source ->
            RadioOptionRow(
                selected = themeSettings.monetColorSource == source,
                titleRes = source.labelRes(),
                subtitleRes = source.descriptionRes(),
                onClick = { onMonetColorSourceChange(source) },
            )
        }

        SettingOptionHeader(
            icon = Icons.Filled.Brush,
            titleRes = R.string.settings_monet_seed_title,
            subtitleRes = R.string.settings_monet_seed_subtitle,
        )
        AccentColorPreset.values().forEach { preset ->
            RadioOptionRow(
                selected = themeSettings.monetColorSource == MonetColorSource.SEED &&
                    themeSettings.customSeedColorArgb == preset.color.toArgb(),
                titleRes = preset.labelRes(),
                subtitleRes = preset.descriptionRes(),
                onClick = { onCustomSeedColorChange(preset.color.toArgb()) },
            )
        }

        SettingValueRow(
            icon = Icons.Filled.Palette,
            titleRes = R.string.settings_monet_image_title,
            subtitleRes = R.string.settings_monet_image_subtitle,
            value = themeSettings.imageSeedColorArgb?.toHexColor()
                ?: stringResource(R.string.settings_monet_image_empty),
            onClick = { imagePicker.launch("image/*") },
        )

        SettingOptionHeader(
            icon = Icons.Filled.Info,
            titleRes = R.string.settings_monet_note_title,
            subtitleRes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                R.string.settings_monet_note_supported
            } else {
                R.string.settings_monet_note_unsupported
            },
        )
    }
}

@Composable
private fun AboutSettingsPage() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 72.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(R.drawable.launcher_mark),
            contentDescription = stringResource(R.string.app_name),
            modifier = Modifier.size(112.dp),
        )
        Spacer(modifier = Modifier.height(30.dp))
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineLarge.copy(
                fontSize = MaterialTheme.typography.headlineLarge.fontSize * 0.85f,
            ),
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.settings_version_value),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ApiSettingsPage(
    settings: LyricsApiSettings,
    onProviderEnabledChange: (LyricProvider, Boolean) -> Unit,
) {
    SettingsList {
        SettingSwitchRow(
            icon = Icons.Filled.MusicNote,
            titleRes = R.string.settings_lyrics_provider_lrclib,
            subtitleRes = R.string.settings_lyrics_provider_lrclib_subtitle,
            checked = settings.lrclibEnabled,
            onCheckedChange = { onProviderEnabledChange(LyricProvider.LRCLIB, it) },
        )
        SettingSwitchRow(
            icon = Icons.Filled.Sync,
            titleRes = R.string.settings_lyrics_provider_netease_native,
            subtitleRes = R.string.settings_lyrics_provider_netease_native_subtitle,
            checked = settings.neteaseNativeEnabled,
            onCheckedChange = { onProviderEnabledChange(LyricProvider.NETEASE_NATIVE, it) },
        )
        SettingSwitchRow(
            icon = Icons.Filled.LibraryMusic,
            titleRes = R.string.settings_lyrics_provider_qq_native,
            subtitleRes = R.string.settings_lyrics_provider_qq_native_subtitle,
            checked = settings.qqNativeEnabled,
            onCheckedChange = { onProviderEnabledChange(LyricProvider.QQ_NATIVE, it) },
        )
    }
}

@Composable
private fun SettingsList(
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        content()
    }
}

@Composable
private fun MenuEntryRow(
    icon: ImageVector,
    @StringRes titleRes: Int,
    @StringRes subtitleRes: Int,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 14.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), SettingsHomeIconShape),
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
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(subtitleRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
private fun SettingSwitchRow(
    icon: ImageVector,
    @StringRes titleRes: Int,
    @StringRes subtitleRes: Int,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    SettingRow(
        icon = icon,
        titleRes = titleRes,
        subtitleRes = subtitleRes,
        modifier = Modifier.clickable { onCheckedChange(!checked) },
    ) {
        Switch(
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
    @StringRes titleRes: Int,
    @StringRes subtitleRes: Int,
    value: String? = null,
    onClick: () -> Unit = {},
) {
    SettingRow(
        icon = icon,
        titleRes = titleRes,
        subtitleRes = subtitleRes,
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        if (value != null) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.width(4.dp))
        }
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp),
        )
    }
}

private suspend fun extractSeedColorFromImage(context: Context, uri: Uri): Int? = withContext(Dispatchers.Default) {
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
}

private fun Int.toHexColor(): String = "#%06X".format(0xFFFFFF and this)

@Composable
private fun SettingOptionHeader(
    icon: ImageVector,
    @StringRes titleRes: Int,
    @StringRes subtitleRes: Int,
) {
    SettingRow(
        icon = icon,
        titleRes = titleRes,
        subtitleRes = subtitleRes,
    ) {}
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
            .padding(start = 38.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(
                selectedColor = MaterialTheme.colorScheme.primary,
                unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = stringResource(subtitleRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    @StringRes titleRes: Int,
    @StringRes subtitleRes: Int,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsRowHorizontalPadding, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(28.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(subtitleRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            trailing()
        }
    }
}

@Composable
private fun ScanModeRadioGroup(
    selectedMode: ScanMode,
    onModeSelected: (ScanMode) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SettingRow(
            icon = Icons.Filled.MusicNote,
            titleRes = R.string.settings_scan_mode_title,
            subtitleRes = R.string.settings_scan_mode_subtitle,
        ) {
            Text(
                text = stringResource(selectedMode.labelRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ScanMode.values().forEach { mode ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onModeSelected(mode) }
                    .padding(start = 38.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = selectedMode == mode,
                    onClick = { onModeSelected(mode) },
                    colors = RadioButtonDefaults.colors(
                        selectedColor = MaterialTheme.colorScheme.primary,
                        unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(mode.labelRes),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = stringResource(mode.descriptionRes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private enum class SettingsPage(
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int,
    val icon: ImageVector,
) {
    Playback(
        titleRes = R.string.settings_playback_group,
        subtitleRes = R.string.settings_playback_menu_subtitle,
        icon = Icons.Filled.GraphicEq,
    ),
    Scan(
        titleRes = R.string.settings_song_scan_title,
        subtitleRes = R.string.settings_scan_menu_subtitle,
        icon = Icons.Filled.LibraryMusic,
    ),
    Theme(
        titleRes = R.string.settings_theme_menu_title,
        subtitleRes = R.string.settings_theme_menu_subtitle,
        icon = Icons.Filled.Palette,
    ),
    Monet(
        titleRes = R.string.settings_monet_menu_title,
        subtitleRes = R.string.settings_monet_menu_subtitle,
        icon = Icons.Filled.Colorize,
    ),
    Api(
        titleRes = R.string.settings_api_menu_title,
        subtitleRes = R.string.settings_api_menu_subtitle,
        icon = Icons.Filled.SettingsRemote,
    ),
    About(
        titleRes = R.string.settings_about_menu_title,
        subtitleRes = R.string.settings_about_menu_subtitle,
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

@StringRes
private fun MonetColorSource.labelRes(): Int = when (this) {
    MonetColorSource.OFF -> R.string.settings_monet_source_off
    MonetColorSource.WALLPAPER -> R.string.settings_monet_source_wallpaper
    MonetColorSource.SEED -> R.string.settings_monet_source_seed
    MonetColorSource.IMAGE -> R.string.settings_monet_source_image
}

@StringRes
private fun MonetColorSource.descriptionRes(): Int = when (this) {
    MonetColorSource.OFF -> R.string.settings_monet_source_off_desc
    MonetColorSource.WALLPAPER -> R.string.settings_monet_source_wallpaper_desc
    MonetColorSource.SEED -> R.string.settings_monet_source_seed_desc
    MonetColorSource.IMAGE -> R.string.settings_monet_source_image_desc
}

@StringRes
private fun AccentColorPreset.labelRes(): Int = when (this) {
    AccentColorPreset.GREEN -> R.string.settings_accent_green
    AccentColorPreset.BLUE -> R.string.settings_accent_blue
    AccentColorPreset.ORANGE -> R.string.settings_accent_orange
    AccentColorPreset.SILVER -> R.string.settings_accent_silver
    AccentColorPreset.PURPLE -> R.string.settings_accent_purple
}

@StringRes
private fun AccentColorPreset.descriptionRes(): Int = when (this) {
    AccentColorPreset.GREEN -> R.string.settings_accent_green_desc
    AccentColorPreset.BLUE -> R.string.settings_accent_blue_desc
    AccentColorPreset.ORANGE -> R.string.settings_accent_orange_desc
    AccentColorPreset.SILVER -> R.string.settings_accent_silver_desc
    AccentColorPreset.PURPLE -> R.string.settings_accent_purple_desc
}

@StringRes
private fun NotificationBarStyle.labelRes(): Int = when (this) {
    NotificationBarStyle.FULL -> R.string.settings_notification_style_full
    NotificationBarStyle.COMPACT -> R.string.settings_notification_style_compact
}

@StringRes
private fun NotificationBarStyle.descriptionRes(): Int = when (this) {
    NotificationBarStyle.FULL -> R.string.settings_notification_style_full_desc
    NotificationBarStyle.COMPACT -> R.string.settings_notification_style_compact_desc
}

private enum class ScanMode(
    @StringRes val labelRes: Int,
    @StringRes val descriptionRes: Int,
) {
    Standard(
        labelRes = R.string.settings_scan_mode_standard,
        descriptionRes = R.string.settings_scan_mode_standard_desc,
    ),
    Deep(
        labelRes = R.string.settings_scan_mode_deep,
        descriptionRes = R.string.settings_scan_mode_deep_desc,
    ),
    MetadataOnly(
        labelRes = R.string.settings_scan_mode_metadata,
        descriptionRes = R.string.settings_scan_mode_metadata_desc,
    ),
}

private fun MusicScanSettings.toUiScanMode(): ScanMode =
    if (!durationFilterEnabled && !sizeFilterEnabled) {
        ScanMode.MetadataOnly
    } else {
        when (mode) {
            MusicScanMode.DEFAULT -> ScanMode.Standard
            MusicScanMode.CUSTOM -> ScanMode.Deep
            MusicScanMode.MANUAL -> ScanMode.Standard
        }
    }

private fun ScanMode.toRepositoryMode(): MusicScanMode = when (this) {
    ScanMode.Standard -> MusicScanMode.DEFAULT
    ScanMode.Deep -> MusicScanMode.CUSTOM
    ScanMode.MetadataOnly -> MusicScanMode.DEFAULT
}
