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
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.palette.graphics.Palette
import coil.compose.SubcomposeAsyncImage
import com.deckmusic.app.R
import com.deckmusic.app.ui.player.PlayerUiState
import com.deckmusic.app.ui.theme.MotionSpec
import com.styropyr0.prismal.PrismalBackdrop
import com.styropyr0.prismal.depth.PrismalDepthShadow
import com.styropyr0.prismal.drawPrismalGlass
import com.styropyr0.prismal.effects.applyPrismalGlassEffects
import com.styropyr0.prismal.shapes.PrismalRoundedRectangle
import com.styropyr0.prismal.sources.emptyGlassSource
import com.styropyr0.prismal.specular.PrismalSpecular
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 迷你播放器。悬浮在底部导航之上，覆盖在主内容屏之上（Req 7.1）。
 *
 * 外观升级为与底部导航栏同款的 iOS 级 PrismalAGSL 液态玻璃圆角长方形（PrismalRoundedRectangle）：
 * - 长度与底部导航栏严格一致（两端水平外边距 20dp）；
 * - 舒展通透的标准圆角长方形高度（64dp / 平板 72dp，由 bottom_player_height 驱动），视觉体积饱满大气；
 * - 封面（42dp）与底部进度条预留充足纵向间距，彻底消除视觉拥挤与重叠；
 * - 采用真实光学模拟：凸透镜折射、SDF 边缘流光高光（PrismalSpecular）与通透磨砂底座；
 * - 融入微弱的专辑动态强调色（8%~12%），通透灵动且杜绝死白；
 * - 避坑指南：禁用 depthInset（防止黑色圆洞），禁用 BlendMode.Plus（防止白雾）。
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
    backdrop: PrismalBackdrop = emptyGlassSource(),
    appleMusicStyleCoverEnabled: Boolean = false,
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
            backdrop = backdrop,
            appleMusicStyleCoverEnabled = appleMusicStyleCoverEnabled,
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
    backdrop: PrismalBackdrop,
    appleMusicStyleCoverEnabled: Boolean = false,
) {
    val isLightTheme = !isSystemInDarkTheme()
    val density = LocalDensity.current
    val colorScheme = MaterialTheme.colorScheme
    val albumArtUri = state.currentSong?.albumArtUri
    val coverColor = rememberCoverAccentColor(
        albumArtUri = albumArtUri,
        fallback = Color.Unspecified,
    )

    // 导航栏标准磨砂底色（45% 适度透明，确保清透纯正与胶囊边缘清晰）
    val crystalRimBrush = remember(isLightTheme) {
        if (isLightTheme) {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.90f),
                    Color.White.copy(alpha = 0.35f),
                    Color(0xFF000000).copy(alpha = 0.08f)
                )
            )
        } else {
            Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = 0.35f),
                    Color.White.copy(alpha = 0.12f),
                    Color.Black.copy(alpha = 0.25f)
                )
            )
        }
    }

    val containerColor = if (isLightTheme) {
        Color.White.copy(alpha = 0.45f)
    } else {
        Color(0xFF1E1E1E).copy(alpha = 0.45f)
    }

    val progressFraction = remember(state.progressMs, state.durationMs) {
        if (state.durationMs > 0L) {
            (state.progressMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
    }

    val playerHeight = dimensionResource(id = R.dimen.bottom_player_height)
    val miniPlayerShape = remember { PrismalRoundedRectangle(16.dp) }

    // MiniPlayer 圆角长方形容器：水平 padding 20dp 与导航栏严格对齐，高度由 bottom_player_height 驱动（64dp / 平板 72dp）
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp)
            .height(playerHeight)
            .drawPrismalGlass(
                backdrop = backdrop,
                shape = { miniPlayerShape },
                specular = { PrismalSpecular.Ambient.copy(alpha = 0.85f) },
                effects = {
                    applyPrismalGlassEffects(
                        density = density,
                        adaptiveLuminance = false,
                        luminance = 0.5f,
                        blurRadiusPx = with(density) { 8.dp.toPx() },
                        refractionHeightPx = with(density) { 16.dp.toPx() },
                        refractionAmountPx = with(density) { 20.dp.toPx() },
                        depthEffect = true,
                        chromaticAberration = 0.45f,
                    )
                },
                depthShadow = {
                    PrismalDepthShadow(
                        radius = 12.dp,
                        offset = DpOffset(0.dp, 4.dp),
                        color = Color.Black.copy(alpha = if (isLightTheme) 0.14f else 0.32f),
                    )
                },
                depthInset = null,
                onDrawSurface = {
                    drawRect(if (isLightTheme) Color.White.copy(alpha = 0.72f) else Color(0xFF222226).copy(alpha = 0.76f))
                    if (coverColor != Color.Unspecified) {
                        drawRect(coverColor.copy(alpha = if (isLightTheme) 0.12f else 0.18f))
                    }
                },
            )
            .border(1.dp, crystalRimBrush, miniPlayerShape)
            .clip(miniPlayerShape),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 12.dp, end = 8.dp, top = 2.dp, bottom = 6.dp),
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
                    .padding(vertical = 4.dp),
            ) {
                // 紧凑 42dp 黑胶/封面，与底端进度条保留充足间距
                val thumbnailSize = 42.dp
                MiniPlayerThumbnail(
                    albumArtUri = albumArtUri,
                    size = thumbnailSize,
                    appleMusicStyleCoverEnabled = appleMusicStyleCoverEnabled,
                )

                val song = state.currentSong
                val title = song?.title
                    ?: stringResource(R.string.mini_player_idle_title)
                val subtitle = song?.artist
                    ?: stringResource(R.string.mini_player_idle_subtitle)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                        ),
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                        ),
                        color = colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // ===== 红色区域：播放/暂停 + 下一曲按钮 =====
            IconButton(
                onClick = onPlayPauseToggle,
                modifier = Modifier.size(38.dp),
            ) {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Filled.Pause
                    else Icons.Filled.PlayArrow,
                    contentDescription = stringResource(
                        if (state.isPlaying) R.string.cd_pause
                        else R.string.cd_play
                    ),
                    tint = colorScheme.onSurface,
                    modifier = Modifier.size(24.dp),
                )
            }
            IconButton(
                onClick = onNext,
                modifier = Modifier.size(38.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.SkipNext,
                    contentDescription = stringResource(R.string.cd_next),
                    tint = colorScheme.onSurface,
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        // 底部嵌入式极细进度条，与封面及内容留出充裕的呼吸距离，避免挤压重叠
        MiniPlayerProgressBar(
            progressMs = state.progressMs,
            durationMs = state.durationMs,
            progress = progressFraction,
            trackColor = if (isLightTheme) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.12f),
            progressColor = Color(0xFF0455E5), // 与导航栏同款经典科技蓝
            onSeek = onSeek,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 24.dp, end = 24.dp, bottom = 3.dp),
        )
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
            .height(6.dp)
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
                .height(2.5.dp)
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
 */
@Composable
private fun MiniPlayerThumbnail(
    albumArtUri: Uri?,
    size: Dp,
    modifier: Modifier = Modifier,
    appleMusicStyleCoverEnabled: Boolean = false,
) {
    val placeholderBg = PlayerCoverPlaceholderBackground
    val placeholderFg = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = PlayerCoverPlaceholderIconAlpha)
    val thumbnailShape = if (appleMusicStyleCoverEnabled) {
        RoundedCornerShape(AlbumArtShapeTokens.MiniPlayerCornerRadius)
    } else {
        CircleShape
    }

    if (albumArtUri == null) {
        FallbackThumbnail(
            size = size,
            background = placeholderBg,
            foreground = placeholderFg,
            shape = thumbnailShape,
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
                    FallbackThumbnail(
                        size = size,
                        background = placeholderBg,
                        foreground = placeholderFg,
                        shape = thumbnailShape,
                    )
                },
                error = {
                    FallbackThumbnail(
                        size = size,
                        background = placeholderBg,
                        foreground = placeholderFg,
                        shape = thumbnailShape,
                    )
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
    shape: androidx.compose.ui.graphics.Shape = CircleShape,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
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
