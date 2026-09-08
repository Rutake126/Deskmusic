package com.deckmusic.app.data.lyrics

import com.deckmusic.app.data.model.Song

object LyricsMatchScorer {
    fun score(
        song: Song,
        candidateTitle: String,
        candidateArtist: String,
        candidateAlbum: String?,
        candidateDurationMs: Long?,
    ): Int {
        val songTitle = normalize(song.title)
        val title = normalize(candidateTitle)
        val songArtist = normalize(song.artist)
        val artist = normalize(candidateArtist)
        val songAlbum = normalize(song.album)
        val album = normalize(candidateAlbum.orEmpty())

        var score = 0
        if (title == songTitle && title.isNotBlank()) {
            score += 60
        } else if (title.isNotBlank() && songTitle.isNotBlank() &&
            (title.contains(songTitle) || songTitle.contains(title))
        ) {
            score += 30
        }

        if (artist == songArtist && artist.isNotBlank()) {
            score += 30
        } else if (artist.isNotBlank() && songArtist.isNotBlank() &&
            (artist.contains(songArtist) || songArtist.contains(artist))
        ) {
            score += 18
        }

        if (album.isNotBlank() && album == songAlbum) score += 10

        val durationDiff = candidateDurationMs?.let { kotlin.math.abs(it - song.durationMs) }
        score += when {
            durationDiff == null || song.durationMs <= 0L -> 0
            durationDiff <= 2_000L -> 25
            durationDiff <= 5_000L -> 15
            durationDiff <= 10_000L -> 8
            durationDiff <= 20_000L -> 0
            durationDiff <= 40_000L -> -20
            else -> -40
        }
        return score
    }

    private fun normalize(value: String): String =
        value.lowercase().filter { it.isLetterOrDigit() }
}
