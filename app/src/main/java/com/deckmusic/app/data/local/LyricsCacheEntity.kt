package com.deckmusic.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "lyrics_cache")
data class LyricsCacheEntity(
    @PrimaryKey val songKey: String,
    val rawLyrics: String,
    val updatedAt: Long,
    val offsetMs: Long = 0L,
)
