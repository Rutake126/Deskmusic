package com.deckmusic.app.service

import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import androidx.media3.common.Player

/**
 * 封装系统 [AudioManager] 音频焦点请求与释放的管理器。
 *
 * 一个 [AudioFocusManager] 实例在生命周期内被某个 [Player] "附着"一次（[attach]），
 * 但只有当 player 真正进入播放意图（`playWhenReady = true`）时才请求
 * `AUDIOFOCUS_GAIN` 类型的音频焦点，避免应用启动阶段抢占系统焦点。当系统通过
 * [AudioManager.OnAudioFocusChangeListener] 报告焦点变化时，本管理器按下列规则
 * 协调播放器的播放/暂停行为：
 *
 * - [AudioManager.AUDIOFOCUS_LOSS]（永久丢失）：调用 [Player.pause]，将
 *   `pausedByTransientLoss` 重置为 `false`，并主动放弃焦点（`abandonAudioFocusRequest`）。
 *   这意味着永久 LOSS 之后即使再次收到 GAIN 也**不会**自动恢复播放。
 * - [AudioManager.AUDIOFOCUS_LOSS_TRANSIENT] 与
 *   [AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK]（短暂丢失）：调用
 *   [Player.pause]，并将 `pausedByTransientLoss` 标记为 `true`，等待后续 GAIN 恢复。
 *   注：本应用对 CAN_DUCK 也按"暂停"处理，而不是降低音量，以提供更可预期的行为。
 * - [AudioManager.AUDIOFOCUS_GAIN]：仅当 `pausedByTransientLoss == true` 时才调用
 *   [Player.play] 恢复播放，并清除该标志；否则忽略。
 *
 * 由于应用 `minSdk = 26`，本管理器仅走 [AudioFocusRequest] 的现代 API 路径。
 *
 * 焦点变化的核心状态机被提取到 [onFocusChange]（`internal`）中，使其可被属性测试
 * 直接驱动而无需真实的 [AudioManager]。
 *
 * Requirements: 9.10, 9.11
 */
class AudioFocusManager(private val audioManager: AudioManager) {

    private var player: Player? = null
    private var request: AudioFocusRequest? = null
    var duckOnTransientLoss: Boolean = false

    /**
     * 仅在因 [AudioManager.AUDIOFOCUS_LOSS_TRANSIENT] / `_CAN_DUCK` 暂停时为 `true`，
     * 用于在后续 [AudioManager.AUDIOFOCUS_GAIN] 时决定是否自动恢复播放。
     */
    private var pausedByTransientLoss: Boolean = false

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        onFocusChange(focusChange)
    }

    private val playerListener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (playWhenReady) {
                requestFocus()
            } else {
                abandonFocus()
            }
        }
    }

    /**
     * 将 [player] 与本管理器绑定，并监听它的播放意图。
     *
     * 如果之前已 `attach` 过其他 player，先调用 [detach] 释放旧焦点，再绑定新 player。
     */
    fun attach(player: Player) {
        // 若已附着到另一个 player，先释放旧焦点，避免泄漏。
        if (this.player != null) {
            detach()
        }
        this.player = player
        player.addListener(playerListener)
    }

    private fun requestFocus() {
        if (request != null) return
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener(focusChangeListener)
            .build()
        this.request = request
        audioManager.requestAudioFocus(request)
    }

    private fun abandonFocus() {
        request?.let { audioManager.abandonAudioFocusRequest(it) }
        request = null
    }

    /**
     * 释放当前持有的音频焦点（如果有），并清空 player 引用。
     */
    fun detach() {
        player?.removeListener(playerListener)
        abandonFocus()
        player = null
        pausedByTransientLoss = false
    }

    /**
     * 处理一次音频焦点变化。
     *
     * 该函数仅依赖当前 `player` 引用与 `pausedByTransientLoss` 标志，不读取
     * [AudioManager] 的任何外部状态，因此可以被属性测试在不构造真实
     * [AudioManager] 的情况下直接驱动。
     */
    internal fun onFocusChange(focusChange: Int) {
        val p = player ?: return
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                p.pause()
                pausedByTransientLoss = false
                // 永久丢失：主动放弃焦点请求，避免日后被动收到 GAIN。
                abandonFocus()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                if (focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK && duckOnTransientLoss) {
                    p.volume = 0.25f
                    pausedByTransientLoss = false
                } else {
                    p.pause()
                    pausedByTransientLoss = true
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                p.volume = 1f
                if (pausedByTransientLoss) {
                    p.play()
                    pausedByTransientLoss = false
                }
            }
            // 其他 focusChange 值忽略
        }
    }
}
