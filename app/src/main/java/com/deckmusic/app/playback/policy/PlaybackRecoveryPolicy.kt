package com.deckmusic.app.playback.policy

import com.deckmusic.app.data.model.Song
import com.deckmusic.app.playback.model.RecoveryAction
import com.deckmusic.app.playback.model.ResolveFailureCause

/**
 * 播放容灾与自动降级决策引擎 (v2.3 规范)。
 *
 * 核心指标：
 * - 连续跳过失败计数器 (consecutiveSkips)；达到熔断阈值 [maxConsecutiveSkips] (5次) 时触发 CIRCUIT_BREAK。
 * - 分级评估策略：403 清缓存重试 -> 404/429/无版权 换源 -> 超时有限重试 -> 自动跳过并弱提示 -> 熔断。
 */
class PlaybackRecoveryPolicy(
    val maxConsecutiveSkips: Int = 5,
) {
    private var consecutiveSkips: Int = 0
    private var retryCountForCurrentSong: Int = 0
    private var reResolveCountForCurrentSong: Int = 0
    private var lastFailedSongId: Long? = null

    val currentSkips: Int get() = consecutiveSkips

    /**
     * 当曲目解析或播放成功时调用，重置熔断与失败计数器。
     */
    fun onPlaybackSuccess(songId: Long) {
        consecutiveSkips = 0
        retryCountForCurrentSong = 0
        reResolveCountForCurrentSong = 0
        lastFailedSongId = null
    }

    /**
     * 评估失败原因并决定下一步的恢复动作。
     *
     * 核心规则：
     * 1. [ResolveFailureCause.StaleUrl] 最多只允许重新解析恢复 1 次。新 URL 若依然失败，坚决停止恢复，避免死循环。
     * 2. 临时网络抖动 [ResolveFailureCause.NetworkTemporary] / [ResolveFailureCause.NetworkTimeout] 最多允许短暂重试 1 次。
     * 3. 明确无源 [ResolveFailureCause.NotFound] / [ResolveFailureCause.NoCopyright] 直接跳过，不盲目重试。
     */
    fun evaluate(song: Song, cause: ResolveFailureCause): RecoveryDecision {
        if (lastFailedSongId != song.id) {
            lastFailedSongId = song.id
            retryCountForCurrentSong = 0
            reResolveCountForCurrentSong = 0
        }

        // 检查熔断条件
        if (consecutiveSkips >= maxConsecutiveSkips) {
            return RecoveryDecision(
                action = RecoveryAction.CIRCUIT_BREAK,
                hintMessage = "连续多次播放失败，已暂停播放，请检查网络或点击重试",
                consecutiveSkips = consecutiveSkips,
            )
        }

        return when (cause) {
            is ResolveFailureCause.StaleUrl -> {
                if (reResolveCountForCurrentSong == 0) {
                    reResolveCountForCurrentSong++
                    RecoveryDecision(
                        action = RecoveryAction.RETRY_SAME_SOURCE,
                        consecutiveSkips = consecutiveSkips,
                    )
                } else {
                    markSkipAndDecide(song, "《${song.title}》音源链接已失效，已自动为您跳过")
                }
            }

            is ResolveFailureCause.HttpForbidden -> {
                if (retryCountForCurrentSong == 0) {
                    retryCountForCurrentSong++
                    RecoveryDecision(
                        action = RecoveryAction.RETRY_SAME_SOURCE,
                        consecutiveSkips = consecutiveSkips,
                    )
                } else {
                    markSkipAndDecide(song, "《${song.title}》音源链接已失效，已自动为您跳过")
                }
            }

            is ResolveFailureCause.NetworkTimeout,
            is ResolveFailureCause.NetworkTemporary -> {
                if (retryCountForCurrentSong == 0) {
                    retryCountForCurrentSong++
                    RecoveryDecision(
                        action = RecoveryAction.RETRY_SAME_SOURCE,
                        consecutiveSkips = consecutiveSkips,
                    )
                } else {
                    markSkipAndDecide(song, "《${song.title}》网络连接异常，已为您跳过")
                }
            }

            is ResolveFailureCause.ServerError -> {
                if (retryCountForCurrentSong == 0) {
                    retryCountForCurrentSong++
                    RecoveryDecision(
                        action = RecoveryAction.RETRY_SAME_SOURCE,
                        consecutiveSkips = consecutiveSkips,
                    )
                } else {
                    markSkipAndDecide(song, "《${song.title}》音源服务器异常，已为您跳过")
                }
            }

            is ResolveFailureCause.RateLimited,
            is ResolveFailureCause.NotFound,
            is ResolveFailureCause.NoCopyright -> {
                if (retryCountForCurrentSong == 0) {
                    retryCountForCurrentSong++
                    RecoveryDecision(
                        action = RecoveryAction.SWITCH_PROVIDER,
                        consecutiveSkips = consecutiveSkips,
                    )
                } else {
                    markSkipAndDecide(song, "《${song.title}》暂无可用音源，已为您跳过")
                }
            }

            is ResolveFailureCause.PlaybackUnavailable -> {
                if (retryCountForCurrentSong == 0) {
                    retryCountForCurrentSong++
                    RecoveryDecision(
                        action = RecoveryAction.SWITCH_PROVIDER,
                        consecutiveSkips = consecutiveSkips,
                    )
                } else {
                    markSkipAndDecide(song, "《${song.title}》当前音源暂不可播，已为您跳过")
                }
            }

            is ResolveFailureCause.DecoderError -> {
                markSkipAndDecide(song, "《${song.title}》音频格式不支持，已为您跳过")
            }

            is ResolveFailureCause.Unknown -> {
                markSkipAndDecide(song, "《${song.title}》播放异常，已为您跳过")
            }
        }
    }


    /**
     * 记录跳过并检查是否达到熔断。
     */
    private fun markSkipAndDecide(song: Song, hint: String): RecoveryDecision {
        consecutiveSkips++
        if (consecutiveSkips >= maxConsecutiveSkips) {
            return RecoveryDecision(
                action = RecoveryAction.CIRCUIT_BREAK,
                hintMessage = "连续 ${consecutiveSkips} 首曲目无法播放，已停止切歌以保护网络与电量",
                consecutiveSkips = consecutiveSkips,
            )
        }
        return RecoveryDecision(
            action = RecoveryAction.SKIP_TO_NEXT,
            hintMessage = hint,
            consecutiveSkips = consecutiveSkips,
        )
    }

    fun reset() {
        consecutiveSkips = 0
        retryCountForCurrentSong = 0
        reResolveCountForCurrentSong = 0
        lastFailedSongId = null
    }
}

data class RecoveryDecision(
    val action: RecoveryAction,
    val hintMessage: String? = null,
    val consecutiveSkips: Int = 0,
)
