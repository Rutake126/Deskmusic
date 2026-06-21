package com.deckmusic.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "manual_audio")
data class ManualAudioEntity(
    @PrimaryKey val uri: String,
    val addedAt: Long,
)
