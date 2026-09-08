package com.deckmusic.app.data.repository

import android.app.PendingIntent
import com.deckmusic.app.data.model.Song

data class MusicLibraryOperationResult(
    val success: Boolean,
    val message: String? = null,
    val recoverableAction: PendingIntent? = null,
    val updatedSong: Song? = null,
) {
    companion object {
        val Success = MusicLibraryOperationResult(success = true)
    }
}
