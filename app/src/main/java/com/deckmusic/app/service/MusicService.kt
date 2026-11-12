package com.deckmusic.app.service

import android.content.Context
import android.media.AudioManager
import android.util.Log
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
    @Inject lateinit var coordinator: com.deckmusic.app.playback.coordinator.PlaybackCoordinator
    @Inject lateinit var audioFocusManager: AudioFocusManager

    private lateinit var player: ExoPlayer
    private lateinit var session: MediaSession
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

        val baseHttpDataSourceFactory = androidx.media3.datasource.DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15000)
            .setReadTimeoutMs(15000)
            .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")

        val customHeaderHttpFactory = androidx.media3.datasource.DataSource.Factory {
            val httpDataSource = baseHttpDataSourceFactory.createDataSource()
            object : androidx.media3.datasource.HttpDataSource by httpDataSource {
                override fun open(dataSpec: androidx.media3.datasource.DataSpec): Long {
                    val uriStr = dataSpec.uri.toString().lowercase()
                    val host = dataSpec.uri.host?.lowercase().orEmpty()
                    val modifiedSpec = if (uriStr.contains("bili") || uriStr.contains("hdslb") || uriStr.contains("bilivideo")) {
                        val headers = dataSpec.httpRequestHeaders.toMutableMap()
                        headers["Referer"] = "https://www.bilibili.com/"
                        headers["User-Agent"] = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
                        dataSpec.buildUpon().setHttpRequestHeaders(headers).build()
                    } else if (host.contains("stream.qqmusic.qq.com") || host.contains("music.tc.qq.com") || host.contains("aqqmusic.tc.qq.com")) {
                        // QQ 音乐音频流 CDN：移除可能触发防盗链 403 的 Referer，保证 Range 分片请求正常通过
                        val headers = dataSpec.httpRequestHeaders.toMutableMap()
                        headers.remove("Referer")
                        headers["User-Agent"] = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
                        dataSpec.buildUpon().setHttpRequestHeaders(headers).build()
                    } else if (uriStr.contains("qq.com")) {
                        val headers = dataSpec.httpRequestHeaders.toMutableMap()
                        headers["Referer"] = "https://y.qq.com/"
                        dataSpec.buildUpon().setHttpRequestHeaders(headers).build()
                    } else {
                        dataSpec
                    }
                    val rangeHeader = modifiedSpec.httpRequestHeaders["Range"] ?: "none"
                    val reqLog = "[ExoPlayerHttp][OPEN] host=$host, scheme=${dataSpec.uri.scheme}, range=$rangeHeader"
                    Log.d("MusicService", reqLog)
                    try {
                        val bytes = httpDataSource.open(modifiedSpec)
                        val respCode = httpDataSource.responseCode
                        val contentType = httpDataSource.responseHeaders["Content-Type"]?.firstOrNull()
                        val successLog = "[ExoPlayerHttp][SUCCESS] host=$host, respCode=$respCode, contentType=$contentType, bytes=$bytes"
                        Log.i("MusicService", successLog)
                        try { com.deckmusic.app.util.AppLogCollector.append("ExoPlayerHttp", successLog) } catch (_: Throwable) {}
                        return bytes
                    } catch (e: Exception) {
                        val respCode = if (e is androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) e.responseCode else -1
                        val failLog = "[ExoPlayerHttp][FAIL] host=$host, respCode=$respCode, err=${e.message}"
                        Log.e("MusicService", failLog, e)
                        try { com.deckmusic.app.util.AppLogCollector.append("ExoPlayerHttp", failLog) } catch (_: Throwable) {}
                        throw e
                    }
                }
            }
        }

        val dataSourceFactory = androidx.media3.datasource.DefaultDataSource.Factory(this, customHeaderHttpFactory)
        val mediaSourceFactory = androidx.media3.exoplayer.source.DefaultMediaSourceFactory(dataSourceFactory)

        // handleAudioFocus = false：我们通过自定义 AudioFocusManager 管理焦点，
        // 让 ExoPlayer 不要再独立请求焦点，避免双重申请与状态分歧。
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ false)
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_ALL
                addListener(object : Player.Listener {
                    override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
                        logServiceSnapshot("MusicService.onMediaItemTransition(reason=$reason)")
                    }
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        logServiceSnapshot("MusicService.onPlaybackStateChanged(state=$playbackState)")
                    }
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        logServiceSnapshot("MusicService.onIsPlayingChanged(isPlaying=$isPlaying)")
                    }
                    override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                        android.util.Log.e("MusicService", "[PLAY_SYNC_DEBUG] [MusicService.ExoPlayer error]: ${error.errorCodeName}, message: ${error.message}", error)
                        logServiceSnapshot("MusicService.onPlayerError(${error.errorCodeName})")
                    }
                })
            }

        val sessionActivityPendingIntent = android.app.PendingIntent.getActivity(
            this,
            0,
            android.content.Intent(this, com.deckmusic.app.MainActivity::class.java).apply {
                flags = android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
        )

        session = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityPendingIntent)
            .setCallback(object : MediaSession.Callback {
                override fun onPlayerCommandRequest(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    playerCommand: Int,
                ): Int {
                    when (playerCommand) {
                        Player.COMMAND_SEEK_TO_PREVIOUS,
                        Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> {
                            coordinator.handleIntent(com.deckmusic.app.playback.model.PlaybackIntent.Previous)
                            return androidx.media3.session.SessionResult.RESULT_INFO_SKIPPED
                        }
                        Player.COMMAND_SEEK_TO_NEXT,
                        Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> {
                            coordinator.handleIntent(com.deckmusic.app.playback.model.PlaybackIntent.Next)
                            return androidx.media3.session.SessionResult.RESULT_INFO_SKIPPED
                        }
                    }
                    return super.onPlayerCommandRequest(session, controller, playerCommand)
                }
            })
            .build()

        ContextCompat.registerReceiver(
            this,
            noisyReceiver,
            BecomingNoisyReceiver.INTENT_FILTER,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        audioFocusManager.attach(player)
        serviceScope.launch {
            playbackSettingsRepository.settings.collect {
                audioFocusManager.duckOnTransientLoss = it.duckOnTransientLoss
            }
        }

        val themeSettingsStore = com.deckmusic.app.ui.theme.ThemeSettingsStore(this)
        val defaultNotificationProvider = androidx.media3.session.DefaultMediaNotificationProvider.Builder(this).build()
        val customNotificationProvider = object : androidx.media3.session.MediaNotification.Provider {
            override fun createNotification(
                mediaSession: MediaSession,
                customLayout: com.google.common.collect.ImmutableList<androidx.media3.session.CommandButton>,
                actionFactory: androidx.media3.session.MediaNotification.ActionFactory,
                onNotificationChangedCallback: androidx.media3.session.MediaNotification.Provider.Callback,
            ): androidx.media3.session.MediaNotification {
                val mediaNotification = defaultNotificationProvider.createNotification(
                    mediaSession,
                    customLayout,
                    actionFactory,
                    onNotificationChangedCallback,
                )
                val notification = mediaNotification.notification
                val themeSettings = themeSettingsStore.settings.value

                // 绑定点击通知卡片/封面进入软件的意图
                if (notification.contentIntent == null && mediaSession.sessionActivity != null) {
                    notification.contentIntent = mediaSession.sessionActivity
                }

                // 1. 锁屏播放控制：根据设置决定锁屏媒体通知可见性
                notification.visibility = if (themeSettings.lockScreenEnabled) {
                    androidx.core.app.NotificationCompat.VISIBILITY_PUBLIC
                } else {
                    androidx.core.app.NotificationCompat.VISIBILITY_SECRET
                }

                // 2. 通知栏样式：精简版仅显示中心播放/暂停控件
                if (themeSettings.notificationStyle == com.deckmusic.app.ui.theme.NotificationBarStyle.COMPACT) {
                    notification.extras?.putIntArray(
                        android.app.Notification.EXTRA_COMPACT_ACTIONS,
                        intArrayOf(1),
                    )
                }

                return mediaNotification
            }

            override fun handleCustomCommand(
                session: MediaSession,
                action: String,
                extras: android.os.Bundle,
            ): Boolean {
                return defaultNotificationProvider.handleCustomCommand(session, action, extras)
            }
        }
        setMediaNotificationProvider(customNotificationProvider)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        // 按相反顺序释放资源；任何一步失败都不应阻止其他步骤执行。
        runCatching { unregisterReceiver(noisyReceiver) }
        if (::audioFocusManager.isInitialized) {
            audioFocusManager.detach()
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

    private fun logServiceSnapshot(reason: String) {
        val p = if (::player.isInitialized) player else null
        val item = p?.currentMediaItem
        val metadata = item?.mediaMetadata
        val sessionItem = if (::session.isInitialized) session.player.currentMediaItem else null
        val sessionMetadata = sessionItem?.mediaMetadata

        val log = buildString {
            appendLine("[PLAY_SYNC_SNAPSHOT] [SERVICE]")
            appendLine("reason=$reason")
            appendLine("uiCurrentSong=N/A (Managed by PlaybackCoordinator; see player.currentMediaItem below)")
            appendLine("currentTargetSongId=N/A (Managed by PlaybackCoordinator)")
            appendLine("generation=N/A (Managed by PlaybackCoordinator)")
            appendLine()
            appendLine("player.currentMediaItem=$item")
            appendLine("player.currentMediaItem.mediaId=${item?.mediaId}")
            appendLine("player.currentMediaItem.mediaMetadata.title=${metadata?.title}")
            appendLine("player.currentMediaItem.mediaMetadata.artist=${metadata?.artist}")
            appendLine("player.currentMediaItemIndex=${p?.currentMediaItemIndex}")
            appendLine()
            appendLine("player.playbackState=${p?.playbackState}")
            appendLine("player.isPlaying=${p?.isPlaying}")
            appendLine("player.playWhenReady=${p?.playWhenReady}")
            appendLine()
            appendLine("mediaSession.player.currentMediaItem=$sessionItem")
            appendLine("mediaSession.player.currentMediaItem.mediaId=${sessionItem?.mediaId}")
            appendLine("mediaSession.player.currentMediaItem.mediaMetadata.title=${sessionMetadata?.title}")
            appendLine("mediaSession.player.currentMediaItem.mediaMetadata.artist=${sessionMetadata?.artist}")
        }
        android.util.Log.d(TAG, log)
        com.deckmusic.app.util.AppLogCollector.append(TAG, log)
    }

    private companion object {
        private const val TAG = "MusicService"
    }
}
