package com.deckmusic.app.ui.player

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest

/**
 * 模糊背景组件。
 *
 * 将当前播放歌曲的专辑封面进行 220% 级高斯模糊化并满屏平铺，
 * 同时配合柔和对比度遮罩层，确保前景歌词、时间轴与播放控制组件清晰可辨，
 * 不影响其它组件和文字显示。
 */
@Composable
fun BlurredAlbumArtBackground(
    albumArtUri: Uri?,
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds(),
    ) {
        if (albumArtUri != null) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(albumArtUri)
                    .crossfade(400)
                    .size(128, 128) // 适度降采样配合双线性插值，提供平滑基底模糊与极低内存开销
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .scale(1.35f) // 适当缩放以消除边缘高斯虚化导致的边缘透明泛白
                    .blur(
                        radius = 70.dp, // 220% 级深度模糊效果
                        edgeTreatment = BlurredEdgeTreatment.Unbounded,
                    ),
            )
        }

        // 半透明遮罩层：根据深浅色自适应环境，保证前景所有交互组件、文字与歌词的对比度不受影响
        val scrimColor = if (isDark) {
            Color.Black.copy(alpha = 0.45f)
        } else {
            Color.White.copy(alpha = 0.35f)
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(scrimColor),
        )
    }
}
