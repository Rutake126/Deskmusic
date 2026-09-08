package com.deckmusic.app.data.playback

/**
 * 音源健康与可用性状态枚举。
 */
enum class SourceStatus {
    UNKNOWN,        // 尚未检测（初始状态）
    CHECKING,       // 正在异步检测中
    AVAILABLE,      // 有可用音源（本地文件或已验证的在线物理直链）
    UNAVAILABLE,    // 当前无可用音源（404/403/版权下架/解析为空）
    EXPIRED,        // 音源直链或冷却期已过期
    ERROR,          // 网络超时或其他获取异常
}

/**
 * 单首歌曲的音源探测快照模型。
 *
 * @param songId 歌曲 ID
 * @param status 当前音源健康状态
 * @param sourceUrl 解析出的物理直链（如有）
 * @param checkedAt 上次检测时间戳（毫秒）
 * @param failReason 失败原因详情（如 403 / 404 / 超时等）
 * @param isLocal 是否为本地音频（本地音频永久可用）
 */
data class SongSourceInfo(
    val songId: Long,
    val status: SourceStatus = SourceStatus.UNKNOWN,
    val sourceUrl: String? = null,
    val checkedAt: Long = 0L,
    val failReason: String? = null,
    val isLocal: Boolean = false,
) {
    companion object {
        // 默认不可用状态冷却时间为 30 分钟。超过此时间允许重新探测，杜绝“永久写死无音源”
        const val DEFAULT_UNAVAILABLE_COOLDOWN_MS = 30 * 60 * 1000L
    }

    /**
     * 判断当前不可用或错误状态是否已过冷却期，可重新进行探测。
     */
    fun isExpired(cooldownMs: Long = DEFAULT_UNAVAILABLE_COOLDOWN_MS): Boolean {
        if (isLocal) return false
        if (status == SourceStatus.AVAILABLE) return false
        if (checkedAt <= 0L) return true
        return (System.currentTimeMillis() - checkedAt) > cooldownMs
    }

    /**
     * 判断当前歌曲是否判定为可播放。
     * - 本地歌曲永远可播放。
     * - AVAILABLE 永远可播放。
     * - UNKNOWN / CHECKING 允许尝试播放（初次进入）。
     * - UNAVAILABLE / ERROR 且在冷却期内判定为不可播放。
     */
    fun isPlayable(): Boolean {
        if (isLocal) return true
        if (status == SourceStatus.AVAILABLE) return true
        if (status == SourceStatus.UNAVAILABLE || status == SourceStatus.ERROR) {
            return isExpired()
        }
        return true
    }
}
