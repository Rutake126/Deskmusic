package com.deckmusic.app.data.model

import android.net.Uri

/**
 * 歌曲数据模型，对应 MediaStore 中的一首本地音频。
 *
 * 字段语义（参见 design.md / requirements.md 3.1, 3.4, 3.5）：
 * - [id]：MediaStore `_ID` 主键。
 * - [title]：歌曲标题。
 * - [artist]：艺术家名。
 * - [album]：专辑名。
 * - [durationMs]：时长，单位毫秒。
 * - [uri]：可播放的 `content://media/external/audio/media/{id}` URI。
 * - [albumArtUri]：专辑封面的 `content://media/external/audio/albumart/{albumId}` URI，可能为 null。
 *
 * 不可变 data class —— 所有变更通过创建新实例完成，便于在 `StateFlow` 中安全发布。
 */
data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val uri: Uri,
    val albumArtUri: Uri?,
    val sourcePath: String = "",
)

/**
 * 判断歌曲是否为 VIP/付费/试听限制歌曲。
 * 明确标记为 vip=1 的在线歌曲返回 true，其他（本地歌曲、标记 free=1 或普通未受限在线歌曲）返回 false。
 */
fun Song.isVipSong(): Boolean {
    if (!sourcePath.startsWith("online://")) return false
    if (sourcePath.contains("vip=1")) return true
    return false
}

