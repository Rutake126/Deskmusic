package com.deckmusic.app.data.playback

/**
 * 播放流有效期策略管理中心。
 * 集中管理不同平台的 TTL，杜绝散落在各 ViewModel / Service 中的硬编码。
 */
object StreamExpiryPolicy {
    const val LOCAL_TTL_MS: Long = Long.MAX_VALUE
    const val NETEASE_TTL_MS: Long = 60 * 60 * 1000L // 60 分钟
    const val KUGOU_TTL_MS: Long = 15 * 60 * 1000L   // 15 分钟
    const val TENCENT_TTL_MS: Long = 15 * 60 * 1000L // 15 分钟
    const val DEFAULT_TTL_MS: Long = 15 * 60 * 1000L // 默认保守 15 分钟

    fun calculateExpiresAt(source: String, isLocal: Boolean): Long {
        if (isLocal) return LOCAL_TTL_MS
        val now = System.currentTimeMillis()
        val ttl = when (source.lowercase()) {
            "wy", "netease" -> NETEASE_TTL_MS
            "kg", "kugou" -> KUGOU_TTL_MS
            "tx", "qq" -> TENCENT_TTL_MS
            else -> DEFAULT_TTL_MS
        }
        return now + ttl
    }
}
