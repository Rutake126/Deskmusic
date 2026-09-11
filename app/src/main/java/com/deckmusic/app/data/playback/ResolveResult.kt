package com.deckmusic.app.data.playback

/**
 * 强类型音源解析结果。
 * 彻底消除使用 null 代表各种未知失败的歧义。
 */
sealed interface ResolveResult {
    /**
     * 解析成功并获取到有效可播物理直链。
     */
    data class Success(val stream: PlayableStream) : ResolveResult

    /**
     * 确认无可用音源（全网/第三方接口明确返回无版权、无资源或歌曲下架）。
     * 仅在此结果下方可将音源标记为 UNAVAILABLE（进入 30 分钟冷却）。
     */
    data class NoSource(val reason: String = "No playable source found") : ResolveResult

    /**
     * 临时性解析失败（网络超时、DNS 异常、5xx 服务器错误等）。
     * 绝不进入 30 分钟冷却。
     */
    data class TemporaryFailure(val message: String, val cause: Throwable? = null) : ResolveResult

    /**
     * 直链已失效或过期，需要清理缓存重新抓取。
     */
    data class StaleUrl(val staleUri: String? = null, val message: String = "Stream URL expired") : ResolveResult

    /**
     * 其他解析失败（格式不合规或未预期异常）。
     */
    data class Failed(val message: String, val cause: Throwable? = null) : ResolveResult
}
