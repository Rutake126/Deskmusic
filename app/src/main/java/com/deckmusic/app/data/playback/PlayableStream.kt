package com.deckmusic.app.data.playback

import android.net.Uri

/**
 * 运行时可播放流媒体实体。
 *
 * 严格解耦于业务层的 [com.deckmusic.app.data.model.Song]：
 * 无论 [Song] 原本携带的是 online:// 虚拟地址还是本地路径，
 * [PlayableStream] 必须携带真实可被 ExoPlayer 解复用播放的物理直链 URI。
 */
data class PlayableStream(
    val songId: Long,
    val playableUri: Uri,
    val expiresAtMs: Long,
    val source: String,
    val isLocal: Boolean = false,
) {
    val isExpired: Boolean get() = !isLocal && System.currentTimeMillis() >= expiresAtMs
}
