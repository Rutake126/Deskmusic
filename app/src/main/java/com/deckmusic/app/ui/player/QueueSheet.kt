package com.deckmusic.app.ui.player

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.deckmusic.app.R
import com.deckmusic.app.data.model.Song
import com.deckmusic.app.ui.theme.MotionSpec

@Composable
fun QueueSheet(
    visible: Boolean,
    queue: List<Song>,
    librarySongs: List<Song>,
    currentSong: Song?,
    sourceStatuses: Map<Long, com.deckmusic.app.data.playback.SourceStatus> = emptyMap(),
    onDismiss: () -> Unit,
    onSongClick: (List<Song>, Int) -> Unit,
    onRemoveSong: (Long) -> Unit,
    onClearQueue: () -> Unit,
) {
    val displaySongs = if (queue.isNotEmpty()) queue else librarySongs
    val scrimInteractionSource = remember { MutableInteractionSource() }
    val sheetBackground = Color(0xFFEFF5ED)
    val sheetText = Color(0xFF171D18)
    val sheetSecondaryText = sheetText.copy(alpha = 0.62f)
    val queueAccent = Color(0xFF4E6354)

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(animationSpec = MotionSpec.scrimEnter()),
            exit = fadeOut(animationSpec = MotionSpec.scrimExit()),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF2B322D).copy(alpha = 0.24f))
                    .clickable(
                        interactionSource = scrimInteractionSource,
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
        }

        AnimatedVisibility(
            visible = visible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(
                animationSpec = MotionSpec.bottomSheetEnter(),
                initialOffsetY = { it },
            ) + fadeIn(animationSpec = MotionSpec.scrimEnter()) + scaleIn(
                animationSpec = MotionSpec.bottomSheetEnter(),
                initialScale = 0.97f,
                transformOrigin = TransformOrigin(0.5f, 1f),
            ),
            exit = slideOutVertically(
                animationSpec = MotionSpec.bottomSheetExit(),
                targetOffsetY = { it },
            ) + fadeOut(animationSpec = MotionSpec.scrimExit()) + scaleOut(
                animationSpec = MotionSpec.pageExit(),
                targetScale = 0.98f,
                transformOrigin = TransformOrigin(0.5f, 1f),
            ),
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = sheetBackground,
                contentColor = sheetText,
                tonalElevation = 0.dp,
                shadowElevation = 10.dp,
                shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(top = 10.dp, bottom = 18.dp),
                ) {
                    QueueSheetHandle()
                    QueueSheetHeader(
                        songCount = displaySongs.size,
                        textColor = sheetText,
                        secondaryTextColor = sheetSecondaryText,
                        accentColor = queueAccent,
                        onClearQueue = onClearQueue,
                    )
                    if (displaySongs.isEmpty()) {
                        Text(
                            text = stringResource(R.string.player_queue_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = sheetSecondaryText,
                            modifier = Modifier.padding(horizontal = 22.dp, vertical = 28.dp),
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(400.dp),
                            contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 12.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            itemsIndexed(displaySongs, key = { _, song -> song.id }) { index, song ->
                                val status = sourceStatuses[song.id] ?: com.deckmusic.app.data.playback.SourceStatus.UNKNOWN
                                QueueSongRow(
                                    song = song,
                                    isCurrent = currentSong?.id == song.id,
                                    sourceStatus = status,
                                    textColor = sheetText,
                                    secondaryTextColor = sheetSecondaryText,
                                    onClick = { onSongClick(displaySongs, index) },
                                    onRemove = { onRemoveSong(song.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueSheetHandle() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = 38.dp, height = 4.dp)
                .clip(RoundedCornerShape(50))
                .background(Color(0xFF737873).copy(alpha = 0.42f)),
        )
    }
}

@Composable
private fun QueueSheetHeader(
    songCount: Int,
    textColor: Color,
    secondaryTextColor: Color,
    accentColor: Color,
    onClearQueue: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "播放队列",
                style = MaterialTheme.typography.titleMedium,
                color = textColor,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "${songCount}首歌曲",
                style = MaterialTheme.typography.bodySmall,
                color = secondaryTextColor,
            )
        }
        TextButton(onClick = onClearQueue) {
            Text(text = "清空", color = accentColor)
        }
    }
}

@Composable
private fun QueueSongRow(
    song: Song,
    isCurrent: Boolean,
    sourceStatus: com.deckmusic.app.data.playback.SourceStatus = com.deckmusic.app.data.playback.SourceStatus.UNKNOWN,
    textColor: Color,
    secondaryTextColor: Color,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    val rowInteractionSource = remember { MutableInteractionSource() }
    val rowShape = RoundedCornerShape(9.dp)
    val isUnavailable = sourceStatus == com.deckmusic.app.data.playback.SourceStatus.UNAVAILABLE
    val isChecking = sourceStatus == com.deckmusic.app.data.playback.SourceStatus.CHECKING

    val titleColor = when {
        isCurrent -> Color(0xFF4E6354)
        isUnavailable -> textColor.copy(alpha = 0.40f)
        else -> textColor
    }

    val subtitleText = when {
        isUnavailable -> "${song.artist}  •  暂无可用音源"
        isChecking -> "${song.artist}  •  检测音源中…"
        else -> song.artist
    }
    val subtitleColor = if (isUnavailable) secondaryTextColor.copy(alpha = 0.40f) else secondaryTextColor

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(Color(0xFFE3EAE2), rowShape)
            .clickable(
                interactionSource = rowInteractionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(start = 10.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QueueAlbumArtThumbnail(albumArtUri = song.albumArtUri, isDimmed = isUnavailable)
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = titleColor,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodySmall,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = onRemove) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = null,
                tint = secondaryTextColor.copy(alpha = 0.55f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun QueueAlbumArtThumbnail(
    albumArtUri: Uri?,
    isDimmed: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val size = 52.dp
    val placeholderBg = MaterialTheme.colorScheme.surfaceVariant
    val placeholderFg = MaterialTheme.colorScheme.onSurfaceVariant
    val thumbnailShape = RoundedCornerShape(8.dp)
    val boxModifier = if (isDimmed) {
        modifier
            .size(size)
            .clip(thumbnailShape)
            .background(placeholderBg.copy(alpha = 0.5f))
    } else {
        modifier
            .size(size)
            .clip(thumbnailShape)
            .background(placeholderBg)
    }
    Box(
        modifier = boxModifier,
        contentAlignment = Alignment.Center,
    ) {
        if (albumArtUri != null) {
            SubcomposeAsyncImage(
                model = albumArtUri,
                contentDescription = stringResource(R.string.cd_album_art),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(thumbnailShape),
                loading = {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = placeholderFg,
                        modifier = Modifier.size(24.dp),
                    )
                },
                error = {
                    Icon(
                        imageVector = Icons.Filled.MusicNote,
                        contentDescription = null,
                        tint = placeholderFg,
                        modifier = Modifier.size(24.dp),
                    )
                },
            )
        } else {
            Icon(
                imageVector = Icons.Filled.MusicNote,
                contentDescription = stringResource(R.string.cd_album_art),
                tint = placeholderFg,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}
