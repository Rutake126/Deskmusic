package com.deckmusic.app.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.deckmusic.app.R
import com.deckmusic.app.data.model.LyricProvider
import com.deckmusic.app.data.model.LyricsCandidate
import com.deckmusic.app.util.formatMmSs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricCandidateSheet(
    candidates: List<LyricsCandidate>,
    onSelect: (LyricsCandidate) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.player_lyrics_choose_version),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.player_lyrics_choose_version_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            candidates.forEach { candidate ->
                LyricCandidateRow(
                    candidate = candidate,
                    onClick = { onSelect(candidate) },
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun LyricCandidateRow(
    candidate: LyricsCandidate,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val typeText = stringResource(
        if (candidate.isSynced) R.string.player_lyrics_type_synced else R.string.player_lyrics_type_plain
    )
    val durationText = candidate.durationMs?.takeIf { it > 0L }?.let(::formatMmSs)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.MusicNote,
            contentDescription = null,
            tint = colorScheme.primary,
            modifier = Modifier.size(28.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = candidate.title.ifBlank { stringResource(R.string.player_lyrics_unknown_title) },
                style = MaterialTheme.typography.titleMedium,
                color = colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOfNotNull(
                    candidate.artist.ifBlank { null },
                    candidate.album,
                ).joinToString(" · ").ifBlank { stringResource(R.string.player_lyrics_unknown_artist) },
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOfNotNull(
                    providerLabel(candidate.provider),
                    typeText,
                    durationText,
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun providerLabel(provider: LyricProvider): String = when (provider) {
    LyricProvider.LRCLIB -> stringResource(R.string.settings_lyrics_provider_lrclib)
    LyricProvider.NETEASE_NATIVE -> stringResource(R.string.settings_lyrics_provider_netease_native)
    LyricProvider.QQ_NATIVE -> stringResource(R.string.settings_lyrics_provider_qq_native)
}
