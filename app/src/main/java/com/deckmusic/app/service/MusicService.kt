package com.deckmusic.app.service

import android.content.Context
import android.media.AudioManager
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.deckmusic.app.data.repository.PlaybackSettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 后台音乐播放前台服务，基于 Media3 的 [MediaSessionService]。
 *
 * 该服务承载应用唯一的 [ExoPlayer] 实例与对应的 [MediaSession]，并通过
 * [MediaSession] 暴露给同进程或跨进程的 `MediaController`（参见
 * `PlayerControllerHolder`）。
 *
 * 生命周期与协作组件：
 * - 在 [onCreate] 中：构造 [ExoPlayer]（`USAGE_MEDIA` + `CONTENT_TYPE_MUSIC`，
 *   显式 `handleAudioFocus = false`，因为焦点由 [AudioFocusManager] 管理），
 *   构造 [MediaSession]，注册 [BecomingNoisyReceiver]（耳机/蓝牙断开时暂停），
 *   并把 [AudioFocusManager] 附着到 [ExoPlayer]。
 * - 在 [onGetSession] 中：直接返回当前 session；本服务支持单 session，对所有
 *   `MediaController.ControllerInfo` 都返回同一个实例。
 * - 在 [onDestroy] 中：按相反顺序释放资源——反注册 receiver、`detach` 焦点、
 *   `release` session 与 player——最后调用 `super.onDestroy()`。
 *
 * 关于 `registerReceiver` 的安全标志：
 * - [android.media.AudioManager.ACTION_AUDIO_BECOMING_NOISY] 是受保护的系统广播，
 *   只有系统能发送，因此即使在 Android 13+ 把 receiver 标记为
 *   `RECEIVER_NOT_EXPORTED` 也是安全的。本类使用
 *   [ContextCompat.registerReceiver] 一次性兼容所有 API 级别。
 *
 * Requirements: 9.1, 9.2, 9.3, 9.4, 9.12
 */
@AndroidEntryPoint
class MusicService : MediaSessionService() {
    @Inject lateinit var playbackSettingsRepository: PlaybackSettingsRepository

    private lateinit var player: ExoPlayer
    private lateinit var session: MediaSession
    private lateinit var audioFocus: AudioFocusManager
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /**
     * 在 [BecomingNoisyReceiver] 触发时安全地暂停播放。
     *
     * 使用反射友好的 `::player.isInitialized` 守卫，避免在 [onCreate] 完成
     * 之前若 receiver 因任何原因被触发时抛出 `UninitializedPropertyAccessException`。
     */
    private val noisyReceiver = BecomingNoisyReceiver {
        if (::player.isInitialized) {
            player.pause()
        }
    }

    override fun onCreate() {
        super.onCreate()

        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        // handleAudioFocus = false：我们通过自定义 AudioFocusManager 管理焦点，
        // 让 ExoPlayer 不要再独立请求焦点，避免双重申请与状态分歧。
        player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ false)
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_ALL
            }

        session = MediaSession.Builder(this, player).build()

        ContextCompat.registerReceiver(
            this,
            noisyReceiver,
            BecomingNoisyReceiver.INTENT_FILTER,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        audioFocus = AudioFocusManager(getSystemService(Context.AUDIO_SERVICE) as AudioManager)
        audioFocus.attach(player)
        serviceScope.launch {
            playbackSettingsRepository.settings.collect {
                audioFocus.duckOnTransientLoss = it.duckOnTransientLoss
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        // 按相反顺序释放资源；任何一步失败都不应阻止其他步骤执行。
        runCatching { unregisterReceiver(noisyReceiver) }
        if (::audioFocus.isInitialized) {
            audioFocus.detach()
        }
        if (::session.isInitialized) {
            session.release()
        }
        if (::player.isInitialized) {
            player.release()
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private companion object {
        @Suppress("unused")
        private const val TAG = "MusicService"
    }
}
