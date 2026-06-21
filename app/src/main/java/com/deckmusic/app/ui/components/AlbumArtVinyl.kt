package com.deckmusic.app.ui.components

import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.deckmusic.app.R
import com.deckmusic.app.ui.theme.MotionDuration
import com.deckmusic.app.ui.theme.MotionEasing

/**
 * 黑胶旋转封面组件。
 *
 * - 使用 [Animatable] + [infiniteRepeatable] 实现线性 360°/20s 旋转。
 * - [isPlaying] 由 true → false 时，[LaunchedEffect] 的协程被取消，动画自动停止，
 *   `rotation.value` 保留为当前角度（不归零）。
 * - [isPlaying] 由 false → true 时，从 `rotation.value` 起继续动画，无视觉跳变。
 *
 * 验证：Requirements 5.13, 7.4, 7.5, 8.3, 8.4, 8.5, 8.6
 */
@Composable
fun AlbumArtVinyl(
    albumArtUri: Uri?,
    isPlaying: Boolean,
    size: Dp,
    modifier: Modifier = Modifier,
    withTonearm: Boolean = false,
) {
    val rotation = remember { Animatable(0f) }

    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            // 从当前角度起步无限旋转。当 isPlaying 切回 false 时，本协程被取消，
            // 动画随之停止，Animatable 保留最后一次的 value。
            rotation.animateTo(
                targetValue = rotation.value + 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(
                        durationMillis = MotionDuration.AmbientLoop,
                        easing = MotionEasing.Ambient,
                    ),
                    repeatMode = RepeatMode.Restart,
                ),
            )
        }
    }

    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        val contentDesc = stringResource(R.string.cd_album_art)
        val placeholderBg = MaterialTheme.colorScheme.surfaceVariant
        val placeholderFg = MaterialTheme.colorScheme.onSurfaceVariant

        if (albumArtUri != null) {
            AsyncImage(
                model = albumArtUri,
                contentDescription = contentDesc,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(placeholderBg)
                    .rotate(rotation.value),
            )
        } else {
            // 无封面时直接渲染回退占位（不通过 Coil）。圆角矩形外形，不参与旋转，
            // 与 MiniPlayer 左侧占位图标视觉一致。
            FallbackAlbumArt(
                size = size,
                background = placeholderBg,
                foreground = placeholderFg,
                contentDescription = contentDesc,
            )
        }

        if (withTonearm) {
            Tonearm(
                size = size,
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun FallbackAlbumArt(
    size: Dp,
    background: Color,
    foreground: Color,
    contentDescription: String,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Default.MusicNote,
            contentDescription = contentDescription,
            tint = foreground,
            modifier = Modifier.size(size * 0.32f),
        )
    }
}

/**
 * 简化版唱针视觉占位：右上角一个小圆点 + 一段斜向短线段（用 [Box] 模拟）。
 * 不参与旋转，固定位置叠加在黑胶之上。
 */
@Composable
private fun Tonearm(
    size: Dp,
    modifier: Modifier = Modifier,
    color: Color,
) {
    Box(modifier = modifier) {
        // 右上角的"轴心"圆点
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(size * 0.12f)
                .clip(CircleShape)
                .background(color),
        )
        // 从轴心向中心方向延伸的短线段（用一个细长 Box 占位）
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(width = size * 0.32f, height = 4.dp)
                .background(color)
                .rotate(135f),
        )
    }
}
