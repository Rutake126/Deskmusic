package com.deckmusic.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface SongOverrideDao {
    @Query("SELECT * FROM song_overrides")
    suspend fun getAll(): List<SongOverrideEntity>

    @Query("SELECT * FROM song_overrides WHERE songId = :songId")
    suspend fun get(songId: Long): SongOverrideEntity?

    @Query("SELECT songId FROM song_overrides WHERE hidden = 1")
    suspend fun getHiddenSongIds(): List<Long>

    @Query("SELECT songId FROM song_overrides WHERE favorite = 1")
    suspend fun getFavoriteSongIds(): List<Long>

    @Upsert
    suspend fun upsert(entity: SongOverrideEntity)

    @Query("DELETE FROM song_overrides WHERE songId = :songId")
    suspend fun delete(songId: Long)
}
