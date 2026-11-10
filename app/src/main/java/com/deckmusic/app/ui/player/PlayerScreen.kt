package com.deckmusic.app.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.BitmapFactory
import android.graphics.Color.TRANSPARENT
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.KeyboardArrowDown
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch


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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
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

    BackHandler(enabled = state.isFullPlayerExpanded) {
        android.util.Log.d("Navigation", "[Navigation] PlayerScreen BACK_REQUEST: collapseFullPlayer -> previous")
        viewModel.collapseFullPlayer()
    }

    if (state.isFullPlayerExpanded) {
        PlayerScreenContent(
            state = state,
            onCollapse = {
                android.util.Log.d("Navigation", "[Navigation] PlayerScreen onCollapse button clicked: collapseFullPlayer -> previous")
                viewModel.collapseFullPlayer()
            },
            onSeek = viewModel::seekTo,
            onCyclePlayMode = viewModel::cyclePlayMode,
            onPrevious = viewModel::previous,
            onTogglePlayPause = viewModel::togglePlayPause,
            onNext = viewModel::next,
            onSearchLyrics = viewModel::searchLyricsNow,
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
    var showSpeakerSheet by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var coverStyle by remember { mutableStateOf(CoverDisplayStyle.VINYL) }
    var displayMode by remember { mutableStateOf(PlayerDisplayMode.COVER) }
    val displayModeInteractionSource = remember { MutableInteractionSource() }

    val isInnerSheetOpen = showQueueSheet || showSpeakerSheet || showSleepDialog
    BackHandler(enabled = isInnerSheetOpen) {
        android.util.Log.d(
            "Navigation",
            "[Navigation] PlayerScreenContent BACK_REQUEST queue=$showQueueSheet speaker=$showSpeakerSheet sleep=$showSleepDialog"
        )
        when {
            showSleepDialog -> {
                android.util.Log.d("Navigation", "[Navigation] POP: sleepDialog -> player")
                showSleepDialog = false
            }
            showQueueSheet -> {
                android.util.Log.d("Navigation", "[Navigation] POP: queueSheet -> player")
                showQueueSheet = false
            }
            showSpeakerSheet -> {
                android.util.Log.d("Navigation", "[Navigation] POP: speakerSheet -> player")
                showSpeakerSheet = false
            }
        }
    }

    val playerTheme = rememberPlayerDynamicTheme(albumArtUri = state.currentSong?.albumArtUri)

    val colorScheme = MaterialTheme.colorScheme
    val playerColorScheme = colorScheme.copy(
        primary = playerTheme.accent,
        onPrimary = playerTheme.onAccent,
        secondary = playerTheme.accent,
        onSecondary = playerTheme.onAccent,
        background = playerTheme.backgroundBottom,
        onBackground = playerTheme.textPrimary,
        surface = playerTheme.surface,
        onSurface = playerTheme.textPrimary,
        surfaceVariant = playerTheme.surface,
        onSurfaceVariant = playerTheme.textSecondary,
    )
    val bgTop = playerTheme.backgroundTop
    val bgBottom = playerTheme.backgroundBottom
    val textPrimary = playerTheme.textPrimary
    val textSecondary = playerTheme.textSecondary
    val edgePadding = dimensionResource(R.dimen.player_edge_padding)
    val maxTurntableSize = dimensionResource(R.dimen.turntable_size)
    val useDarkPlayerStatusBarIcons = bgTop.luminance() > 0.5f
    val useDarkPlayerNavigationBarIcons = bgBottom.luminance() > 0.5f
    val restoreDarkSystemBarIcons = colorScheme.background.luminance() > 0.5f
    val hasCurrentSong = state.currentSong != null

    val context = LocalContext.current
    val activity = context.findActivity() ?: (context as? Activity)
    val view = LocalView.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    LaunchedEffect(state.playbackErrorMessage) {
        state.playbackErrorMessage?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            onConsumePlaybackError()
        }
    }
    DisposableEffect(
        context,
        view,
        useDarkPlayerStatusBarIcons,
        useDarkPlayerNavigationBarIcons,
        restoreDarkSystemBarIcons,
    ) {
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
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}, // 消费全局背景空白点击，杜绝事件穿透到底层界面（例如搜索输入框）
            ),
    ) {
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
            modifier = Modifier.fillMaxSize(),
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
                                        ambientGlow = playerTheme.ambientGlow,
                                    )
                                    PlayerDisplayMode.LYRICS -> LyricsDisplay(
                                            textPrimary = textPrimary,
                                            textSecondary = textSecondary,
                                            lyricsState = state.lyrics,
                                            progressMs = state.progressMs,
                                            lyricOffsetMs = state.lyricOffsetMs,
                                            isPlaying = state.isPlaying,
                                            onSeek = onSeek,
                                            onSearchLyrics = onSearchLyrics,
                                            onAdjustLyricOffset = onAdjustLyricOffset,
                                            onSwitchToCover = { displayMode = PlayerDisplayMode.COVER },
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
                                accentColor = playerTheme.progressActive,
                                trackColor = playerTheme.progressTrack,
                                enabled = hasCurrentSong,
                                onSeek = onSeek,
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            ControlsRow(
                                playMode = state.playMode,
                                isPlaying = state.isPlaying,
                                tint = playerTheme.controlTint,
                                playButtonContainer = playerTheme.playButtonContainer,
                                playButtonIcon = playerTheme.playButtonIcon,
                                playbackEnabled = hasCurrentSong,
                                revealProgress = progress,
                                onCyclePlayMode = onCyclePlayMode,
                                onPrevious = onPrevious,
                                onTogglePlayPause = onTogglePlayPause,
                                onNext = onNext,
                                onOpenQueue = { showQueueSheet = true },
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            PlayerProgressReveal(
                                progress = progress,
                                start = 0.62f,
                                end = 0.88f,
                                slideDistance = 6.dp,
                            ) {
                                UtilityActionsRow(
                                    tint = playerTheme.controlTint,
                                    activeTint = playerTheme.accent,
                                    isSpeakerActive = showSpeakerSheet,
                                    onOpenSpeaker = { showSpeakerSheet = true },
                                    isSleepTimerActive = state.isSleepTimerActive,
                                    onOpenSleepTimer = { showSleepDialog = true },
                                    isLyricsMode = displayMode == PlayerDisplayMode.LYRICS,
                                    onToggleLyrics = {
                                        displayMode = if (displayMode == PlayerDisplayMode.LYRICS) {
                                            PlayerDisplayMode.COVER
                                        } else {
                                            PlayerDisplayMode.LYRICS
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    }

    SleepTimerDialog(
        visible = showSleepDialog,
        isActive = state.isSleepTimerActive,
        onSelectMinutes = { minutes ->
            onStartSleepTimer(minutes)
            showSleepDialog = false
        },
        onCancelTimer = {
            onStartSleepTimer(0)
            showSleepDialog = false
        },
        onDismiss = { showSleepDialog = false },
        accentColor = playerTheme.accent,
        surfaceColor = playerTheme.surface,
        textColor = playerTheme.textPrimary,
        textSecondary = playerTheme.textSecondary,
    )
    QueueSheet(
        visible = showQueueSheet,
        queue = state.queue,
        librarySongs = librarySongs,
        currentSong = state.currentSong,
        sourceStatuses = state.sourceStatuses,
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
        theme = playerTheme,
    )
    SpeakerSheet(
        visible = showSpeakerSheet,
        onDismiss = { showSpeakerSheet = false },
        accentColor = playerTheme.accent,
        surfaceColor = playerTheme.surface,
        textColor = playerTheme.textPrimary,
        textSecondary = playerTheme.textSecondary,
    )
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
    ambientGlow: Color,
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
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(turntableSize * 1.15f)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                ambientGlow,
                                ambientGlow.copy(alpha = 0.08f),
                                Color.Transparent,
                            ),
                        ),
                        shape = CircleShape,
                    ),
            )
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
    isPlaying: Boolean,
    onSeek: (Long) -> Unit,
    onSearchLyrics: () -> Unit,
    onAdjustLyricOffset: (Long) -> Unit,
    onSwitchToCover: () -> Unit,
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
                lyrics = lyricsState.lyrics,
                progressMs = progressMs + lyricOffsetMs,
                isPlaying = isPlaying,
                textPrimary = textPrimary,
                textSecondary = textSecondary,
                onSeek = onSeek,
                onSwitchToCover = onSwitchToCover,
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
        modifier = Modifier.fillMaxSize(),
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LyricsList(
    lyrics: com.deckmusic.app.data.model.Lyrics,
    progressMs: Long,
    isPlaying: Boolean,
    textPrimary: Color,
    textSecondary: Color,
    onSeek: (Long) -> Unit,
    onSwitchToCover: () -> Unit,
) {
    val alignedLines = remember(lyrics) { lyrics.getAlignedLines() }
    val haptics = LocalHapticFeedback.current

    // 局部平滑插值时钟，与主播放器全局刷新解耦
    var smoothPositionMs by remember { mutableLongStateOf(progressMs) }
    LaunchedEffect(progressMs, isPlaying) {
        smoothPositionMs = progressMs
        if (!isPlaying) return@LaunchedEffect
        val anchorTime = android.os.SystemClock.elapsedRealtime()
        val anchorPos = progressMs
        while (isActive && isPlaying) {
            smoothPositionMs = anchorPos + (android.os.SystemClock.elapsedRealtime() - anchorTime)
            delay(25L)
        }
    }

    // 仅在行索引变动时触发 derivedState 更新
    val currentIndex by remember(alignedLines) {
        derivedStateOf {
            com.deckmusic.app.data.lyrics.sync.LyricsSyncEngine.findCurrentAlignedLineIndex(alignedLines, smoothPositionMs)
        }
    }

    val listState = rememberLazyListState()
    val isDragged by listState.interactionSource.collectIsDraggedAsState()
    var isUserInteracting by remember { mutableStateOf(false) }

    // 监听用户真实手势拖拽，松开后延时 2.5 秒自动恢复跟随
    LaunchedEffect(isDragged) {
        if (isDragged) {
            isUserInteracting = true
        } else if (isUserInteracting) {
            delay(2500L)
            isUserInteracting = false
        }
    }

    // 自动跟随滚动（无用户拖拽时，每当歌词索引推进平滑滚至当前行）
    LaunchedEffect(currentIndex, isUserInteracting) {
        if (alignedLines.isNotEmpty() && !isUserInteracting && currentIndex in alignedLines.indices) {
            listState.animateScrollToItem(currentIndex)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onSwitchToCover,
            ),
    ) {
        val centerPadding = ((maxHeight - 72.dp) / 2).coerceAtLeast(0.dp)

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = centerPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            userScrollEnabled = true,
        ) {
            itemsIndexed(
                items = alignedLines,
                key = { index, line -> "${line.startTimeMs}_$index" },
            ) { index, line ->
                val active = index == currentIndex
                val isWordLine = active && line.hasWords

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                if (isUserInteracting) {
                                    // 用户滑动翻阅歌词时：点击该行立即定位跳转播放
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onSeek(line.startTimeMs)
                                    isUserInteracting = false
                                } else {
                                    // 处于正常跟随播放状态时：点击中间直接平滑切回封面
                                    onSwitchToCover()
                                }
                            },
                            onLongClick = {
                                // 任何状态下长按歌词行：均可精准跳转起播
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSeek(line.startTimeMs)
                                isUserInteracting = false
                            },
                        )
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (isWordLine) {
                        WordTimingLyricLine(
                            line = line,
                            positionMs = smoothPositionMs,
                            activeColor = textPrimary,
                            inactiveColor = textSecondary.copy(alpha = 0.42f),
                        )
                    } else {
                        val lineColor by animateColorAsState(
                            targetValue = if (active) textPrimary else textSecondary.copy(alpha = 0.42f),
                            animationSpec = MotionSpec.lyricsLineSwitch(),
                            label = "lyricLineColor",
                        )
                        Text(
                            text = line.mainText,
                            style = if (active) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            color = lineColor,
                            textAlign = TextAlign.Center,
                        )
                    }

                    // 翻译歌词（若有）
                    if (!line.translation.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = line.translation,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (active) textPrimary.copy(alpha = 0.78f) else textSecondary.copy(alpha = 0.35f),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordTimingLyricLine(
    line: com.deckmusic.app.data.model.AlignedLyricLine,
    positionMs: Long,
    activeColor: Color,
    inactiveColor: Color,
) {
    FlowRow(
        horizontalArrangement = Arrangement.Center,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxWidth(),
    ) {
        line.words.forEach { word ->
            WordItem(
                word = word,
                positionMs = positionMs,
                activeColor = activeColor,
                inactiveColor = inactiveColor,
            )
        }
    }
}

@Composable
private fun WordItem(
    word: com.deckmusic.app.data.model.LyricWord,
    positionMs: Long,
    activeColor: Color,
    inactiveColor: Color,
) {
    val progress = when {
        positionMs >= word.endTimeMs -> 1f
        positionMs < word.startTimeMs -> 0f
        else -> ((positionMs - word.startTimeMs).toFloat() / word.durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
    }

    Box(contentAlignment = Alignment.CenterStart) {
        // 底层：未唱到的暗色基准文本
        Text(
            text = word.text,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = inactiveColor,
        )
        // 顶层：基于进度 Canvas 裁剪高亮填充
        if (progress > 0f) {
            Text(
                text = word.text,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = activeColor,
                modifier = Modifier.drawWithContent {
                    clipRect(right = size.width * progress) {
                        this@drawWithContent.drawContent()
                    }
                },
            )
        }
    }
}

private fun findCurrentLyricIndex(
    lines: List<com.deckmusic.app.data.model.LyricLine>,
    progressMs: Long,
): Int = com.deckmusic.app.data.lyrics.sync.LyricsSyncEngine.findCurrentLineIndex(lines, progressMs)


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
            .height(dimensionResource(R.dimen.player_top_bar_height))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}, // 消费顶栏非交互空白区域点击，防止穿透
            ),
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(width = 56.dp, height = 48.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onCollapse,
                    ),
                contentAlignment = Alignment.CenterStart,
            ) {
                Icon(
                    imageVector = Icons.Filled.ChevronLeft,
                    contentDescription = stringResource(R.string.cd_collapse_player),
                    tint = tint,
                    modifier = Modifier
                        .size(PlayerBackIconSize)
                        .offset(x = (-4).dp),
                )
            }
            Crossfade(
                targetState = title,
                animationSpec = MotionSpec.modeSwitch(),
                label = "topBarSongCrossfade",
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 48.dp),
            ) { displayedTitle ->
                Text(
                    text = displayedTitle,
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
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(width = 48.dp, height = 48.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                DisplayModeDots(
                    isCoverMode = isCoverMode,
                    tint = tint,
                )
            }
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
        horizontalAlignment = Alignment.End,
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
    accentColor: Color,
    trackColor: Color,
    enabled: Boolean,
    onSeek: (Long) -> Unit,
) {
    // 用户拖动期间维护本地 slider 值，避免 1s 进度轮询打断；释放时调用 seekTo（Req 8.14）。
    var dragValue by remember { mutableStateOf<Float?>(null) }
    val safeDuration = durationMs.coerceAtLeast(1L)
    val effective = (dragValue ?: progressMs.toFloat()).coerceIn(0f, safeDuration.toFloat())
    val accent = accentColor
    val track = trackColor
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
                    val thumbRadiusPx = 7.dp.toPx()
                    val minX = thumbRadiusPx
                    val maxX = (size.width - thumbRadiusPx).coerceAtLeast(minX + 1f)
                    val calculateFraction: (Float) -> Float = { x ->
                        ((x - minX) / (maxX - minX)).coerceIn(0f, 1f)
                    }
                    detectDragGestures(
                        onDragStart = { offset ->
                            dragValue = (safeDuration * calculateFraction(offset.x))
                        },
                        onDrag = { change, _ ->
                            dragValue = (safeDuration * calculateFraction(change.position.x))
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
            val thumbRadius = 7.dp.toPx()
            val startX = thumbRadius
            val endX = (size.width - thumbRadius).coerceAtLeast(startX + 1f)
            val trackWidth = endX - startX
            val fraction = (effective / safeDuration.toFloat()).coerceIn(0f, 1f)
            val progressX = startX + fraction * trackWidth
            val strokeWidth = 3.dp.toPx()
            drawLine(
                color = track,
                start = Offset(startX, centerY),
                end = Offset(endX, centerY),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round,
            )
            if (progressX > startX) {
                drawLine(
                    color = accent,
                    start = Offset(startX, centerY),
                    end = Offset(progressX, centerY),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round,
                )
            }
            drawCircle(
                color = accent,
                radius = thumbRadius,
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
    playButtonContainer: Color,
    playButtonIcon: Color,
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
        // 3) 播放/暂停（高对比度圆形大按钮，Req 8.15, 8.16）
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
                    .background(if (playbackEnabled) playButtonContainer else colorScheme.surfaceVariant),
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
                            tint = if (playbackEnabled) playButtonIcon else colorScheme.onSurfaceVariant.copy(alpha = 0.46f),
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
    activeTint: Color,
    isSpeakerActive: Boolean,
    onOpenSpeaker: () -> Unit,
    isSleepTimerActive: Boolean,
    onOpenSleepTimer: () -> Unit,
    isLyricsMode: Boolean,
    onToggleLyrics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val actionSize = 48.dp
    val iconSize = 25.dp
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 1. 扬声器 (左侧)
        IconButton(
            onClick = onOpenSpeaker,
            modifier = Modifier.size(actionSize),
        ) {
            Icon(
                painter = painterResource(
                    if (isSpeakerActive) R.drawable.ic_speaker_filled else R.drawable.ic_speaker_outline
                ),
                contentDescription = "扬声器与音量",
                tint = if (isSpeakerActive) activeTint else tint.copy(alpha = 0.85f),
                modifier = Modifier.size(iconSize),
            )
        }

        // 2. 定时关闭 (中间，现代秒表 Timer)
        IconButton(
            onClick = onOpenSleepTimer,
            modifier = Modifier.size(actionSize),
        ) {
            Icon(
                painter = painterResource(
                    if (isSleepTimerActive) R.drawable.ic_timer_filled else R.drawable.ic_timer_outline
                ),
                contentDescription = stringResource(R.string.sleep_timer_title),
                tint = if (isSleepTimerActive) activeTint else tint.copy(alpha = 0.85f),
                modifier = Modifier.size(iconSize),
            )
        }

        // 3. 歌词 (右侧，点击切换封面/歌词)
        IconButton(
            onClick = onToggleLyrics,
            modifier = Modifier.size(actionSize),
        ) {
            Icon(
                painter = painterResource(
                    if (isLyricsMode) R.drawable.ic_lyrics_filled else R.drawable.ic_lyrics_outline
                ),
                contentDescription = "歌词切换",
                tint = if (isLyricsMode) activeTint else tint.copy(alpha = 0.85f),
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
