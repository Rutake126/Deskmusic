package com.deckmusic.app.data.playback

/**
 * 音源健康与可用性状态枚举。
 */
enum class SourceStatus {
    UNKNOWN,               // 尚未检测（初始状态）
    CHECKING,              // 正在异步检测中
    RESOLVING,             // 正在异步检测中 (规范别名)
    AVAILABLE,             // 有可用音源（本地文件或已验证的在线物理直链）
    TEMPORARY_ERROR,       // 临时异常（网络超时、DNS、5xx、后台探测临时失败等，不进入 30 分钟冷却）
    TEMPORARILY_FAILED,    // 临时异常 (规范别名)
    AUTH_REQUIRED,         // 认证/凭证失效或 104009，需刷新认证，不进入 30 分钟冷却
    PERMISSION_DENIED,     // 权限或鉴权受限 (如 104003)
    RATE_LIMITED,          // 请求频控
    NETWORK_ERROR,         // 网络错误
    NETWORK_FAILED,        // 网络失败 (规范别名)
    STALE_URL,             // 直链已失效（需要清除缓存重新解析）
    UNAVAILABLE,           // 确认无可用音源（全网版权下架/明确不存在），进入 30 分钟冷却
    CONFIRMED_NO_SOURCE,   // 确认无音源 (规范别名)
    EXPIRED,               // 音源直链或冷却期已过期
    ERROR,                 // 历史通用异常状态（兼容保留）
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
        // 默认不可用状态冷却时间为 30 分钟。仅用于明确确认无音源（UNAVAILABLE）
        const val DEFAULT_UNAVAILABLE_COOLDOWN_MS = 30 * 60 * 1000L
        // 临时错误冷却时间为 15 秒（防止毫秒级密集死循环，但绝不长期拉黑）
        const val DEFAULT_TEMPORARY_COOLDOWN_MS = 15 * 1000L
    }

    /**
     * 判断当前不可用或错误状态是否已过冷却期，可重新进行探测。
     */
    fun isExpired(cooldownMs: Long = DEFAULT_UNAVAILABLE_COOLDOWN_MS): Boolean {
        if (isLocal) return false
        if (status == SourceStatus.AVAILABLE) return false
        if (checkedAt <= 0L) return true
        val effectiveCooldown = when (status) {
            SourceStatus.TEMPORARY_ERROR, SourceStatus.TEMPORARILY_FAILED, SourceStatus.ERROR, SourceStatus.AUTH_REQUIRED, SourceStatus.PERMISSION_DENIED, SourceStatus.RATE_LIMITED, SourceStatus.NETWORK_ERROR, SourceStatus.NETWORK_FAILED -> DEFAULT_TEMPORARY_COOLDOWN_MS
            SourceStatus.UNAVAILABLE, SourceStatus.CONFIRMED_NO_SOURCE -> cooldownMs
            else -> 0L
        }
        return (System.currentTimeMillis() - checkedAt) > effectiveCooldown
    }

    /**
     * 判断当前歌曲是否为已知明确不可用（用于自动跳歌过滤）。
     * - 本地歌曲永远不是 UNAVAILABLE。
     * - 仅当明确确认为 UNAVAILABLE 或 CONFIRMED_NO_SOURCE 且在冷却期内时返回 true。
     */
    fun isKnownUnavailable(cooldownMs: Long = DEFAULT_UNAVAILABLE_COOLDOWN_MS): Boolean {
        if (isLocal) return false
        if (status == SourceStatus.UNAVAILABLE || status == SourceStatus.CONFIRMED_NO_SOURCE) {
            return !isExpired(cooldownMs)
        }
        return false
    }

    /**
     * 判断当前歌曲是否允许尝试播放（非已知明确不可用即允许尝试）。
     */
    fun canAttemptPlayback(): Boolean = !isKnownUnavailable()

    /**
     * 兼容保留历史方法，指向 [canAttemptPlayback]。
     */
    fun isPlayable(): Boolean = canAttemptPlayback()
}
