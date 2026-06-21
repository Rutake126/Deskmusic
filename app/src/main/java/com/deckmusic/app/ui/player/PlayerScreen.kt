package com.deckmusic.app.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.BitmapFactory
import android.graphics.Color.TRANSPARENT
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.view.WindowCompat
import androidx.palette.graphics.Palette
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import com.deckmusic.app.R
import com.deckmusic.app.data.lyrics.LyricsParser
import com.deckmusic.app.data.model.LyricProvider
import com.deckmusic.app.data.model.LyricsCandidate
import com.deckmusic.app.data.model.Song
import com.deckmusic.app.ui.theme.MotionDuration
import com.deckmusic.app.ui.theme.MotionEasing
import com.deckmusic.app.ui.theme.MotionSpec
import com.deckmusic.app.util.formatMmSs
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * 全屏播放器抽屉。从屏幕底部滑入/滑出，可见性受
 * [PlayerUiState.isFullPlayerExpanded] 控制（Req 7.9 与 [com.deckmusic.app.ui.components.MiniPlayer] 互斥；
 * Req 8.1 抽屉滑入动画；Req 8.23 顶部"收起"按钮触发反向动画）。
 *
 * 内容自上而下：
 * - 顶栏：左收起箭头 / 中"正在播放" / 右收藏切换（Req 8.2）。
 * - 中部黑胶视图：[AlbumArtVinyl] `large + withTonearm = true`，旋转受 `isPlaying` 控制
 *   （Req 8.3, 8.4, 8.5, 8.6）。
 * - 视觉化样式标签：频谱 / 波形 / 光圈，互斥高亮（Req 8.7, 8.8；Property 11）。
 * - 静态占位画布（Req 8.9）。
 * - 当前歌曲标题 + 艺术家（Req 8.10；Property 23）。
 * - 占位歌词文案（Req 8.11）。
 * - 进度条 + `MM:SS` 时间标签（Req 8.12, 8.13；拖动释放调用 [PlayerViewModel.seekTo]，Req 8.14）。
 * - 五个控制按钮：播放模式 / 上一曲 / 播放暂停（圆形大按钮）/ 下一曲 / 睡眠定时
 *   （Req 8.15, 8.16, 8.17, 8.18, 8.19, 8.20）。
 * - 底部音量滑块（Req 8.21, 8.22）。
 *
 * Requirements: 8.1, 8.2, 8.3, 8.6, 8.7, 8.8, 8.9, 8.10, 8.11, 8.12, 8.13, 8.14, 8.15,
 * 8.16, 8.17, 8.18, 8.19, 8.20, 8.21, 8.22, 8.23
 */
@Composable
fun PlayerScreen(
    modifier: Modifier = Modifier,
    viewModel: PlayerViewModel = hiltViewModel(),
    librarySongs: List<Song> = emptyList(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    if (state.isFullPlayerExpanded) {
        PlayerScreenContent(
            state = state,
            onCollapse = viewModel::collapseFullPlayer,
            onSeek = viewModel::seekTo,
            onCyclePlayMode = viewModel::cyclePlayMode,
            onPrevious = viewModel::previous,
            onTogglePlayPause = viewModel::togglePlayPause,
            onNext = viewModel::next,
            onSearchLyrics = viewModel::searchLyricsNow,
            onSaveManualLyrics = viewModel::saveManualLyrics,
            onSelectLyricCandidate = viewModel::selectLyricCandidate,
            onDismissLyricCandidates = viewModel::dismissLyricCandidateSheet,
            onPlayFromQueue = viewModel::playFromQueue,
            onRemoveFromQueue = viewModel::removeFromQueue,
            onClearQueue = viewModel::clearQueue,
            onStartSleepTimer = viewModel::startSleepTimer,
            onAdjustLyricOffset = viewModel::adjustLyricOffset,
            onConsumePlaybackError = viewModel::consumePlaybackError,
            librarySongs = librarySongs,
            modifier = modifier,
        )
    }
}

@Composable
private fun PlayerScreenContent(
    state: PlayerUiState,
    onCollapse: () -> Unit,
    onSeek: (Long) -> Unit,
    onCyclePlayMode: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onSearchLyrics: () -> Unit,
    onSaveManualLyrics: (String) -> Unit,
    onSelectLyricCandidate: (LyricsCandidate) -> Unit,
    onDismissLyricCandidates: () -> Unit,
    onPlayFromQueue: (List<Song>, Int) -> Unit,
    onRemoveFromQueue: (Long) -> Unit,
    onClearQueue: () -> Unit,
    onStartSleepTimer: (Int) -> Unit,
    onAdjustLyricOffset: (Long) -> Unit,
    onConsumePlaybackError: () -> Unit,
    librarySongs: List<Song>,
    modifier: Modifier = Modifier,
) {
    var showSleepDialog by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showStyleSheet by remember { mutableStateOf(false) }
    var showPasteLyricsEditor by remember { mutableStateOf(false) }
    var pastedLyrics by remember { mutableStateOf("") }
    var coverStyle by remember { mutableStateOf(CoverDisplayStyle.VINYL) }
    var displayMode by remember { mutableStateOf(PlayerDisplayMode.COVER) }
    val displayModeInteractionSource = remember { MutableInteractionSource() }

    val colorScheme = MaterialTheme.colorScheme
    val playerColorScheme = colorScheme.copy(
        primary = PlayerAccentGreen,
        onPrimary = Color.White,
        secondary = PlayerAccentGreen,
        onSecondary = Color.White,
        background = PlayerBackgroundSage,
        onBackground = PlayerTextInk,
        surface = PlayerPanelMint,
        onSurface = PlayerTextInk,
        surfaceVariant = PlayerBackgroundSage,
        onSurfaceVariant = PlayerTextInk.copy(alpha = 0.60f),
    )
    val bgTop = PlayerPanelMint
    val bgBottom = PlayerBackgroundSage
    val textPrimary = PlayerTextInk
    val textSecondary = PlayerTextInk.copy(alpha = 0.60f)
    val edgePadding = dimensionResource(R.dimen.player_edge_padding)
    val maxTurntableSize = dimensionResource(R.dimen.turntable_size)
    val useDarkPlayerStatusBarIcons = bgTop.luminance() > 0.5f
    val useDarkPlayerNavigationBarIcons = bgBottom.luminance() > 0.5f
    val restoreDarkSystemBarIcons = colorScheme.background.luminance() > 0.5f
    val hasCurrentSong = state.currentSong != null
    val density = LocalDensity.current
    val edgeSwipeWidthPx = with(density) { 72.dp.toPx() }
    val swipeBackThresholdPx = with(density) { 96.dp.toPx() }

    val context = LocalContext.current
    val view = LocalView.current
    LaunchedEffect(state.playbackErrorMessage) {
        state.playbackErrorMessage?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            onConsumePlaybackError()
        }
    }
    val lyricsFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val rawLyrics = context.contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            }.orEmpty()
            if (rawLyrics.isNotBlank()) {
                onSaveManualLyrics(rawLyrics)
                showStyleSheet = false
            }
        }
    }
    DisposableEffect(
        context,
        view,
        useDarkPlayerStatusBarIcons,
        useDarkPlayerNavigationBarIcons,
        restoreDarkSystemBarIcons,
    ) {
        val activity = context.findActivity()
        val window = activity?.window
        if (window != null) {
            window.statusBarColor = TRANSPARENT
            window.navigationBarColor = TRANSPARENT
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = useDarkPlayerStatusBarIcons
                isAppearanceLightNavigationBars = useDarkPlayerNavigationBarIcons
            }
        }
        onDispose {
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = restoreDarkSystemBarIcons
                    isAppearanceLightNavigationBars = restoreDarkSystemBarIcons
                }
            }
        }
    }
    LaunchedEffect(state.queueSheetRequest) {
        if (state.queueSheetRequest > 0L) {
            showQueueSheet = true
        }
    }

    val fillProgress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        fillProgress.snapTo(0f)
        fillProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = MotionDuration.BottomSheetEnter,
                easing = MotionEasing.EmphasizedDecelerate,
            ),
        )
    }

    MaterialTheme(colorScheme = playerColorScheme) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val progress = fillProgress.value
        val playerBackgroundAlpha = MotionEasing.Page.transform(revealFraction(progress, 0.00f, 0.55f))
        val backgroundScale = lerp(1.04f, 1f, playerBackgroundAlpha)
        val middlePreview = MotionEasing.Page.transform(revealFraction(progress, 0.28f, 0.55f))
        val detailResolve = MotionEasing.Page.transform(revealFraction(progress, 0.42f, 0.75f))

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = playerBackgroundAlpha
                    scaleX = backgroundScale
                    scaleY = backgroundScale
                }
                .background(Brush.verticalGradient(listOf(bgTop, bgBottom))),
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(onCollapse, edgeSwipeWidthPx, swipeBackThresholdPx) {
                    var dragStartX = 0f
                    var totalDrag = Offset.Zero
                    detectDragGestures(
                        onDragStart = { offset ->
                            dragStartX = offset.x
                            totalDrag = Offset.Zero
                        },
                        onDrag = { _, dragAmount ->
                            if (dragStartX <= edgeSwipeWidthPx) {
                                totalDrag += dragAmount
                            }
                        },
                        onDragEnd = {
                            val horizontalEnough = totalDrag.x > swipeBackThresholdPx
                            val mostlyHorizontal = abs(totalDrag.x) > abs(totalDrag.y) * 1.4f
                            if (dragStartX <= edgeSwipeWidthPx && horizontalEnough && mostlyHorizontal) {
                                onCollapse()
                            }
                            totalDrag = Offset.Zero
                        },
                        onDragCancel = {
                            totalDrag = Offset.Zero
                        },
                    )
                },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = edgePadding),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PlayerProgressReveal(
                    progress = progress,
                    start = 0.18f,
                    end = 0.50f,
                    slideDistance = 18.dp,
                ) {
                    TopBar(
                        song = state.currentSong,
                        isPlaying = state.isPlaying,
                        isCoverMode = displayMode == PlayerDisplayMode.COVER,
                        tint = textPrimary,
                        onCollapse = onCollapse,
                    )
                }

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    val coverGrowth = revealFraction(progress, 0.28f, 0.75f)
                    val turntableSize = minOf(
                        maxWidth * lerp(0.56f, 0.85f, coverGrowth),
                        maxHeight * lerp(0.36f, 0.50f, coverGrowth),
                        maxTurntableSize * 1.25f,
                    )
                    val upperAreaHeight = maxHeight * when (displayMode) {
                        PlayerDisplayMode.COVER -> 0.56f
                        PlayerDisplayMode.LYRICS -> 0.54f
                    }
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(upperAreaHeight)
                                .clickable(
                                    enabled = hasCurrentSong,
                                    interactionSource = displayModeInteractionSource,
                                    indication = null,
                                    onClick = {
                                        displayMode = when (displayMode) {
                                            PlayerDisplayMode.COVER -> PlayerDisplayMode.LYRICS
                                            PlayerDisplayMode.LYRICS -> PlayerDisplayMode.COVER
                                        }
                                    },
                                )
                                .graphicsLayer {
                                    alpha = lerp(0.30f, 1f, detailResolve) * middlePreview
                                    scaleX = lerp(0.985f, 1f, detailResolve)
                                    scaleY = lerp(0.985f, 1f, detailResolve)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Crossfade(
                                targetState = displayMode,
                                animationSpec = MotionSpec.modeSwitch(),
                                label = "playerDisplayModeCrossfade",
                            ) { mode ->
                                when (mode) {
                                    PlayerDisplayMode.COVER -> CoverDisplay(
                                        state = state,
                                        coverStyle = coverStyle,
                                        turntableSize = turntableSize,
                                        textPrimary = textPrimary,
                                        textSecondary = textSecondary,
                                    )
                                    PlayerDisplayMode.LYRICS -> LyricsDisplay(
                                            textPrimary = textPrimary,
                                            textSecondary = textSecondary,
                                            lyricsState = state.lyrics,
                                            progressMs = state.progressMs,
                                            lyricOffsetMs = state.lyricOffsetMs,
                                            onSearchLyrics = onSearchLyrics,
                                            onAdjustLyricOffset = onAdjustLyricOffset,
                                            modifier = Modifier.fillMaxSize(),
                                        )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(28.dp))

                        PlayerProgressReveal(
                            progress = progress,
                            start = 0.20f,
                            end = 0.55f,
                            slideDistance = 26.dp,
                        ) {
                            ProgressSection(
                                progressMs = state.progressMs,
                                durationMs = state.durationMs,
                                labelColor = textSecondary,
                                enabled = hasCurrentSong,
                                onSeek = onSeek,
                            )
                        }

                        Spacer(modifier = Modifier.height(24.dp))

                        ControlsRow(
                            playMode = state.playMode,
                            isPlaying = state.isPlaying,
                            tint = textPrimary,
                            playbackEnabled = hasCurrentSong,
                            revealProgress = progress,
                            onCyclePlayMode = onCyclePlayMode,
                            onPrevious = onPrevious,
                            onTogglePlayPause = onTogglePlayPause,
                            onNext = onNext,
                            onOpenQueue = { showQueueSheet = true },
                        )

                        Spacer(modifier = Modifier.height(24.dp))

                        PlayerProgressReveal(
                            progress = progress,
                            start = 0.62f,
                            end = 0.88f,
                            slideDistance = 6.dp,
                        ) {
                            UtilityActionsRow(
                                tint = textPrimary,
                                onOpenSleepTimer = { showSleepDialog = true },
                                onOpenStyleSheet = { showStyleSheet = true },
                            )
                        }
                    }
                }
            }
        }
    }
    }

    if (showSleepDialog) {
        SleepTimerDialog(
            onSelectMinutes = { minutes ->
                onStartSleepTimer(minutes)
                showSleepDialog = false
            },
            onDismiss = { showSleepDialog = false },
        )
    }
    QueueSheet(
        visible = showQueueSheet,
        queue = state.queue,
        librarySongs = librarySongs,
        currentSong = state.currentSong,
        onDismiss = { showQueueSheet = false },
        onSongClick = { songs, index ->
            onPlayFromQueue(songs, index)
            showQueueSheet = false
        },
        onRemoveSong = onRemoveFromQueue,
        onClearQueue = {
            onClearQueue()
            showQueueSheet = false
        },
    )
    if (showStyleSheet) {
        AddLyricsSheet(
            onPasteLyrics = {
                showStyleSheet = false
                showPasteLyricsEditor = true
            },
            onImportLyricsFile = {
                lyricsFileLauncher.launch(arrayOf("text/*", "application/octet-stream"))
            },
            onDismiss = { showStyleSheet = false },
        )
    }
    if (showPasteLyricsEditor) {
        PasteLyricsScreen(
            lyrics = pastedLyrics,
            onLyricsChange = { pastedLyrics = it },
            onSave = {
                onSaveManualLyrics(pastedLyrics)
                showPasteLyricsEditor = false
            },
            onDismiss = { showPasteLyricsEditor = false },
        )
    }
    if (state.showLyricCandidateSheet) {
        LyricCandidateSheet(
            candidates = state.lyricCandidates,
            onSelect = onSelectLyricCandidate,
            onDismiss = onDismissLyricCandidates,
        )
    }
}

private enum class CoverDisplayStyle { VINYL, ROUNDED_RECT }

private enum class VisualizerRenderStyle { GRADIENT_FILL, LINE_CONNECT }

private enum class PlayerDisplayMode { COVER, LYRICS }

private val PlayerBackgroundSage = Color(0xFFF4FBF3)
private val PlayerPanelMint = Color(0xFFD0E9D4)
private val PlayerTextInk = Color(0xFF171D18)
private val PlayerVinylCarbon = Color(0xFF1A1A1A)
private val PlayerAccentGreen = Color(0xFF4E6354)
private val PlayerBackButtonVisualOffset = 0.dp
private val PlayerBackIconSize = 32.dp
private val PasteLyricsBackButtonVisualOffset = (-8).dp

private fun revealFraction(progress: Float, start: Float, end: Float): Float =
    ((progress - start) / (end - start)).coerceIn(0f, 1f)

private fun lerp(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction.coerceIn(0f, 1f)

private fun controlledPlayerBackground(color: Color, surface: Color): Color {
    val lum = color.luminance()
    return when {
        lum > 0.82f -> lerp(color, surface, 0.52f)
        lum < 0.08f -> lerp(color, surface, 0.24f)
        else -> color
    }
}

private fun readableTextColor(background: Color, preferDark: Color): Color {
    val dark = preferDark.copy(alpha = 0.94f)
    val light = Color.White.copy(alpha = 0.92f)
    return if (contrastRatio(background, dark) >= contrastRatio(background, light)) dark else light
}

private fun contrastRatio(a: Color, b: Color): Float {
    val lighter = maxOf(a.luminance(), b.luminance())
    val darker = minOf(a.luminance(), b.luminance())
    return (lighter + 0.05f) / (darker + 0.05f)
}

@Composable
private fun PlayerProgressReveal(
    progress: Float,
    start: Float,
    end: Float,
    slideDistance: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val fraction = MotionEasing.Page.transform(revealFraction(progress, start, end))
    val slidePx = with(density) { slideDistance.toPx() }
    Box(
        modifier = modifier.graphicsLayer {
            alpha = fraction
            translationY = slidePx * (1f - fraction)
        },
    ) {
        content()
    }
}

@Composable
private fun PlayerReveal(
    delayMillis: Int,
    slideDistance: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val slidePx = with(density) { slideDistance.roundToPx() }
    AnimatedVisibility(
        visible = true,
        enter = fadeIn(
            animationSpec = tween(
                durationMillis = MotionDuration.PageEnter,
                delayMillis = delayMillis,
                easing = MotionEasing.Page,
            ),
        ) + slideInVertically(
            initialOffsetY = { slidePx },
            animationSpec = tween(
                durationMillis = MotionDuration.PageEnter,
                delayMillis = delayMillis,
                easing = MotionEasing.Page,
            ),
        ),
        exit = fadeOut(animationSpec = MotionSpec.pageExit()),
        modifier = modifier,
    ) {
        content()
    }
}

@Composable
private fun PlayerControlReveal(
    progress: Float,
    start: Float,
    end: Float,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val fraction = MotionEasing.PlayPauseFeedback.transform(revealFraction(progress, start, end))
    Box(
        modifier = modifier.graphicsLayer {
            alpha = fraction
            scaleX = lerp(0.85f, 1f, fraction)
            scaleY = lerp(0.85f, 1f, fraction)
        },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

// region 亚克力唱盘 / 顶栏 / 视觉化 / 占位 / 标题 / 歌词

@Composable
private fun CoverDisplay(
    state: PlayerUiState,
    coverStyle: CoverDisplayStyle,
    turntableSize: Dp,
    textPrimary: Color,
    textSecondary: Color,
    modifier: Modifier = Modifier,
) {
    val songId = state.currentSong?.id
    val coverSlide = remember { Animatable(0f) }
    LaunchedEffect(songId) {
        if (songId != null) {
            coverSlide.snapTo(36f)
            coverSlide.animateTo(0f, animationSpec = MotionSpec.pageEnter())
        }
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.Top,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.graphicsLayer {
                translationX = coverSlide.value
                alpha = 1f - (coverSlide.value / 120f).coerceIn(0f, 0.24f)
            },
        ) {
            AlbumCoverCard(
                albumArtUri = state.currentSong?.albumArtUri,
                coverStyle = coverStyle,
                deckSize = turntableSize,
            )
        }

        Spacer(modifier = Modifier.height(30.dp))

        CoverLyricsSummary(
            lyricsState = state.lyrics,
            progressMs = state.progressMs,
            lyricOffsetMs = state.lyricOffsetMs,
            isPlaying = state.isPlaying,
            primaryColor = textPrimary,
            secondaryColor = textSecondary,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CoverLyricsSummary(
    lyricsState: LyricsUiState,
    progressMs: Long,
    lyricOffsetMs: Long,
    isPlaying: Boolean,
    primaryColor: Color,
    secondaryColor: Color,
) {
    val lines = (lyricsState as? LyricsUiState.Loaded)?.lines.orEmpty()
    val effectiveProgress = progressMs + lyricOffsetMs
    val currentIndex = remember(lines, effectiveProgress) {
        findCurrentLyricIndex(lines, effectiveProgress)
    }
    val currentText = lines.getOrNull(currentIndex)?.text.orEmpty()
    val nextText = lines.getOrNull(currentIndex + 1)?.text.orEmpty()
    val fallbackText = when (lyricsState) {
        LyricsUiState.Loading -> stringResource(R.string.player_lyrics_searching)
        else -> stringResource(R.string.player_no_lyrics)
    }
    val isShowingFallback = currentText.isBlank()
    val currentMarquee = if (!isShowingFallback && isPlaying) {
        Modifier.basicMarquee(iterations = Int.MAX_VALUE)
    } else {
        Modifier
    }
    val nextMarquee = if (nextText.isNotBlank() && isPlaying) {
        Modifier.basicMarquee(iterations = Int.MAX_VALUE)
    } else {
        Modifier
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(86.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.Start,
    ) {
        Text(
            text = if (isShowingFallback) fallbackText else currentText,
            fontSize = 30.sp,
            lineHeight = 36.sp,
            fontWeight = FontWeight.SemiBold,
            color = primaryColor,
            textAlign = TextAlign.Start,
            modifier = Modifier
                .fillMaxWidth()
                .then(currentMarquee),
            maxLines = 1,
            overflow = if (isPlaying) TextOverflow.Clip else TextOverflow.Ellipsis,
        )
        if (!isShowingFallback) {
            Text(
                text = nextText,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Medium,
                color = secondaryColor.copy(alpha = 0.70f),
                textAlign = TextAlign.Start,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(nextMarquee),
                maxLines = 1,
                overflow = if (isPlaying) TextOverflow.Clip else TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LyricsDisplay(
    textPrimary: Color,
    textSecondary: Color,
    lyricsState: LyricsUiState,
    progressMs: Long,
    lyricOffsetMs: Long,
    onSearchLyrics: () -> Unit,
    onAdjustLyricOffset: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        when (lyricsState) {
            LyricsUiState.Idle,
            LyricsUiState.Empty -> EmptyLyricsState(
                textSecondary = textSecondary,
                onSearchLyrics = onSearchLyrics,
            )
            LyricsUiState.Loading -> Text(
                text = stringResource(R.string.player_lyrics_searching),
                style = MaterialTheme.typography.titleMedium,
                color = textSecondary,
                textAlign = TextAlign.Center,
            )
            is LyricsUiState.Error -> EmptyLyricsState(
                textSecondary = textSecondary,
                onSearchLyrics = onSearchLyrics,
            )
            is LyricsUiState.Loaded -> LyricsList(
                lines = lyricsState.lines,
                progressMs = progressMs + lyricOffsetMs,
                lyricOffsetMs = lyricOffsetMs,
                textPrimary = textPrimary,
                textSecondary = textSecondary,
                onAdjustLyricOffset = onAdjustLyricOffset,
            )
        }
    }
}

@Composable
private fun EmptyLyricsState(
    textSecondary: Color,
    message: String = stringResource(R.string.player_no_lyrics),
    onSearchLyrics: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = MaterialTheme.typography.bodyMedium.fontSize * 1.5f,
                lineHeight = MaterialTheme.typography.bodyMedium.lineHeight * 1.5f,
            ),
            color = textSecondary,
            textAlign = TextAlign.Center,
        )
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = onSearchLyrics,
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
            ) {
                Text(
                    text = stringResource(R.string.player_search_lyrics_now),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun LyricsList(
    lines: List<com.deckmusic.app.data.model.LyricLine>,
    progressMs: Long,
    lyricOffsetMs: Long,
    textPrimary: Color,
    textSecondary: Color,
    onAdjustLyricOffset: (Long) -> Unit,
) {
    val currentIndex = remember(lines, progressMs) {
        findCurrentLyricIndex(lines, progressMs)
    }
    val listState = rememberLazyListState()
    val lyricRowHeight = 54.dp
    var autoFollowPaused by remember { mutableStateOf(false) }

    LaunchedEffect(autoFollowPaused) {
        if (autoFollowPaused) {
            delay(4_000L)
            autoFollowPaused = false
        }
    }

    LaunchedEffect(lines, currentIndex, autoFollowPaused) {
        if (lines.isNotEmpty() && !autoFollowPaused) {
            listState.animateScrollToItem(currentIndex)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val centerPadding = ((maxHeight - lyricRowHeight) / 2 - 28.dp).coerceAtLeast(0.dp)

        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { onAdjustLyricOffset(-500L) }) { Text("-500ms") }
                Text(
                    text = "${lyricOffsetMs}ms",
                    style = MaterialTheme.typography.bodySmall,
                    color = textSecondary,
                )
                TextButton(onClick = { onAdjustLyricOffset(500L) }) { Text("+500ms") }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .pointerInput(lines) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.changes.any { it.pressed }) {
                                    autoFollowPaused = true
                                }
                            }
                        }
                    },
                contentPadding = PaddingValues(vertical = centerPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
                userScrollEnabled = true,
            ) {
                itemsIndexed(lines) { index, line ->
                    val active = index == currentIndex
                    val lineColor by animateColorAsState(
                        targetValue = if (active) textPrimary else textSecondary.copy(alpha = 0.42f),
                        animationSpec = MotionSpec.lyricsLineSwitch(),
                        label = "lyricLineColor",
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(lyricRowHeight),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = line.text,
                            style = if (active) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                            color = lineColor,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

private fun findCurrentLyricIndex(
    lines: List<com.deckmusic.app.data.model.LyricLine>,
    progressMs: Long,
): Int = lines.indexOfLast { it.timeMs <= progressMs }.coerceAtLeast(0)

@Composable
private fun AlbumCoverCard(
    albumArtUri: Uri?,
    coverStyle: CoverDisplayStyle,
    deckSize: androidx.compose.ui.unit.Dp,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(deckSize * 1.04f),
        contentAlignment = Alignment.Center,
    ) {
        when (coverStyle) {
            CoverDisplayStyle.VINYL -> VinylCoverArt(
                albumArtUri = albumArtUri,
                modifier = Modifier.size(deckSize),
            )
            CoverDisplayStyle.ROUNDED_RECT -> RoundedRectCoverArt(
                albumArtUri = albumArtUri,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun VinylCoverArt(
    albumArtUri: Uri?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    listOf(
                        Color(0xFF242824),
                        PlayerVinylCarbon,
                    ),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        val vinylNoteSize = 46.4.dp
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = size.minDimension / 2f
            val center = Offset(size.width / 2f, size.height / 2f)
            for (i in 1..18) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.035f),
                    radius = radius * (0.24f + i * 0.039f),
                    center = center,
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
            drawCircle(
                brush = Brush.sweepGradient(
                    listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.15f),
                        Color.Transparent,
                        Color.White.copy(alpha = 0.08f),
                        Color.Transparent,
                    ),
                    center = center,
                ),
                radius = radius,
                center = center,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize(0.70f)
                .clip(CircleShape)
                .background(PlayerCoverPlaceholderBackground),
            contentAlignment = Alignment.Center,
        ) {
            if (albumArtUri != null) {
                SubcomposeAsyncImage(
                    model = albumArtUri,
                    contentDescription = stringResource(R.string.cd_album_art),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    loading = { DefaultAlbumArtIcon(size = vinylNoteSize) },
                    error = { DefaultAlbumArtIcon(size = vinylNoteSize) },
                )
            } else {
                DefaultAlbumArtIcon(size = vinylNoteSize)
            }
        }
    }
}

@Composable
private fun RoundedRectCoverArt(
    albumArtUri: Uri?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(PlayerCoverPlaceholderBackground),
        contentAlignment = Alignment.Center,
    ) {
        if (albumArtUri != null) {
            SubcomposeAsyncImage(
                model = albumArtUri,
                contentDescription = stringResource(R.string.cd_album_art),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                    loading = { DefaultAlbumArtIcon(size = 58.dp) },
                    error = { DefaultAlbumArtIcon(size = 58.dp) },
                )
            } else {
            DefaultAlbumArtIcon(size = 58.dp)
        }
    }
}

@Composable
private fun DefaultAlbumArtIcon(
    size: Dp = 32.dp,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = PlayerCoverPlaceholderIconAlpha),
) {
    Icon(
        imageVector = Icons.Filled.MusicNote,
        contentDescription = stringResource(R.string.cd_album_art),
        tint = tint,
        modifier = Modifier.size(size),
    )
}

private const val PlayerCoverPlaceholderIconAlpha = 0.82f
private val PlayerCoverPlaceholderBackground = Color(0xFFDDE4DC)

@Composable
private fun OscilloscopeDisplay(
    renderStyle: VisualizerRenderStyle,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val accent = colorScheme.primary
    val secondary = colorScheme.secondary
    val lineAlpha = if (isPlaying) 0.92f else 0.34f
    val transition = rememberInfiniteTransition(label = "oscilloscope")
    val animatedPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = MotionDuration.AmbientLoop / 11,
                easing = MotionEasing.Ambient,
            ),
            repeatMode = RepeatMode.Restart,
        ),
        label = "oscilloscopePhase",
    )
    val phase = if (isPlaying) animatedPhase else 0f

    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color.Transparent)
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        val width = size.width
        val height = size.height
        val midY = height / 2f
        val points = 58
        val values = List(points) { i ->
            if (isPlaying) {
                val fast = (sin((i * 1.37f + phase * 5f * PI).toFloat()) + 1f) / 2f
                val slow = (sin((i * 0.31f - phase * 2f * PI).toFloat()) + 1f) / 2f
                (0.12f + fast * 0.64f + slow * 0.28f).coerceIn(0.08f, 0.96f)
            } else {
                val fast = (sin(i * 1.21f) + 1f) / 2f
                val slow = (sin(i * 0.29f) + 1f) / 2f
                (0.10f + fast * 0.58f + slow * 0.22f).coerceIn(0.08f, 0.88f)
            }
        }

        when (renderStyle) {
            VisualizerRenderStyle.GRADIENT_FILL -> {
                val particleColors = listOf(
                    Color(0xFFE0952F),
                    Color(0xFFE1B76E),
                    Color(0xFF5C96D0),
                    Color(0xFF2D7F8B),
                    Color(0xFF6E9B52),
                )
                val columns = 58
                val gap = width / (columns - 1f)
                val dotRadius = (gap * 0.24f).coerceIn(2.2.dp.toPx(), 4.2.dp.toPx())
                val step = dotRadius * 2.35f
                val baseY = height * 0.82f
                for (i in 0 until columns) {
                    val t = i / (columns - 1f)
                    val waveA = (sin((i * 0.48f + phase * 3.4f * PI).toFloat()) + 1f) / 2f
                    val waveB = (sin((i * 1.23f - phase * 4.8f * PI).toFloat()) + 1f) / 2f
                    val burst = (waveA * 0.62f + waveB * 0.38f).coerceIn(0f, 1f)
                    val maxDots = (2 + burst * 8f).toInt()
                    val colorIndex = (t * (particleColors.lastIndex)).toInt().coerceIn(0, particleColors.lastIndex)
                    val color = particleColors[colorIndex]
                    val x = gap * i
                    for (j in 0 until maxDots) {
                        val y = baseY - j * step
                        val fade = (1f - j / 10f).coerceIn(0.28f, 1f)
                        drawCircle(
                            color = color.copy(alpha = fade),
                            radius = dotRadius * (0.78f + fade * 0.22f),
                            center = Offset(x, y),
                        )
                    }
                }
            }
            VisualizerRenderStyle.LINE_CONNECT -> {
                var previous: Offset? = null
                values.forEachIndexed { i, value ->
                    val point = Offset(
                        x = width * i / (points - 1f),
                        y = midY + (0.5f - value) * height * 0.88f,
                    )
                    previous?.let {
                        drawLine(
                            color = accent.copy(alpha = lineAlpha),
                            start = it,
                            end = point,
                            strokeWidth = 2.4.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                    drawCircle(
                        color = secondary.copy(alpha = 0.48f),
                        radius = 2.dp.toPx(),
                        center = point,
                    )
                    previous = point
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TopBar(
    song: Song?,
    isPlaying: Boolean,
    isCoverMode: Boolean,
    tint: Color,
    onCollapse: () -> Unit,
) {
    val title = song?.title ?: stringResource(R.string.player_now_playing)
    val titleMarquee = if (isPlaying && title.length > 18) {
        Modifier.basicMarquee(iterations = Int.MAX_VALUE)
    } else {
        Modifier
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(dimensionResource(R.dimen.player_top_bar_height)),
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
        ) {
            IconButton(
                onClick = onCollapse,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = PlayerBackButtonVisualOffset),
            ) {
                Icon(
                    imageVector = Icons.Filled.ChevronLeft,
                    contentDescription = stringResource(R.string.cd_collapse_player),
                    tint = tint,
                    modifier = Modifier.size(PlayerBackIconSize),
                )
            }
            Crossfade(
                targetState = song?.id,
                animationSpec = MotionSpec.modeSwitch(),
                label = "topBarSongCrossfade",
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 56.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = MaterialTheme.typography.titleLarge.fontSize * 0.8f,
                    ),
                    color = tint,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(titleMarquee),
                    maxLines = 1,
                    overflow = if (isPlaying && title.length > 18) TextOverflow.Clip else TextOverflow.Ellipsis,
                )
            }
            DisplayModeDots(
                isCoverMode = isCoverMode,
                tint = tint,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(48.dp),
            )
        }
        Text(
            text = song?.artist ?: stringResource(R.string.mini_player_idle_subtitle),
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = MaterialTheme.typography.bodyMedium.fontSize * 0.8f,
            ),
            color = tint.copy(alpha = 0.72f),
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 48.dp),
        )
    }
}

@Composable
private fun DisplayModeDots(
    isCoverMode: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        DisplayModeDot(isActive = isCoverMode, tint = tint)
        Spacer(modifier = Modifier.height(6.dp))
        DisplayModeDot(isActive = !isCoverMode, tint = tint)
    }
}

@Composable
private fun DisplayModeDot(
    isActive: Boolean,
    tint: Color,
) {
    Box(
        modifier = Modifier
            .size(if (isActive) 8.dp else 6.dp)
            .clip(CircleShape)
            .background(tint.copy(alpha = if (isActive) 0.92f else 0.28f)),
    )
}

@Composable
private fun VisualizerTabs(
    selected: VisualizerStyle,
    onSelect: (VisualizerStyle) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VisualizerStyle.values().forEach { style ->
            VisualizerTab(
                style = style,
                isSelected = style == selected,
                onClick = { onSelect(style) },
            )
        }
    }
}

@Composable
private fun VisualizerTab(
    style: VisualizerStyle,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val container = if (isSelected) colorScheme.primary else colorScheme.surfaceVariant
    val content = if (isSelected) colorScheme.onPrimary else colorScheme.onSurfaceVariant
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
        ),
    ) {
        Text(
            text = stringResource(style.labelRes()),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@StringRes
private fun VisualizerStyle.labelRes(): Int = when (this) {
    VisualizerStyle.SPECTRUM -> R.string.visualizer_spectrum
    VisualizerStyle.WAVEFORM -> R.string.visualizer_waveform
    VisualizerStyle.APERTURE -> R.string.visualizer_aperture
}

@Composable
private fun TitleAndArtist(
    song: Song?,
    titleColor: Color,
    artistColor: Color,
    alignStart: Boolean = false,
) {
    val title = song?.title ?: stringResource(R.string.mini_player_idle_title)
    val artist = song?.artist ?: stringResource(R.string.mini_player_idle_subtitle)
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (alignStart) Alignment.Start else Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = if (alignStart) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.titleLarge,
            color = titleColor,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = artist,
            style = if (alignStart) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
            color = artistColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// endregion

// region 进度条 / 控制按钮 / 音量

@Composable
private fun ProgressSection(
    progressMs: Long,
    durationMs: Long,
    labelColor: Color,
    enabled: Boolean,
    onSeek: (Long) -> Unit,
) {
    // 用户拖动期间维护本地 slider 值，避免 1s 进度轮询打断；释放时调用 seekTo（Req 8.14）。
    var dragValue by remember { mutableStateOf<Float?>(null) }
    val safeDuration = durationMs.coerceAtLeast(1L)
    val effective = (dragValue ?: progressMs.toFloat()).coerceIn(0f, safeDuration.toFloat())
    val accent = PlayerAccentGreen
    val track = PlayerTextInk.copy(alpha = 0.16f)
    val sectionAlpha = if (enabled) 1f else 0.58f
    val seekToFraction: (Float) -> Unit = { fraction ->
        dragValue = (safeDuration * fraction.coerceIn(0f, 1f))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(sectionAlpha),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .pointerInput(enabled, safeDuration) {
                    if (!enabled) return@pointerInput
                    detectDragGestures(
                        onDragStart = { offset ->
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            seekToFraction(offset.x / width)
                        },
                        onDrag = { change, _ ->
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            seekToFraction(change.position.x / width)
                        },
                        onDragEnd = {
                            dragValue?.let { onSeek(it.toLong()) }
                            dragValue = null
                        },
                        onDragCancel = {
                            dragValue = null
                        },
                    )
                }
        ) {
            val centerY = size.height / 2f
            val progressX = size.width * (effective / safeDuration.toFloat())
            val strokeWidth = 3.dp.toPx()
            drawLine(
                color = track,
                start = Offset(0f, centerY),
                end = Offset(size.width, centerY),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = accent,
                start = Offset(0f, centerY),
                end = Offset(progressX, centerY),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = accent,
                radius = 7.dp.toPx(),
                center = Offset(progressX, centerY),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatMmSs((dragValue?.toLong() ?: progressMs)),
                style = MaterialTheme.typography.labelMedium,
                color = labelColor,
            )
            Text(
                text = formatMmSs(durationMs),
                style = MaterialTheme.typography.labelMedium,
                color = labelColor,
            )
        }
    }
}

@Composable
private fun ControlsRow(
    playMode: PlayMode,
    isPlaying: Boolean,
    tint: Color,
    playbackEnabled: Boolean,
    revealProgress: Float,
    onCyclePlayMode: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onOpenQueue: () -> Unit,
) {
    val controlSize = dimensionResource(R.dimen.player_control_button_size)
    val playSize = dimensionResource(R.dimen.player_play_button_size)
    val playIconSize = dimensionResource(R.dimen.player_play_icon_size)
    val colorScheme = MaterialTheme.colorScheme
    val accent = colorScheme.primary
    val accentOn = colorScheme.onPrimary
    val disabledTint = tint.copy(alpha = 0.34f)
    val playbackTint = if (playbackEnabled) tint else disabledTint
    val playIconScale by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0.88f,
        animationSpec = MotionSpec.playPauseFeedback(),
        label = "playPauseMorphScale",
    )
    val modePulse = remember { Animatable(1f) }
    LaunchedEffect(playMode) {
        if (playMode == PlayMode.SHUFFLE) {
            modePulse.snapTo(1f)
            modePulse.animateTo(1.16f, animationSpec = MotionSpec.playPauseFeedback())
            modePulse.animateTo(1f, animationSpec = MotionSpec.playPauseFeedback())
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // 1) 播放模式（Req 8.19）
        PlayerControlReveal(
            progress = revealProgress,
            start = 0.22f,
            end = 0.56f,
            modifier = Modifier.size(controlSize),
        ) {
            IconButton(
                onClick = onCyclePlayMode,
                enabled = playbackEnabled,
                modifier = Modifier
                    .size(controlSize)
                    .graphicsLayer {
                        scaleX = modePulse.value
                        scaleY = modePulse.value
                    },
            ) {
                Icon(
                    imageVector = playMode.icon(),
                    contentDescription = stringResource(playMode.labelRes()),
                    tint = playbackTint,
                )
            }
        }
        // 2) 上一曲（Req 8.17）
        PlayerControlReveal(
            progress = revealProgress,
            start = 0.27f,
            end = 0.57f,
            modifier = Modifier.size(controlSize),
        ) {
            IconButton(
                onClick = onPrevious,
                enabled = playbackEnabled,
                modifier = Modifier.size(controlSize),
            ) {
                Icon(
                    imageVector = Icons.Filled.FastRewind,
                    contentDescription = stringResource(R.string.cd_previous),
                    tint = playbackTint,
                )
            }
        }
        // 3) 播放/暂停（琥珀色圆形大按钮，Req 8.15, 8.16）
        PlayerControlReveal(
            progress = revealProgress,
            start = 0.32f,
            end = 0.60f,
            modifier = Modifier.size(playSize),
        ) {
            Box(
                modifier = Modifier
                    .size(playSize)
                    .clip(CircleShape)
                    .background(if (playbackEnabled) accent else colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                IconButton(
                    onClick = onTogglePlayPause,
                    enabled = playbackEnabled,
                    modifier = Modifier.size(playSize),
                ) {
                    Crossfade(
                        targetState = isPlaying,
                        animationSpec = MotionSpec.playPauseFeedback(),
                        label = "playPauseIconMorph",
                    ) { playing ->
                        Icon(
                            imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = stringResource(
                                if (playing) R.string.cd_pause else R.string.cd_play
                            ),
                            tint = if (playbackEnabled) accentOn else colorScheme.onSurfaceVariant.copy(alpha = 0.46f),
                            modifier = Modifier
                                .size(playIconSize)
                                .graphicsLayer {
                                    scaleX = playIconScale
                                    scaleY = playIconScale
                                },
                        )
                    }
                }
            }
        }
        // 4) 下一曲（Req 8.18）
        PlayerControlReveal(
            progress = revealProgress,
            start = 0.37f,
            end = 0.60f,
            modifier = Modifier.size(controlSize),
        ) {
            IconButton(
                onClick = onNext,
                enabled = playbackEnabled,
                modifier = Modifier.size(controlSize),
            ) {
                Icon(
                    imageVector = Icons.Filled.FastForward,
                    contentDescription = stringResource(R.string.cd_next),
                    tint = playbackTint,
                )
            }
        }
        // 5) 歌曲列表
        PlayerControlReveal(
            progress = revealProgress,
            start = 0.42f,
            end = 0.60f,
            modifier = Modifier.size(controlSize),
        ) {
            IconButton(onClick = onOpenQueue, modifier = Modifier.size(controlSize)) {
                Icon(
                    imageVector = Icons.Filled.QueueMusic,
                    contentDescription = stringResource(R.string.player_queue_title),
                    tint = tint,
                )
            }
        }
    }
}

private fun PlayMode.icon(): ImageVector = when (this) {
    PlayMode.LOOP -> Icons.Filled.Repeat
    PlayMode.SINGLE -> Icons.Filled.RepeatOne
    PlayMode.SHUFFLE -> Icons.Filled.Shuffle
}

@StringRes
private fun PlayMode.labelRes(): Int = when (this) {
    PlayMode.LOOP -> R.string.play_mode_loop
    PlayMode.SINGLE -> R.string.play_mode_single
    PlayMode.SHUFFLE -> R.string.play_mode_shuffle
}

@Composable
private fun UtilityActionsRow(
    tint: Color,
    onOpenSleepTimer: () -> Unit,
    onOpenStyleSheet: () -> Unit,
) {
    val actionSize = dimensionResource(R.dimen.player_control_button_size)
    Row(
        horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onOpenSleepTimer, modifier = Modifier.size(actionSize)) {
            Icon(
                imageVector = Icons.Outlined.Bedtime,
                contentDescription = stringResource(R.string.sleep_timer_title),
                tint = tint,
            )
        }
        IconButton(onClick = onOpenStyleSheet, modifier = Modifier.size(actionSize)) {
            Icon(
                imageVector = Icons.Filled.WbSunny,
                contentDescription = stringResource(R.string.player_add_lyrics_title),
                tint = tint,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddLyricsSheet(
    onPasteLyrics: () -> Unit,
    onImportLyricsFile: () -> Unit,
    onDismiss: () -> Unit,
) {
    val titleStyle = MaterialTheme.typography.headlineSmall
    val sheetBackground = PlayerBackgroundSage
    val sheetText = PlayerTextInk
    val sheetSecondary = PlayerTextInk.copy(alpha = 0.62f)
    val actionBackground = Color.White.copy(alpha = 0.72f)
    val firstIconBackground = PlayerPanelMint.copy(alpha = 0.62f)
    val secondIconBackground = PlayerTextInk.copy(alpha = 0.10f)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = sheetBackground,
        contentColor = sheetText,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 14.dp, bottom = 10.dp)
                    .size(width = 34.dp, height = 4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(sheetSecondary.copy(alpha = 0.38f)),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.player_add_title),
                style = titleStyle.copy(fontSize = titleStyle.fontSize * 0.9f),
                color = sheetText,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 2.dp, bottom = 10.dp),
            )
            AddLyricsActionRow(
                icon = Icons.Filled.ContentPaste,
                title = stringResource(R.string.player_paste_lyrics),
                subtitle = stringResource(R.string.player_paste_lyrics_subtitle),
                cardColor = actionBackground,
                iconBackgroundColor = firstIconBackground,
                textColor = sheetText,
                subtitleColor = sheetSecondary,
                iconColor = PlayerAccentGreen,
                onClick = onPasteLyrics,
            )
            AddLyricsActionRow(
                icon = Icons.Filled.FileUpload,
                title = stringResource(R.string.player_import_lyrics_file),
                subtitle = stringResource(R.string.player_import_lyrics_file_subtitle),
                cardColor = actionBackground,
                iconBackgroundColor = secondIconBackground,
                textColor = sheetText,
                subtitleColor = sheetSecondary,
                iconColor = PlayerAccentGreen,
                onClick = onImportLyricsFile,
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun AddLyricsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    cardColor: Color,
    iconBackgroundColor: Color,
    textColor: Color,
    subtitleColor: Color,
    iconColor: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(78.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(cardColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconBackgroundColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(24.dp),
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 14.dp, end = 12.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = textColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = subtitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = subtitleColor.copy(alpha = 0.62f),
            modifier = Modifier.size(26.dp),
        )
    }
}

@Composable
private fun PasteLyricsScreen(
    lyrics: String,
    onLyricsChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val canSave = lyrics.isNotBlank()
    val parsedLineCount = remember(lyrics) {
        if (lyrics.isBlank()) 0 else LyricsParser.parseLyrics(lyrics).size
    }
    val topBackgroundColor = PlayerPanelMint
    val bottomBackgroundColor = PlayerBackgroundSage
    val contentColor = PlayerTextInk
    val secondaryColor = PlayerTextInk.copy(alpha = 0.62f)
    val saveContainer = if (canSave) PlayerAccentGreen else PlayerPanelMint.copy(alpha = 0.42f)
    val saveContent = if (canSave) Color.White else secondaryColor
    val context = LocalContext.current
    val view = LocalView.current
    DisposableEffect(context, view, topBackgroundColor, bottomBackgroundColor) {
        val window = context.findActivity()?.window
        if (window != null) {
            window.statusBarColor = topBackgroundColor.toArgb()
            window.navigationBarColor = bottomBackgroundColor.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = true
                isAppearanceLightNavigationBars = true
            }
        }
        onDispose {
            if (window != null) {
                window.statusBarColor = TRANSPARENT
                window.navigationBarColor = TRANSPARENT
            }
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        topBackgroundColor,
                        bottomBackgroundColor,
                    ),
                ),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.offset(x = PasteLyricsBackButtonVisualOffset),
                ) {
                    Icon(
                        imageVector = Icons.Filled.ChevronLeft,
                        contentDescription = stringResource(R.string.action_cancel),
                        tint = contentColor,
                        modifier = Modifier.size(PlayerBackIconSize),
                    )
                }
                Text(
                    text = stringResource(R.string.player_add_lyrics_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = contentColor,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .weight(1f),
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Surface(
                    modifier = Modifier
                        .size(width = 74.dp, height = 44.dp)
                        .alpha(if (canSave) 1f else 0.48f)
                        .clip(RoundedCornerShape(22.dp))
                        .clickable(enabled = canSave, onClick = onSave),
                    color = saveContainer,
                    contentColor = saveContent,
                    shape = RoundedCornerShape(22.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = stringResource(R.string.action_save),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
            BasicTextField(
                value = lyrics,
                onValueChange = onLyricsChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(top = 34.dp),
                textStyle = MaterialTheme.typography.titleMedium.copy(
                    color = contentColor,
                ),
                cursorBrush = SolidColor(PlayerAccentGreen),
            )
            Text(
                text = "将保存 $parsedLineCount 行歌词",
                style = MaterialTheme.typography.bodySmall,
                color = secondaryColor,
                modifier = Modifier.padding(vertical = 10.dp),
            )
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
