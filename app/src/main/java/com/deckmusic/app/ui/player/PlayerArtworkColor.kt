package com.deckmusic.app.ui.player

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
            extractPlayerCoverAccentColor(context, albumArtUri) ?: fallback
        }
    }

    return color
}

private suspend fun extractPlayerCoverAccentColor(
    context: Context,
    albumArtUri: Uri,
): Color? = withContext(Dispatchers.IO) {
    val bitmap = context.contentResolver.openInputStream(albumArtUri)?.use { input ->
        BitmapFactory.decodeStream(input)
    } ?: return@withContext null
    val palette = Palette.from(bitmap)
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
}
