package com.deckmusic.app.playback.model

import com.deckmusic.app.data.model.Song

/**
 * 业务播放队列持久化数据契约 (Schema v1)。
 */
data class QueueSnapshot(
    val schemaVersion: Int = 1,
    val snapshotTimestamp: Long = System.currentTimeMillis(),
    val queue: QueueData,
)

data class QueueData(
    val queueId: String = "active_default_queue",
    val items: List<QueueItemSnapshot>,
    val currentIndex: Int = -1,
    val currentSongId: Long? = null,
    val playMode: String = "LOOP",
    val shuffleHistory: List<Long> = emptyList(),
    val lastPositionMs: Long = 0L,
)

data class QueueItemSnapshot(
    val songId: Long,
    val sourceType: String, // "LOCAL", "ONLINE_NETEASE", "ONLINE_QQ", "ONLINE_KUGOU", etc.
    val uri: String,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val durationMs: Long = 0L,
    val albumArtUri: String? = null,
    val sourcePath: String? = null,
)

fun Song.toSnapshotItem(): QueueItemSnapshot {
    val type = if (sourcePath.startsWith("online://")) {
        val scheme = sourcePath.substringAfter("online://").substringBefore("/")
        "ONLINE_${scheme.uppercase()}"
    } else {
        "LOCAL"
    }
    return QueueItemSnapshot(
        songId = id,
        sourceType = type,
        uri = uri.toString(),
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        albumArtUri = albumArtUri?.toString(),
        sourcePath = sourcePath,
    )
}
