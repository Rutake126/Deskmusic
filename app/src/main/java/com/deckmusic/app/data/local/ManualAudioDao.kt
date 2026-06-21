package com.deckmusic.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface ManualAudioDao {
    @Query("SELECT uri FROM manual_audio ORDER BY addedAt ASC")
    suspend fun getUris(): List<String>

    @Query("DELETE FROM manual_audio WHERE uri = :uri")
    suspend fun deleteUri(uri: String)

    @Upsert
    suspend fun upsertAll(entities: List<ManualAudioEntity>)
}
