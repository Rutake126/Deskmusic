package com.deckmusic.app.playback.engine

import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import com.deckmusic.app.data.playback.OnlinePrefetchManager
import com.deckmusic.app.data.playback.PlayableMediaItemResolver
import com.deckmusic.app.data.repository.PlaybackSettingsRepository
import com.deckmusic.app.di.IoDispatcher
import com.deckmusic.app.di.MainDispatcher
import com.deckmusic.app.playback.model.PlaybackEvent
import com.deckmusic.app.playback.model.PlaybackPlan
import com.deckmusic.app.playback.model.PlaybackRequest
import com.deckmusic.app.playback.model.PlaybackStatus
import com.deckmusic.app.playback.model.ResolveFailureCause
import com.deckmusic.app.service.PlayerControllerHolder
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaybackEngineImpl @Inject constructor(
    private val controllerHolder: PlayerControllerHolder,
    private val playableResolver: PlayableMediaItemResolver,
    private val prefetchManager: OnlinePrefetchManager,
    private val playbackSettingsRepository: PlaybackSettingsRepository,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    @MainDispatcher private val mainDispatcher: CoroutineDispatcher,
) : PlaybackEngine, Player.Listener {

    companion object {
        private const val TAG = "PlaybackEngine"
    }

    private val engineScope = CoroutineScope(SupervisorJob() + mainDispatcher)
    private val _events = MutableSharedFlow<PlaybackEvent>(extraBufferCapacity = 64)
    override val events: Flow<PlaybackEvent> = _events.asSharedFlow()

    @Volatile
    private var activeRequest: PlaybackRequest? = null

    private var positionPollingJob: Job? = null
    private var fadeJob: Job? = null

    init {
        controllerHolder.addListener(this)
    }

    override suspend fun executePlan(plan: PlaybackPlan) {
        val request = plan.request
        activeRequest = request

        withContext(mainDispatcher) {
            _events.emit(PlaybackEvent.StatusChanged(PlaybackStatus.Resolving))
        }

        // 1. 在 IO 线程异步解析物理直链
        val playableCurrent = withContext(ioDispatcher) {
            try {
                playableResolver.buildPlayableMediaItem(plan.currentSong)
            } catch (t: Throwable) {
                null
            }
        }

        // 2. 校验时序
        if (activeRequest?.requestId != request.requestId || activeRequest?.generation != request.generation) {
            Log.w(TAG, "[DISCARD_STALE_REQUEST] request=$request, active=$activeRequest")
            return
        }

        if (playableCurrent == null || !PlayableMediaItemResolver.isPlayableUri(playableCurrent.localConfiguration?.uri)) {
            Log.e(TAG, "[RESOLVE_FAILURE] song=${plan.currentSong.title}, id=${plan.currentSong.id}")
            _events.emit(
                PlaybackEvent.ResolveFailure(
                    request = request,
                    song = plan.currentSong,
                    cause = ResolveFailureCause.NotFound,
                )
            )
            return
        }

        // 3. 物理装填前夕二次快照校验
        if (activeRequest?.requestId != request.requestId || activeRequest?.generation != request.generation) {
            Log.w(TAG, "[DISCARD_STALE_BEFORE_SET_ITEMS] request=$request")
            return
        }

        val controller = controllerHolder.awaitController()

        // 4. 滑动窗口维护（WindowPolicy）
        val mediaItems = mutableListOf<MediaItem>(playableCurrent)
        if (plan.policy.windowSize > 1 && plan.nextSong != null) {
            val fastNext = withContext(ioDispatcher) {
                playableResolver.getPlayableMediaItemFast(plan.nextSong)
            }
            if (fastNext != null && PlayableMediaItemResolver.isPlayableUri(fastNext.localConfiguration?.uri)) {
                mediaItems.add(fastNext)
            }
        }

        withContext(mainDispatcher) {
            _events.emit(PlaybackEvent.StreamReady(request, plan.currentSong))
            _events.emit(PlaybackEvent.StatusChanged(PlaybackStatus.Preparing))

            controller.setMediaItems(mediaItems, 0, 0L)
            controller.prepare()

            val targetVolume = playbackSettingsRepository.settings.value.volume
            val fadeSeconds = playbackSettingsRepository.settings.value.fadeDurationSeconds
            if (fadeSeconds > 0) {
                controller.volume = 0f
                controller.play()
                fadeIn(controller, targetVolume, fadeSeconds * 1000L)
            } else {
                controller.volume = targetVolume
                controller.play()
            }
        }

        // 5. 后台静默预取下一首
        if (plan.policy.prefetchAhead > 0 && plan.nextSong != null && plan.nextSong.sourcePath.startsWith("online://")) {
            prefetchManager.prefetchNext(
                queue = listOf(plan.currentSong, plan.nextSong),
                currentIndex = 0,
                generation = request.generation,
            ) { _, _ ->
                // 预取完成后如果底层只有一个 item，可以安全追加
                engineScope.launch(mainDispatcher) {
                    if (activeRequest?.requestId == request.requestId && controller.mediaItemCount == 1) {
                        val nextItem = playableResolver.getPlayableMediaItemFast(plan.nextSong)
                        if (nextItem != null && PlayableMediaItemResolver.isPlayableUri(nextItem.localConfiguration?.uri)) {
                            controller.addMediaItem(nextItem)
                        }
                    }
                }
            }
        }
    }

    override suspend fun retryCurrentSource(plan: PlaybackPlan) {
        // 清理缓存后重新解析
        playableResolver.invalidateCache(plan.currentSong.id)
        executePlan(plan)
    }

    override suspend fun play() {
        val controller = controllerHolder.awaitController()
        withContext(mainDispatcher) {
            val targetVolume = playbackSettingsRepository.settings.value.volume
            val fadeSeconds = playbackSettingsRepository.settings.value.fadeDurationSeconds
            if (fadeSeconds > 0) {
                controller.volume = 0f
                controller.play()
                fadeIn(controller, targetVolume, (fadeSeconds * 1000L).coerceAtMost(2500L))
            } else {
                controller.volume = targetVolume
                controller.play()
            }
        }
    }

    override suspend fun pause() {
        val controller = controllerHolder.awaitController()
        withContext(mainDispatcher) {
            val fadeSeconds = playbackSettingsRepository.settings.value.fadeDurationSeconds
            val targetVolume = playbackSettingsRepository.settings.value.volume
            if (fadeSeconds > 0 && controller.isPlaying) {
                val currentVol = controller.volume
                fadeOut(controller, currentVol, (fadeSeconds * 1000L).coerceIn(200L, 1200L))
                controller.pause()
                controller.volume = targetVolume
            } else {
                controller.pause()
            }
        }
    }

    override suspend fun seekTo(positionMs: Long) {
        val controller = controllerHolder.awaitController()
        withContext(mainDispatcher) {
            controller.seekTo(positionMs)
        }
    }

    override suspend fun stop() {
        fadeJob?.cancel()
        val controller = controllerHolder.awaitController()
        withContext(mainDispatcher) {
            controller.stop()
            stopPositionPolling()
            _events.emit(PlaybackEvent.StatusChanged(PlaybackStatus.Stopped))
        }
    }

    override suspend fun setVolume(volume: Float) {
        fadeJob?.cancel()
        val controller = controllerHolder.awaitController()
        withContext(mainDispatcher) {
            controller.volume = volume.coerceIn(0.0f, 1.0f)
        }
    }

    private fun fadeIn(controller: Player, targetVolume: Float, durationMs: Long) {
        fadeJob?.cancel()
        if (durationMs <= 0L || targetVolume <= 0f) {
            controller.volume = targetVolume
            return
        }
        fadeJob = engineScope.launch(mainDispatcher) {
            controller.volume = 0f
            val steps = (durationMs / 40L).coerceIn(5L, 80L)
            val stepDelay = durationMs / steps
            for (i in 1..steps) {
                delay(stepDelay)
                if (!isActive) break
                val fraction = i.toFloat() / steps
                controller.volume = (targetVolume * fraction).coerceIn(0f, 1f)
            }
            controller.volume = targetVolume
        }
    }

    private suspend fun fadeOut(controller: Player, currentVolume: Float, durationMs: Long) {
        fadeJob?.cancel()
        if (durationMs <= 0L || currentVolume <= 0f) {
            return
        }
        val steps = (durationMs / 40L).coerceIn(5L, 30L)
        val stepDelay = durationMs / steps
        for (i in 1..steps) {
            delay(stepDelay)
            val fraction = 1f - (i.toFloat() / steps)
            controller.volume = (currentVolume * fraction).coerceIn(0f, 1f)
        }
        controller.volume = 0f
    }

    // region ExoPlayer Listener Callbacks

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        engineScope.launch {
            _events.emit(PlaybackEvent.IsPlayingChanged(isPlaying))
            if (isPlaying) {
                _events.emit(PlaybackEvent.StatusChanged(PlaybackStatus.Playing))
                startPositionPolling()
            } else {
                stopPositionPolling()
                val controller = controllerHolder.controller
                val state = controller?.playbackState ?: Player.STATE_IDLE
                if (state == Player.STATE_READY) {
                    _events.emit(PlaybackEvent.StatusChanged(PlaybackStatus.Paused))
                }
            }
        }
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        engineScope.launch {
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    _events.emit(PlaybackEvent.StatusChanged(PlaybackStatus.Buffering))
                }
                Player.STATE_READY -> {
                    val controller = controllerHolder.controller
                    val isPlaying = controller?.isPlaying == true
                    val duration = controller?.duration?.coerceAtLeast(0L) ?: 0L
                    if (duration > 0L) {
                        _events.emit(PlaybackEvent.PhysicalDurationDiscovered(duration))
                    }
                    _events.emit(PlaybackEvent.StatusChanged(if (isPlaying) PlaybackStatus.Playing else PlaybackStatus.Paused))
                }
                Player.STATE_ENDED -> {
                    _events.emit(PlaybackEvent.StatusChanged(PlaybackStatus.Switching))
                }
                Player.STATE_IDLE -> {
                    // Controller 正常闲置
                }
            }
        }
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        engineScope.launch {
            _events.emit(PlaybackEvent.TrackTransitioned(mediaItem?.mediaId))
        }
    }

    override fun onPlayerError(error: PlaybackException) {
        Log.e(TAG, "[EXOPLAYER_ERROR] code=${error.errorCodeName}, msg=${error.message}", error)
        engineScope.launch {
            _events.emit(PlaybackEvent.FatalPlayerError(error.errorCode, error.message ?: "Player error"))
        }
    }

    // endregion

    private fun startPositionPolling() {
        stopPositionPolling()
        positionPollingJob = engineScope.launch {
            while (isActive) {
                val c = controllerHolder.controller
                if (c != null && c.isConnected && c.isPlaying) {
                    val pos = c.currentPosition.coerceAtLeast(0L)
                    val buffered = c.bufferedPosition.coerceAtLeast(0L)
                    _events.emit(PlaybackEvent.PhysicalPositionUpdated(pos, buffered))
                }
                delay(800)
            }
        }
    }

    private fun stopPositionPolling() {
        positionPollingJob?.cancel()
        positionPollingJob = null
    }
}
