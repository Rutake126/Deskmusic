package com.deckmusic.app.playback.model

/**
 * 降级与容灾执行子策略枚举。
 */
enum class RecoveryAction {
    RETRY_SAME_SOURCE,      // 清缓存后重试同一音源 (适用于 403 过期)
    SWITCH_PROVIDER,        // 切换备用音乐源 (网易云 -> QQ音乐)
    SKIP_TO_NEXT,           // 标记当前歌曲失效并自动跳过
    CIRCUIT_BREAK           // 连续失败超限，熔断进入 Error 状态
}

/**
 * 音源解析或播放失败的原因分类。
 */
sealed interface ResolveFailureCause {
    data object HttpForbidden : ResolveFailureCause // 403 过期
    data object RateLimited : ResolveFailureCause   // 429 限流
    data object NotFound : ResolveFailureCause      // 404 资源下架/未找到
    data object NoCopyright : ResolveFailureCause   // 无版权
    data class NetworkTimeout(val message: String? = null) : ResolveFailureCause
    data class Unknown(val throwable: Throwable? = null) : ResolveFailureCause
}
