package com.deckmusic.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface PlaybackHistoryDao {
    @Query("SELECT songId FROM playback_history ORDER BY playedAt DESC LIMIT :limit")
    suspend fun getRecentSongIds(limit: Int): List<Long>

    @Query("SELECT songId FROM playback_history ORDER BY playedAt DESC LIMIT :limit")
    fun observeRecentSongIds(limit: Int): kotlinx.coroutines.flow.Flow<List<Long>>

    @Upsert
    suspend fun upsert(entity: PlaybackHistoryEntity)

    @Query("DELETE FROM playback_history WHERE songId = :songId")
    suspend fun deleteBySongId(songId: Long)
}

