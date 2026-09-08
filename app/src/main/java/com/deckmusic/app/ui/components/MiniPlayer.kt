package com.deckmusic.app.ui.components

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.palette.graphics.Palette
import coil.compose.SubcomposeAsyncImage
import com.deckmusic.app.R
import com.deckmusic.app.ui.player.PlayerUiState
import com.deckmusic.app.ui.theme.MotionSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 迷你播放器。悬浮在底部导航之上，覆盖在主内容屏之上（Req 7.1）。
 *
 * 外观：圆角矩形卡片（24dp 圆角），左右 12dp 外边距，与底部导航之间留 8dp 间距，
 * 视觉上呈现为悬浮卡片而非贴边的条带。
 *
 * 交互区域划分：
 * - **左 + 中区域**（封面 + 歌名 + 艺术家）：整块作为单一 [Modifier.clickable] 区域，
 *   点击触发 [onExpand] 展开 PlayerScreen 详情抽屉（Req 7.6）。这块区域语义上代表
 *   "当前歌曲"，符合用户"点歌曲打开详情"的直觉。
 * - **右区域**（播放/暂停 + 下一曲按钮）：独立 [IconButton]，每个 48dp 触控热区，
 *   只触发各自动作（[onPlayPauseToggle] / [onNext]），不参与展开。
 *
 * 可见性：由 [PlayerUiState.isFullPlayerExpanded] 取反控制（Req 7.9，Property 9 互斥）。
 *
 * 验证：Requirements 7.1, 7.2, 7.3, 7.6, 7.7, 7.8, 7.9
 */
@Composable
fun MiniPlayer(
    state: PlayerUiState,
    onExpand: () -> Unit,
    onOpenQueue: () -> Unit,
    onSeek: (Long) -> Unit,
    onPlayPauseToggle: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = !state.isFullPlayerExpanded,
        enter = slideInVertically(
            initialOffsetY = { it / 3 },
            animationSpec = MotionSpec.pageEnter(),
        ) + fadeIn(
            animationSpec = MotionSpec.scrimEnter(),
        ) + scaleIn(
            initialScale = 0.96f,
            animationSpec = MotionSpec.pageEnter(),
        ),
        exit = slideOutVertically(
            targetOffsetY = { it / 10 },
            animationSpec = MotionSpec.pageExit(),
        ) + fadeOut(
            animationSpec = MotionSpec.pageExit(),
        ) + scaleOut(
            targetScale = 0.98f,
            animationSpec = MotionSpec.pageExit(),
        ),
        modifier = modifier,
    ) {
        MiniPlayerContent(
            state = state,
            onExpand = onExpand,
            onOpenQueue = onOpenQueue,
            onSeek = onSeek,
            onPlayPauseToggle = onPlayPauseToggle,
            onNext = onNext,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MiniPlayerContent(
    state: PlayerUiState,
    onExpand: () -> Unit,
    onOpenQueue: () -> Unit,
    onSeek: (Long) -> Unit,
    onPlayPauseToggle: () -> Unit,
    onNext: () -> Unit,
) {
    val height = dimensionResource(id = R.dimen.bottom_player_height)
    val colorScheme = MaterialTheme.colorScheme
    val albumArtUri = state.currentSong?.albumArtUri
    val coverColor = rememberCoverAccentColor(
        albumArtUri = albumArtUri,
        fallback = colorScheme.primary,
    )
    val isSystemDark = colorScheme.background.luminance() <= 0.5f
    val isCoverBright = coverColor.luminance() > 0.5f
    val baseSurface = if (isSystemDark) colorScheme.surfaceContainerHigh else colorScheme.surfaceVariant
    val coverAlpha = if (isSystemDark) {
        if (isCoverBright) 0.14f else 0.24f
    } else {
        0.26f
    }
    val containerColor = coverColor
        .copy(alpha = coverAlpha)
        .compositeOver(baseSurface)
    val progressTrackColor = coverColor
        .copy(alpha = 0.42f)
        .compositeOver(containerColor)
    val progressColor = colorScheme.onSurface
    val progressFraction = remember(state.progressMs, state.durationMs) {
        if (state.durationMs > 0L) {
            (state.progressMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
    }
    Surface(
        tonalElevation = 3.dp,
        shadowElevation = 8.dp,
        color = containerColor,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .height(height),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 8.dp, end = 4.dp, bottom = 4.dp),
            ) {
                // ===== 绿色区域：封面 + 歌名 + 艺术家，整块点击展开详情（无涟漪反馈） =====
                val interactionSource = remember { MutableInteractionSource() }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .combinedClickable(
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Button,
                            onClick = onExpand,
                            onLongClick = onOpenQueue,
                        )
                        .padding(vertical = 6.dp),
                ) {
                    val thumbnailSize = dimensionResource(id = R.dimen.compact_album_art_size)
                    MiniPlayerThumbnail(
                        albumArtUri = albumArtUri,
                        size = thumbnailSize,
                    )

                    val song = state.currentSong
                    val title = song?.title
                        ?: stringResource(R.string.mini_player_idle_title)
                    val subtitle = song?.artist
                        ?: stringResource(R.string.mini_player_idle_subtitle)

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // ===== 红色区域：播放/暂停 + 下一曲按钮，独立点击不参与展开 =====
                // IconButton 默认 48dp 触控区，按钮视觉本身可以更小但热区保持 48dp
                // （满足 Material 触摸目标 ≥ 48dp 的无障碍要求）。
                IconButton(onClick = onPlayPauseToggle) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Filled.Pause
                        else Icons.Filled.PlayArrow,
                        contentDescription = stringResource(
                            if (state.isPlaying) R.string.cd_pause
                            else R.string.cd_play
                        ),
                        tint = colorScheme.onSurface,
                        modifier = Modifier.size(32.dp),
                    )
                }
                IconButton(onClick = onNext) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = stringResource(R.string.cd_next),
                        tint = colorScheme.onSurface,
                    )
                }
            }

            MiniPlayerProgressBar(
                progressMs = state.progressMs,
                durationMs = state.durationMs,
                progress = progressFraction,
                trackColor = progressTrackColor,
                progressColor = progressColor,
                onSeek = onSeek,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 12.dp),
            )
        }
    }
}

@Composable
private fun MiniPlayerProgressBar(
    progressMs: Long,
    durationMs: Long,
    progress: Float,
    trackColor: Color,
    progressColor: Color,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val safeDuration = durationMs.coerceAtLeast(1L)
    val effectiveProgress = dragFraction ?: progress.coerceIn(0f, 1f)
    val updateFromX: (Float, Float) -> Unit = { x, width ->
        dragFraction = (x / width.coerceAtLeast(1f)).coerceIn(0f, 1f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(14.dp)
            .pointerInput(durationMs, progressMs) {
                if (durationMs <= 0L) return@pointerInput
                detectDragGestures(
                    onDragStart = { offset -> updateFromX(offset.x, size.width.toFloat()) },
                    onDrag = { change, _ -> updateFromX(change.position.x, size.width.toFloat()) },
                    onDragEnd = {
                        dragFraction?.let { onSeek((safeDuration * it).toLong()) }
                        dragFraction = null
                    },
                    onDragCancel = { dragFraction = null },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(50))
                .background(trackColor),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(effectiveProgress)
                    .fillMaxHeight()
                    .background(progressColor),
            )
        }
    }
}

@Composable
internal fun rememberMiniPlayerContainerColor(
    albumArtUri: Uri?,
    fallback: Color = MaterialTheme.colorScheme.primary,
): Color {
    val colorScheme = MaterialTheme.colorScheme
    val coverColor = rememberCoverAccentColor(
        albumArtUri = albumArtUri,
        fallback = fallback,
    )
    return remember(coverColor, colorScheme.surfaceVariant) {
        coverColor
            .copy(alpha = 0.26f)
            .compositeOver(colorScheme.surfaceVariant)
    }
}

@Composable
internal fun rememberCoverAccentColor(
    albumArtUri: Uri?,
    fallback: Color,
): Color {
    val context = LocalContext.current
    var color by remember(albumArtUri, fallback) { mutableStateOf(fallback) }

    LaunchedEffect(albumArtUri, fallback) {
        color = if (albumArtUri == null) {
            fallback
        } else {
            extractCoverAccentColor(context, albumArtUri) ?: fallback
        }
    }

    return color
}

private suspend fun extractCoverAccentColor(
    context: android.content.Context,
    albumArtUri: Uri,
): Color? = withContext(Dispatchers.IO) {
    try {
        val bitmap = when (albumArtUri.scheme?.lowercase()) {
            "http", "https" -> {
                val conn = (java.net.URL(albumArtUri.toString()).openConnection() as java.net.HttpURLConnection).apply {
                    connectTimeout = 3000
                    readTimeout = 3000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "Deckmusic/0.1.0 (Android)")
                }
                try {
                    conn.inputStream.use { input ->
                        BitmapFactory.decodeStream(input)
                    }
                } finally {
                    conn.disconnect()
                }
            }
            "file" -> {
                albumArtUri.path?.let { BitmapFactory.decodeFile(it) }
            }
            else -> {
                context.contentResolver.openInputStream(albumArtUri)?.use { input ->
                    BitmapFactory.decodeStream(input)
                }
            }
        } ?: return@withContext null
        val palette = androidx.palette.graphics.Palette.from(bitmap)
            .resizeBitmapArea(96 * 96)
            .maximumColorCount(12)
            .generate()
        val argb = palette.vibrantSwatch?.rgb
            ?: palette.mutedSwatch?.rgb
            ?: palette.dominantSwatch?.rgb
            ?: palette.darkVibrantSwatch?.rgb
            ?: palette.darkMutedSwatch?.rgb
            ?: return@withContext null
        Color(argb)
    } catch (_: Throwable) {
        null
    }
}

/**
 * 迷你播放器左侧的小封面。
 *
 * - 有 [albumArtUri] 时通过 Coil 加载封面图，圆形裁切；
 *   加载失败 / 取不到时回退到 [FallbackThumbnail]（音符占位）。
 * - [albumArtUri] 为 null 时直接渲染占位，避免触发 Coil。
 *
 * 后续展开动画由播放器容器统一编排，这里只负责稳定渲染缩略图。
 */
@Composable
private fun MiniPlayerThumbnail(
    albumArtUri: Uri?,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val placeholderBg = PlayerCoverPlaceholderBackground
    val placeholderFg = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = PlayerCoverPlaceholderIconAlpha)
    val thumbnailShape = CircleShape
    if (albumArtUri == null) {
        FallbackThumbnail(
            size = size,
            background = placeholderBg,
            foreground = placeholderFg,
            modifier = modifier,
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(thumbnailShape)
                .background(placeholderBg),
            contentAlignment = Alignment.Center,
        ) {
            SubcomposeAsyncImage(
                model = albumArtUri,
                contentDescription = stringResource(R.string.cd_album_art),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(thumbnailShape),
                loading = {
                    FallbackThumbnail(size = size, background = placeholderBg, foreground = placeholderFg)
                },
                error = {
                    FallbackThumbnail(size = size, background = placeholderBg, foreground = placeholderFg)
                },
            )
        }
    }
}

@Composable
private fun FallbackThumbnail(
    size: Dp,
    background: androidx.compose.ui.graphics.Color,
    foreground: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.MusicNote,
            contentDescription = stringResource(R.string.cd_album_art),
            tint = foreground,
            modifier = Modifier.size(size * 0.5f),
        )
    }
}

private const val PlayerCoverPlaceholderIconAlpha = 0.82f
private val PlayerCoverPlaceholderBackground = Color(0xFFDDE4DC)
