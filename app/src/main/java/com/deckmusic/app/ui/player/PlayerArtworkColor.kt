package com.deckmusic.app.ui.player

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

@Composable
fun rememberPlayerCoverAccentColor(
    albumArtUri: Uri?,
    fallback: Color,
): Color {
    val context = LocalContext.current
    var color by remember(albumArtUri, fallback) { mutableStateOf(fallback) }

    LaunchedEffect(albumArtUri, fallback) {
        color = if (albumArtUri == null) {
            fallback
        } else {
            PlayerThemeGenerator.generateTheme(context, albumArtUri)?.accent ?: fallback
        }
    }

    return color
}

