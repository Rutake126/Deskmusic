package com.deckmusic.app.playback.policy

import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource
import com.deckmusic.app.playback.model.ResolveFailureCause
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Media3 / ExoPlayer 异常深度分类器。
 *
 * 核心原则：
 * 1. 403 / 404 绝不能无脑写死为 STALE_URL：必须结合防盗链特征、是否命中缓存以及单次播放会话中是否已经重新解析过综合判定。
 * 2. 区分临时网络问题（超时、DNS、连接重试）、服务端 5xx 与真正下架无源。
 */
object PlaybackFailureClassifier {

    /**
     * 判断 URL 是否带有防盗链/签名时效参数，或属于已知防盗链 CDN。
     */
    fun hasSignatureOrToken(uriStr: String?): Boolean {
        if (uriStr.isNullOrBlank()) return false
        val lower = uriStr.lowercase()
        return lower.contains("auth_key=") ||
            lower.contains("vkey=") ||
            lower.contains("token=") ||
            lower.contains("sign=") ||
            lower.contains("signature=") ||
            lower.contains("expires=") ||
            lower.contains("expire=") ||
            lower.contains("wssecret=") ||
            lower.contains("music.163.com") ||
            lower.contains("y.qq.com") ||
            lower.contains("bilivideo") ||
            lower.contains("hdslb.com")
    }

    /**
     * 将 ExoPlayer 的 PlaybackException 结合上下文深度解包为强类型 ResolveFailureCause。
     *
     * @param error Media3 抛出的 PlaybackException
     * @param currentPlayableUri 当前正在播放的物理直链
     * @param isFromCache 该直链是否取自本地缓存
     * @param alreadyReResolvedInThisAttempt 本次播放尝试中是否已经触发过一次重新解析恢复
     */
    fun classifyPlayerError(
        error: PlaybackException,
        currentPlayableUri: String? = null,
        isFromCache: Boolean = false,
        alreadyReResolvedInThisAttempt: Boolean = false,
    ): ResolveFailureCause {
        val cause = error.cause
        var responseCode: Int? = null
        var isNetworkTimeout = false
        var isDnsOrConnect = false
        var rootCause: Throwable? = cause

        var curr: Throwable? = cause
        var depth = 0
        while (curr != null && depth < 10) {
            if (curr is HttpDataSource.InvalidResponseCodeException) {
                responseCode = curr.responseCode
            }
            if (curr is SocketTimeoutException) {
                isNetworkTimeout = true
            }
            if (curr is UnknownHostException || curr is ConnectException) {
                isDnsOrConnect = true
            }
            rootCause = curr
            curr = curr.cause
            depth++
        }

        val uriDomain = currentPlayableUri?.substringBefore("?")?.substringAfter("://")?.substringBefore("/") ?: "unknown"
        val classifyLog = "[PlaybackClassifier] uriDomain=$uriDomain, responseCode=$responseCode, errorCode=${error.errorCodeName}, isNetworkTimeout=$isNetworkTimeout, isDnsOrConnect=$isDnsOrConnect, isFromCache=$isFromCache"
        android.util.Log.w("PlaybackClassifier", classifyLog)
        try { com.deckmusic.app.util.AppLogCollector.append("PlaybackClassifier", classifyLog) } catch (_: Throwable) {}

        if (isNetworkTimeout) {
            return ResolveFailureCause.NetworkTimeout(error.message)
        }
        if (isDnsOrConnect) {
            return ResolveFailureCause.NetworkTemporary("网络连接失败，请检查网络", rootCause)
        }

        // 检查 HTTP 状态码
        if (responseCode != null) {
            when (responseCode) {
                403 -> {
                    // 规则：403 不能简单等价于 URL 过期
                    // 仅当：尚未重新解析过，且 (来自缓存 或 包含签名防盗链参数)，判定为 STALE_URL
                    val isLikelyStale = !alreadyReResolvedInThisAttempt && (isFromCache || hasSignatureOrToken(currentPlayableUri))
                    return if (isLikelyStale) {
                        ResolveFailureCause.StaleUrl(currentPlayableUri, 403)
                    } else {
                        ResolveFailureCause.HttpForbidden
                    }
                }
                404, 410 -> {
                    val isLikelyStale = !alreadyReResolvedInThisAttempt && (isFromCache || hasSignatureOrToken(currentPlayableUri))
                    return if (isLikelyStale) {
                        ResolveFailureCause.StaleUrl(currentPlayableUri, responseCode)
                    } else {
                        ResolveFailureCause.NotFound
                    }
                }
                429 -> return ResolveFailureCause.RateLimited
                in 500..599 -> return ResolveFailureCause.ServerError(responseCode, error.message)
            }
        }

        // 检查 ExoPlayer 错误码
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                ResolveFailureCause.NetworkTimeout(error.message)
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ->
                ResolveFailureCause.NetworkTemporary("网络连接异常", rootCause)
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> {
                if (!alreadyReResolvedInThisAttempt && (isFromCache || hasSignatureOrToken(currentPlayableUri))) {
                    ResolveFailureCause.StaleUrl(currentPlayableUri, null)
                } else {
                    ResolveFailureCause.Unknown(rootCause ?: error)
                }
            }
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ->
                ResolveFailureCause.DecoderError(error.message, rootCause)
            else -> ResolveFailureCause.Unknown(rootCause ?: error)
        }
    }
}
