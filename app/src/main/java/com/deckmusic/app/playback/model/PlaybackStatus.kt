package com.deckmusic.app.playback.model

import android.util.Log

/**
 * 播放核心有限状态机（PlaybackStatus FSM）原子状态定义 (v2.3 规范)。
 *
 * 严格语义定义：
 * - Idle: 从未加载任何曲目或播放现场已彻底被用户清空
 * - Resolving: 正异步解析当前曲目的物理直链（本地校验或网络抓取）
 * - Preparing: 物理直链已喂入底层播放器，正在缓冲首帧与初始化解码器
 * - Playing: 硬件解码输出正常出声，处于活跃渲染态
 * - Paused: 播放位置保留，音频输出暂停
 * - Buffering: 播放中因网络抖动产生的临时欠载挂起
 * - Switching: 自然流转到达曲目末尾，滑动窗口正进行物理槽位平移与下一首装填
 * - Recovering: 正在执行分级降级策略（重试同一源、切换备用 Provider、自动跳过）
 * - Error: 连续失败达到阈值触发熔断，播放器挂起并等待用户介入
 * - Completed: 非循环模式下整条业务队列最后一首自然播完
 * - Stopped: 用户主动停止或前台服务解绑；保留历史曲目现场但释放物理音频槽位
 */
enum class PlaybackStatus {
    Idle,
    Resolving,
    Preparing,
    Playing,
    Paused,
    Buffering,
    Switching,
    Recovering,
    Error,
    Completed,
    Stopped;

    val isTerminal: Boolean
        get() = this == Error || this == Completed || this == Stopped || this == Idle

    val isActivelyPlaying: Boolean
        get() = this == Playing
}

/**
 * 状态机转移触发事件类型抽象，用于合法状态转移表校验。
 */
sealed interface TransitionTrigger {
    data class Intent(val name: String) : TransitionTrigger
    data class Event(val name: String) : TransitionTrigger
    data class Action(val action: RecoveryAction) : TransitionTrigger
    data object StopOrDestroy : TransitionTrigger
}

/**
 * 严格合法状态转移表校验器 (Formal Transition Table Validator)。
 * 严禁任何表外转移。
 */
object PlaybackTransitionValidator {
    private const val TAG = "PlaybackFSM"

    /**
     * 校验从 [from] 迁移到 [to] 是否合法。
     *
     * 合法转移边清单：
     * Idle       -> Resolving, Idle
     * Resolving  -> Preparing, Recovering, Idle, Stopped
     * Preparing  -> Playing, Paused, Recovering, Stopped, Idle
     * Playing    -> Paused, Buffering, Switching, Recovering, Stopped, Idle
     * Paused     -> Playing, Switching, Stopped, Idle, Resolving
     * Buffering  -> Playing, Recovering, Paused, Stopped, Idle
     * Switching  -> Resolving, Stopped, Idle
     * Recovering -> Resolving, Switching, Error, Stopped, Idle
     * Error      -> Resolving, Idle, Stopped
     * Stopped    -> Resolving, Idle
     * Completed  -> Resolving, Idle, Stopped
     * 任意状态   -> Stopped, Idle
     */
    fun isValid(from: PlaybackStatus, to: PlaybackStatus): Boolean {
        if (from == to) return true
        if (to == PlaybackStatus.Stopped || to == PlaybackStatus.Idle) return true

        return when (from) {
            PlaybackStatus.Idle -> to == PlaybackStatus.Resolving
            PlaybackStatus.Resolving -> to == PlaybackStatus.Preparing || to == PlaybackStatus.Recovering || to == PlaybackStatus.Error || to == PlaybackStatus.Switching
            PlaybackStatus.Preparing -> to == PlaybackStatus.Playing || to == PlaybackStatus.Paused || to == PlaybackStatus.Buffering || to == PlaybackStatus.Recovering || to == PlaybackStatus.Resolving || to == PlaybackStatus.Switching
            PlaybackStatus.Playing -> to == PlaybackStatus.Paused || to == PlaybackStatus.Buffering || to == PlaybackStatus.Switching || to == PlaybackStatus.Recovering
            PlaybackStatus.Paused -> to == PlaybackStatus.Playing || to == PlaybackStatus.Switching || to == PlaybackStatus.Resolving
            PlaybackStatus.Buffering -> to == PlaybackStatus.Playing || to == PlaybackStatus.Recovering || to == PlaybackStatus.Paused || to == PlaybackStatus.Switching || to == PlaybackStatus.Resolving
            PlaybackStatus.Switching -> to == PlaybackStatus.Resolving
            PlaybackStatus.Recovering -> to == PlaybackStatus.Resolving || to == PlaybackStatus.Switching || to == PlaybackStatus.Error
            PlaybackStatus.Error -> to == PlaybackStatus.Resolving
            PlaybackStatus.Stopped -> to == PlaybackStatus.Resolving
            PlaybackStatus.Completed -> to == PlaybackStatus.Resolving
        }
    }

    /**
     * 执行带日志记录的安全转移校验。如果不合法，记录结构化错误日志并返回 false。
     */
    fun validateAndLog(from: PlaybackStatus, to: PlaybackStatus, reason: String? = null): Boolean {
        val valid = isValid(from, to)
        if (!valid) {
            val msg = "[PlaybackFSM][ILLEGAL_TRANSITION] Blocked transition from $from to $to. Reason: $reason"
            Log.e(TAG, msg)
            try {
                com.deckmusic.app.util.AppLogCollector.append(TAG, msg)
            } catch (_: Throwable) {}
        }
        return valid
    }
}
