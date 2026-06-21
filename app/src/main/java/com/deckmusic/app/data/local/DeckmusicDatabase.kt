package com.deckmusic.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        SongOverrideEntity::class,
        ManualAudioEntity::class,
        LyricsCacheEntity::class,
        PlaybackHistoryEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class DeckmusicDatabase : RoomDatabase() {
    abstract fun songOverrideDao(): SongOverrideDao
    abstract fun manualAudioDao(): ManualAudioDao
    abstract fun lyricsCacheDao(): LyricsCacheDao
    abstract fun playbackHistoryDao(): PlaybackHistoryDao
}
