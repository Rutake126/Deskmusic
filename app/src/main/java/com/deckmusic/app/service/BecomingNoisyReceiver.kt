package com.deckmusic.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager

/**
 * 监听 [AudioManager.ACTION_AUDIO_BECOMING_NOISY] 广播的 BroadcastReceiver。
 *
 * 当用户拔出耳机或断开蓝牙音频设备时，系统会发送此广播，提示音频即将通过外放
 * 公开播放（"becoming noisy"）。本 Receiver 会在收到该广播时调用 [onNoisy]
 * 回调，调用方应据此暂停播放，以避免在公共场合突然外放。
 *
 * 契约：
 * - [onReceive] 仅在 intent action 为 [AudioManager.ACTION_AUDIO_BECOMING_NOISY]
 *   时触发 [onNoisy]，其他 action 一律忽略。
 * - 本 Receiver 不持有任何 Context；其生命周期由调用方（[MusicService]）通过
 *   `registerReceiver` / `unregisterReceiver` 管理。
 * - [INTENT_FILTER] 是注册时使用的标准 IntentFilter，调用方可直接复用。
 *
 * 典型用法（参见 Task 7.3 中的 MusicService）：
 * ```
 * private val noisyReceiver = BecomingNoisyReceiver { player.pause() }
 *
 * override fun onCreate() {
 *     super.onCreate()
 *     registerReceiver(noisyReceiver, BecomingNoisyReceiver.INTENT_FILTER)
 * }
 *
 * override fun onDestroy() {
 *     unregisterReceiver(noisyReceiver)
 *     super.onDestroy()
 * }
 * ```
 *
 * Requirements: 9.9
 */
class BecomingNoisyReceiver(private val onNoisy: () -> Unit) : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
            onNoisy()
        }
    }

    companion object {
        /** 标准 IntentFilter，匹配 [AudioManager.ACTION_AUDIO_BECOMING_NOISY]。 */
        val INTENT_FILTER: IntentFilter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
    }
}
