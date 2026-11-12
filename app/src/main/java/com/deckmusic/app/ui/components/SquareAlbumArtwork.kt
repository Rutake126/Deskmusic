package com.deckmusic.app.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.deckmusic.app.R

/**
 * 专辑封面几何与圆角设计 Token。
 * 集中管理全屏播放器与迷你播放栏在 Apple Music 风格下的圆角尺寸。
 */
object AlbumArtShapeTokens {
    val FullPlayerCornerRadius: Dp = 24.dp
    val MiniPlayerCornerRadius: Dp = 12.dp
    val FullPlayerElevation: Dp = 0.dp
    val MiniPlayerElevation: Dp = 0.dp
}

/**
 * Apple Music 风格 1:1 圆角方形专辑封面组件。
 *
 * 职责：
 * 1. 严格保证 1:1 正方形比例与 ContentScale.Crop 无变形裁切；
 * 2. 统一使用相同的 RoundedCornerShape 处理图片、加载中、错误与空状态，杜绝直角或闪白现象；
 * 3. 纯展示型组件，不耦合播放状态、动态背景取色或设置存储读取。
 */
@Composable
fun SquareAlbumArtwork(
    albumArtUri: Uri?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = AlbumArtShapeTokens.FullPlayerCornerRadius,
    placeholderBackground: Color = MaterialTheme.colorScheme.surfaceVariant,
    placeholderForeground: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f),
    contentScale: ContentScale = ContentScale.Crop,
) {
    val shape = RoundedCornerShape(cornerRadius.coerceAtLeast(0.dp))

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(placeholderBackground),
        contentAlignment = Alignment.Center,
    ) {
        if (albumArtUri != null) {
            SubcomposeAsyncImage(
                model = albumArtUri,
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape),
                loading = {
                    ArtworkPlaceholderIcon(
                        foreground = placeholderForeground,
                        contentDescription = contentDescription,
                    )
                },
                error = {
                    ArtworkPlaceholderIcon(
                        foreground = placeholderForeground,
                        contentDescription = contentDescription,
                    )
                },
            )
        } else {
            ArtworkPlaceholderIcon(
                foreground = placeholderForeground,
                contentDescription = contentDescription,
            )
        }
    }
}

@Composable
private fun ArtworkPlaceholderIcon(
    foreground: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    iconSize: Dp = 48.dp,
) {
    Icon(
        imageVector = Icons.Filled.MusicNote,
        contentDescription = contentDescription ?: stringResource(R.string.cd_album_art),
        tint = foreground,
        modifier = modifier.size(iconSize),
    )
}
