package com.deckmusic.app.ui.player

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/**
 * 响应式获取专辑封面的 Accent 颜色。
 *
 * 在新封面异步解码计算期间保持旧颜色，计算成功后平滑更新，
 * 避免在切歌加载过程中闪退回默认颜色。
 */
@Composable
fun rememberPlayerCoverAccentColor(
    albumArtUri: Uri?,
    fallback: Color,
): Color {
    val context = LocalContext.current
    var color by remember(fallback) { mutableStateOf(fallback) }

    LaunchedEffect(albumArtUri) {
        if (albumArtUri == null) {
            color = fallback
            return@LaunchedEffect
        }
        val theme = PlayerThemeGenerator.generateTheme(context, albumArtUri)
        if (theme != null) {
            color = theme.accent
        }
    }

    return color
}

