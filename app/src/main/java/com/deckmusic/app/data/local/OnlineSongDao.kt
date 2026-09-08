package com.deckmusic.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface OnlineSongDao {
    @Query("SELECT * FROM online_songs WHERE songId = :songId LIMIT 1")
    suspend fun getOnlineSong(songId: Long): OnlineSongEntity?

    @Query("SELECT * FROM online_songs")
    suspend fun getAllOnlineSongs(): List<OnlineSongEntity>

    @Query("SELECT * FROM online_songs")
    fun observeAllOnlineSongs(): Flow<List<OnlineSongEntity>>

    @Upsert
    suspend fun upsert(entity: OnlineSongEntity)

    @Upsert
    suspend fun upsertAll(entities: List<OnlineSongEntity>)

    @Query("DELETE FROM online_songs WHERE songId = :songId")
    suspend fun delete(songId: Long)
}
