package com.deckmusic.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface LyricsCacheDao {
    @Query("SELECT rawLyrics FROM lyrics_cache WHERE songKey = :songKey")
    suspend fun getRawLyrics(songKey: String): String?

    @Query("SELECT offsetMs FROM lyrics_cache WHERE songKey = :songKey")
    suspend fun getOffsetMs(songKey: String): Long?

    @Query("UPDATE lyrics_cache SET offsetMs = :offsetMs, updatedAt = :updatedAt WHERE songKey = :songKey")
    suspend fun updateOffset(songKey: String, offsetMs: Long, updatedAt: Long): Int

    @Upsert
    suspend fun upsert(entity: LyricsCacheEntity)

    @Query("DELETE FROM lyrics_cache WHERE songKey = :songKey")
    suspend fun delete(songKey: String)

    @Query("DELETE FROM lyrics_cache")
    suspend fun clearAll()
}
