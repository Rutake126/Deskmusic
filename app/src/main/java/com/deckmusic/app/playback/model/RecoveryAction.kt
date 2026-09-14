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
    data class StaleUrl(val url: String? = null, val statusCode: Int? = null) : ResolveFailureCause // 结合 URL 签名特征与缓存判断的直链过期
    data class NetworkTemporary(val message: String? = null, val cause: Throwable? = null) : ResolveFailureCause // 临时网络抖动/DNS/连接重置
    data class ServerError(val statusCode: Int? = null, val message: String? = null) : ResolveFailureCause // 5xx 服务器异常
    data object HttpForbidden : ResolveFailureCause // 403 明确权限拒绝
    data object RateLimited : ResolveFailureCause   // 429 限流
    data object NotFound : ResolveFailureCause      // 404 资源下架/全网无源
    data object NoCopyright : ResolveFailureCause   // 明确无版权
    data class NetworkTimeout(val message: String? = null) : ResolveFailureCause
    data class DecoderError(val message: String? = null, val cause: Throwable? = null) : ResolveFailureCause
    data class PlaybackUnavailable(val message: String? = null) : ResolveFailureCause // 业务层未返回有效播放直链或音源暂不可播
    data class Unknown(val throwable: Throwable? = null) : ResolveFailureCause
}

