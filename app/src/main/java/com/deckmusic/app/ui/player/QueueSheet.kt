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
import androidx.compose.foundation.border
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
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
    theme: PlayerDynamicTheme = PlayerDynamicTheme.Default,
) {
    val displaySongs = if (queue.isNotEmpty()) queue else librarySongs
    val scrimInteractionSource = remember { MutableInteractionSource() }
    val sheetBackground = theme.surface
    val sheetText = theme.textPrimary
    val sheetSecondaryText = theme.textSecondary
    val queueAccent = theme.accent
    val isDark = theme.isDark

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
                    .background(Color.Black.copy(alpha = if (isDark) 0.56f else 0.36f))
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
            val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = sheetText.copy(alpha = if (isDark) 0.12f else 0.08f),
                        shape = sheetShape,
                    ),
                color = sheetBackground,
                contentColor = sheetText,
                tonalElevation = 6.dp,
                shadowElevation = 16.dp,
                shape = sheetShape,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    sheetBackground,
                                    theme.backgroundBottom,
                                ),
                            ),
                        ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(top = 10.dp, bottom = 18.dp),
                    ) {
                        QueueSheetHandle(
                            handleColor = sheetSecondaryText.copy(alpha = 0.35f),
                        )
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
                                        accentColor = queueAccent,
                                        isDark = isDark,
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
}

@Composable
private fun QueueSheetHandle(
    handleColor: Color,
) {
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
                .background(handleColor),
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
            Text(
                text = "清空",
                color = accentColor,
                fontWeight = FontWeight.SemiBold,
            )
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
    accentColor: Color,
    isDark: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    val rowInteractionSource = remember { MutableInteractionSource() }
    val rowShape = RoundedCornerShape(12.dp)
    val isUnavailable = sourceStatus == com.deckmusic.app.data.playback.SourceStatus.UNAVAILABLE
    val isChecking = sourceStatus == com.deckmusic.app.data.playback.SourceStatus.CHECKING

    // 卡片背景与边框自适应动态提取色与当前播放状态
    val rowBg = when {
        isCurrent -> accentColor.copy(alpha = if (isDark) 0.22f else 0.12f)
        isUnavailable -> textColor.copy(alpha = if (isDark) 0.03f else 0.02f)
        else -> textColor.copy(alpha = if (isDark) 0.08f else 0.04f)
    }
    val rowBorderColor = when {
        isCurrent -> accentColor.copy(alpha = if (isDark) 0.55f else 0.40f)
        else -> textColor.copy(alpha = if (isDark) 0.08f else 0.05f)
    }

    val titleColor = when {
        isCurrent -> accentColor
        isUnavailable -> textColor.copy(alpha = 0.38f)
        else -> textColor
    }

    val subtitleText = when {
        isUnavailable -> "${song.artist}  •  暂无可用音源"
        isChecking -> "${song.artist}  •  检测音源中…"
        else -> song.artist
    }
    val subtitleColor = when {
        isCurrent -> secondaryTextColor.copy(alpha = 0.90f)
        isUnavailable -> secondaryTextColor.copy(alpha = 0.38f)
        else -> secondaryTextColor
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .border(width = if (isCurrent) 1.dp else 0.5.dp, color = rowBorderColor, shape = rowShape)
            .background(rowBg, rowShape)
            .clickable(
                interactionSource = rowInteractionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(start = 10.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        QueueAlbumArtThumbnail(
            albumArtUri = song.albumArtUri,
            isDimmed = isUnavailable,
            themeTextColor = textColor,
            themeSecondaryTextColor = secondaryTextColor,
        )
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
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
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
                tint = secondaryTextColor.copy(alpha = 0.60f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun QueueAlbumArtThumbnail(
    albumArtUri: Uri?,
    isDimmed: Boolean = false,
    themeTextColor: Color,
    themeSecondaryTextColor: Color,
    modifier: Modifier = Modifier,
) {
    val size = 52.dp
    val placeholderBg = themeTextColor.copy(alpha = 0.08f)
    val placeholderFg = themeSecondaryTextColor.copy(alpha = 0.60f)
    val thumbnailShape = RoundedCornerShape(8.dp)
    val outlineBorderColor = themeTextColor.copy(alpha = 0.12f)

    val boxModifier = modifier
        .size(size)
        .clip(thumbnailShape)
        .border(width = 0.5.dp, color = outlineBorderColor, shape = thumbnailShape)
        .background(if (isDimmed) placeholderBg.copy(alpha = 0.4f) else placeholderBg)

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
                    .clip(thumbnailShape)
                    .then(if (isDimmed) Modifier.alpha(0.45f) else Modifier),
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
