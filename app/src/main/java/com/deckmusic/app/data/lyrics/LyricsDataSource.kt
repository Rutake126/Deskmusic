package com.deckmusic.app.data.lyrics

import com.deckmusic.app.data.model.LyricProvider
import com.deckmusic.app.data.model.LyricsCandidate
import com.deckmusic.app.data.model.Song

interface LyricsDataSource {
    val provider: LyricProvider

    fun search(song: Song): List<LyricsCandidate>
}
