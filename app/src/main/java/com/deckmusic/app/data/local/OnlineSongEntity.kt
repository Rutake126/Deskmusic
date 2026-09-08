package com.deckmusic.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 在线搜索与播放歌曲的本地持久化实体。
 *
 * 用于解决在线搜索播放的歌曲（如 QQ 音乐原生音源、JS 音源、网易云等）在应用重启后
 * 无法在“最近播放”或“收藏”中恢复元数据的问题。
 */
@Entity(tableName = "online_songs")
data class OnlineSongEntity(
    @PrimaryKey val songId: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val uri: String,
    val albumArtUri: String?,
    val sourcePath: String,
    val savedAt: Long = System.currentTimeMillis(),
)
