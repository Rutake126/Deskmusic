package com.deckmusic.app.data.repository

import android.app.PendingIntent

data class MusicLibraryOperationResult(
    val success: Boolean,
    val message: String? = null,
    val recoverableAction: PendingIntent? = null,
) {
    companion object {
        val Success = MusicLibraryOperationResult(success = true)
    }
}
