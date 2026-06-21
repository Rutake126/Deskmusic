package com.deckmusic.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "song_overrides")
data class SongOverrideEntity(
    @PrimaryKey val songId: Long,
    val titleOverride: String? = null,
    val artistOverride: String? = null,
    val hidden: Boolean = false,
    val favorite: Boolean = false,
)
