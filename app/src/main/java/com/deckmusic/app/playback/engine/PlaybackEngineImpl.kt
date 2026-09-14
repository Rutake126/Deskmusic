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

    @Volatile
    private var currentPlayableUri: String? = null

    @Volatile
    private var currentBusinessStatus: PlaybackStatus = PlaybackStatus.Idle

    @Volatile
    private var lastExecutedRequestId: Long = -1L

    private var positionPollingJob: Job? = null
    private var fadeJob: Job? = null

    init {
        controllerHolder.addListener(this)
    }

    private fun logPlayerOp(operation: String, controller: Player?) {
        val req = activeRequest
        val currentItem = controller?.currentMediaItem
        val index = controller?.currentMediaItemIndex ?: -1
        val count = controller?.mediaItemCount ?: 0
        val state = controller?.playbackState ?: 0
        val isPlaying = controller?.isPlaying ?: false
        val playWhenReady = controller?.playWhenReady ?: false
        val msg = "[PLAYER_OP] op=$operation item=${currentItem?.mediaId}:${currentItem?.mediaMetadata?.title} idx=$index cnt=$count state=$state isPlaying=$isPlaying pwr=$playWhenReady targetSongId=${req?.targetSongId} reqId=${req?.requestId} gen=${req?.generation}"
        Log.d(TAG, msg)
        try {
            com.deckmusic.app.util.AppLogCollector.append(TAG, msg)
        } catch (_: Throwable) {}
    }

    override suspend fun executePlan(plan: PlaybackPlan) {
        stopPositionPolling()
        val request = plan.request

        // 幂等性校验：如果该 request 已经成功执行过物理播放器装填，严禁重复执行
        if (request.requestId == lastExecutedRequestId && request.requestId != 0L) {
            val abortMsg = "[EXECUTE_PLAN_ABORT] Duplicate execution for requestId=${request.requestId} song=${plan.currentSong.title}(id=${plan.currentSong.id}) gen=${request.generation}"
            Log.w(TAG, abortMsg)
            try { com.deckmusic.app.util.AppLogCollector.append(TAG, abortMsg) } catch (_: Throwable) {}
            return
        }

        activeRequest = request

        val controller = controllerHolder.awaitController()
        val startMsg = "[EXECUTE_PLAN_START] song=${plan.currentSong.title}(id=${plan.currentSong.id}) reqId=${request.requestId} gen=${request.generation} item=${controller.currentMediaItem?.mediaId} state=${controller.playbackState} isPlaying=${controller.isPlaying} pwr=${controller.playWhenReady}"
        Log.i(TAG, startMsg)
        try { com.deckmusic.app.util.AppLogCollector.append(TAG, startMsg) } catch (_: Throwable) {}

        withContext(mainDispatcher) {
            if (controller.isPlaying || controller.playWhenReady) {
                logPlayerOp("pause(executePlan_preempt)", controller)
                controller.pause()
            }
            currentBusinessStatus = PlaybackStatus.Resolving
            _events.emit(PlaybackEvent.IsPlayingChanged(false))
            _events.emit(PlaybackEvent.StatusChanged(PlaybackStatus.Resolving, request.generation))
        }

        // 1. 在 IO 线程异步解析物理直链
        val (playableCurrent, resolveResult) = withContext(ioDispatcher) {
            try {
                playableResolver.buildPlayableMediaItemWithResult(plan.currentSong, caller = "PLAYBACK")
            } catch (t: Throwable) {
                Pair(null, com.deckmusic.app.data.playback.ResolveResult.Failed(t.message ?: "Unknown error", t))
            }
        }

        // 2. 校验时序
        if (activeRequest?.requestId != request.requestId || activeRequest?.generation != request.generation) {
            val staleMsg = "[EXECUTE_PLAN_STALE] After resolve: request=$request, active=$activeRequest"
            Log.w(TAG, staleMsg)
            try { com.deckmusic.app.util.AppLogCollector.append(TAG, staleMsg) } catch (_: Throwable) {}
            return
        }

        if (playableCurrent == null || !PlayableMediaItemResolver.isPlayableUri(playableCurrent.localConfiguration?.uri)) {
            val failureCause = when (resolveResult) {
                is com.deckmusic.app.data.playback.ResolveResult.NoSource -> ResolveFailureCause.NotFound
                is com.deckmusic.app.data.playback.ResolveResult.TemporaryFailure -> {
                    val rootCause = resolveResult.cause
                    val isRealNetwork = rootCause is java.io.IOException ||
                        rootCause is java.net.SocketTimeoutException ||
                        rootCause is java.net.UnknownHostException ||
                        rootCause is java.net.ConnectException
                    if (isRealNetwork) {
                        ResolveFailureCause.NetworkTemporary(resolveResult.message, rootCause)
                    } else {
                        // 业务层直链未返回/VKey无PURL等，绝不能伪造为网络连接异常！
                        ResolveFailureCause.PlaybackUnavailable(resolveResult.message)
                    }
                }
                is com.deckmusic.app.data.playback.ResolveResult.AuthFailure -> ResolveFailureCause.HttpForbidden
                is com.deckmusic.app.data.playback.ResolveResult.RateLimited -> ResolveFailureCause.RateLimited
                is com.deckmusic.app.data.playback.ResolveResult.NetworkFailure -> ResolveFailureCause.NetworkTemporary(resolveResult.message, resolveResult.cause)
                is com.deckmusic.app.data.playback.ResolveResult.StaleUrl -> ResolveFailureCause.StaleUrl(resolveResult.staleUri)
                is com.deckmusic.app.data.playback.ResolveResult.Failed -> ResolveFailureCause.Unknown(resolveResult.cause ?: Throwable(resolveResult.message))
                is com.deckmusic.app.data.playback.ResolveResult.Success -> ResolveFailureCause.Unknown(Throwable("Invalid playable URI"))
            }

            Log.e(TAG, "[RESOLVE_FAILURE] song=${plan.currentSong.title}, id=${plan.currentSong.id}, cause=$failureCause")
            _events.emit(
                PlaybackEvent.ResolveFailure(
                    request = request,
                    song = plan.currentSong,
                    cause = failureCause,
                )
            )
            return
        }

        currentPlayableUri = playableCurrent.localConfiguration?.uri?.toString()

        // 3. 物理装填前夕二次快照校验
        if (activeRequest?.requestId != request.requestId || activeRequest?.generation != request.generation) {
            val staleMsg = "[EXECUTE_PLAN_STALE] Before setMediaItems: request=$request, active=$activeRequest"
            Log.w(TAG, staleMsg)
            try { com.deckmusic.app.util.AppLogCollector.append(TAG, staleMsg) } catch (_: Throwable) {}
            return
        }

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
            if (activeRequest?.requestId != request.requestId || activeRequest?.generation != request.generation) {
                val staleMsg = "[EXECUTE_PLAN_STALE] In mainDispatcher before setMediaItems: request=$request, active=$activeRequest"
                Log.w(TAG, staleMsg)
                try { com.deckmusic.app.util.AppLogCollector.append(TAG, staleMsg) } catch (_: Throwable) {}
                return@withContext
            }

            _events.emit(PlaybackEvent.StreamReady(request, plan.currentSong))
            currentBusinessStatus = PlaybackStatus.Preparing
            _events.emit(PlaybackEvent.StatusChanged(PlaybackStatus.Preparing, request.generation))

            logPlayerOp("setMediaItems(size=${mediaItems.size})", controller)
            controller.setMediaItems(mediaItems, 0, 0L)
            logPlayerOp("prepare", controller)
            controller.prepare()
            lastExecutedRequestId = request.requestId

            val targetVolume = playbackSettingsRepository.settings.value.volume
            val fadeSeconds = playbackSettingsRepository.settings.value.fadeDurationSeconds
            logPlayerOp("play(executePlan)", controller)
            if (fadeSeconds > 0) {
                controller.volume = 0f
                controller.play()
                fadeIn(controller, targetVolume, (fadeSeconds * 1000L).coerceAtMost(2500L))
            } else {
                controller.volume = targetVolume
                controller.play()
            }
        }

        val endMsg = "[EXECUTE_PLAN_END] song=${plan.currentSong.title}(id=${plan.currentSong.id}) reqId=${request.requestId} gen=${request.generation} state=${controller.playbackState} isPlaying=${controller.isPlaying} pwr=${controller.playWhenReady}"
        Log.i(TAG, endMsg)
        try { com.deckmusic.app.util.AppLogCollector.append(TAG, endMsg) } catch (_: Throwable) {}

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
                            logPlayerOp("addMediaItem(${nextItem.mediaId})", controller)
                            controller.addMediaItem(nextItem)
                        }
                    }
                }
            }
        }
    }

    override suspend fun retryCurrentSource(plan: PlaybackPlan) {
        lastExecutedRequestId = -1L
        // 清理缓存后重新解析
        playableResolver.invalidateCache(plan.currentSong.id)
        executePlan(plan)
    }

    override suspend fun play() {
        val controller = controllerHolder.awaitController()
        withContext(mainDispatcher) {
            logPlayerOp("play", controller)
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
            startPositionPolling()
        }
    }

    override suspend fun pause() {
        val controller = controllerHolder.awaitController()
        withContext(mainDispatcher) {
            logPlayerOp("pause", controller)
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
            logPlayerOp("seekTo($positionMs)", controller)
            controller.seekTo(positionMs)
        }
    }

    override suspend fun stop() {
        fadeJob?.cancel()
        val controller = controllerHolder.awaitController()
        val gen = activeRequest?.generation ?: 0L
        withContext(mainDispatcher) {
            logPlayerOp("stop", controller)
            controller.stop()
            stopPositionPolling()
            currentBusinessStatus = PlaybackStatus.Stopped
            _events.emit(PlaybackEvent.StatusChanged(PlaybackStatus.Stopped, gen))
        }
    }

    override suspend fun setVolume(volume: Float) {
        fadeJob?.cancel()
        val controller = controllerHolder.awaitController()
        withContext(mainDispatcher) {
            logPlayerOp("setVolume($volume)", controller)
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

    private suspend fun syncPhysicalState(caller: String) {
        val controller = controllerHolder.controller ?: return
        val req = activeRequest
        val gen = req?.generation ?: 0L
        val currentMediaId = controller.currentMediaItem?.mediaId

        if (req != null && currentMediaId != null && currentMediaId != req.targetSongId.toString()) {
            Log.d(TAG, "[STALE_SYNC_IGNORED] caller=$caller, currentMediaId=$currentMediaId, targetSongId=${req.targetSongId}")
            return
        }

        val isPlaying = controller.isPlaying
        val playWhenReady = controller.playWhenReady
        val playbackState = controller.playbackState
        val suppression = controller.playbackSuppressionReason

        val targetStatus: PlaybackStatus? = when {
            // 核心原则 1：isPlaying=true 处于稳定发声播放中
            isPlaying -> PlaybackStatus.Playing

            // 核心原则 2：playbackState=STATE_BUFFERING 且 playWhenReady=true -> 网络欠载缓冲，必须保持 Buffering，严禁报 Paused
            playbackState == Player.STATE_BUFFERING && playWhenReady -> PlaybackStatus.Buffering

            // 核心原则 3：playWhenReady=false 且非系统短暂压制 -> 用户主动暂停（或缓冲中用户点击暂停）
            !playWhenReady && suppression == Player.PLAYBACK_SUPPRESSION_REASON_NONE -> {
                if (currentBusinessStatus != PlaybackStatus.Switching &&
                    currentBusinessStatus != PlaybackStatus.Stopped &&
                    currentBusinessStatus != PlaybackStatus.Idle &&
                    currentBusinessStatus != PlaybackStatus.Resolving &&
                    currentBusinessStatus != PlaybackStatus.Preparing
                ) {
                    PlaybackStatus.Paused
                } else {
                    null
                }
            }

            // 核心原则 4：playbackState=STATE_READY 且 playWhenReady=true 但 isPlaying=false：
            // 此时为音频渲染起步前的微小过渡态（或音频焦点短暂被系统夺取），播放意图未取消，绝不能上报 Paused！
            playbackState == Player.STATE_READY && playWhenReady -> {
                null
            }

            // 核心原则 5：playbackState=STATE_ENDED 自然播放完
            playbackState == Player.STATE_ENDED -> {
                val mediaItem = controller.currentMediaItem
                if (req != null && mediaItem != null && mediaItem.mediaId == req.targetSongId.toString() && req.generation == activeRequest?.generation) {
                    PlaybackStatus.Switching
                } else {
                    null
                }
            }

            else -> null
        }

        if (targetStatus != null && targetStatus != currentBusinessStatus) {
            val from = currentBusinessStatus
            currentBusinessStatus = targetStatus
            val businessMsg = "[BUSINESS_STATUS] from=$from to=$targetStatus reason=$caller playbackState=$playbackState isPlaying=$isPlaying playWhenReady=$playWhenReady suppressionReason=$suppression"
            Log.i(TAG, businessMsg)
            try { com.deckmusic.app.util.AppLogCollector.append(TAG, businessMsg) } catch (_: Throwable) {}

            _events.emit(PlaybackEvent.StatusChanged(targetStatus, gen))

            if (targetStatus == PlaybackStatus.Playing) {
                startPositionPolling()
            } else {
                stopPositionPolling()
            }
        }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        val req = activeRequest
        val currentMediaId = controllerHolder.controller?.currentMediaItem?.mediaId
        val c = controllerHolder.controller
        val rawMsg = "[RAW_PLAYER_STATE] callback=onIsPlayingChanged isPlaying=$isPlaying state=${c?.playbackState} pwr=${c?.playWhenReady} suppression=${c?.playbackSuppressionReason} item=$currentMediaId idx=${c?.currentMediaItemIndex} cnt=${c?.mediaItemCount} reqId=${req?.requestId} gen=${req?.generation}"
        Log.d(TAG, rawMsg)
        try { com.deckmusic.app.util.AppLogCollector.append(TAG, rawMsg) } catch (_: Throwable) {}

        // 若当前播放槽位的 mediaId 与 activeRequest 不符，说明属于上一首残留现场，不向 Coordinator 汇报状态
        if (req != null && currentMediaId != null && currentMediaId != req.targetSongId.toString()) {
            Log.d(TAG, "[STALE_IS_PLAYING_IGNORED] currentMediaId=$currentMediaId, targetSongId=${req.targetSongId}")
            return
        }

        engineScope.launch {
            _events.emit(PlaybackEvent.IsPlayingChanged(isPlaying))
            syncPhysicalState("onIsPlayingChanged(isPlaying=$isPlaying)")
        }
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        val req = activeRequest
        val currentMediaId = controllerHolder.controller?.currentMediaItem?.mediaId
        val c = controllerHolder.controller
        val rawMsg = "[RAW_PLAYER_STATE] callback=onPlayWhenReadyChanged pwr=$playWhenReady reason=$reason isPlaying=${c?.isPlaying} state=${c?.playbackState} suppression=${c?.playbackSuppressionReason} item=$currentMediaId idx=${c?.currentMediaItemIndex} cnt=${c?.mediaItemCount} reqId=${req?.requestId} gen=${req?.generation}"
        Log.d(TAG, rawMsg)
        try { com.deckmusic.app.util.AppLogCollector.append(TAG, rawMsg) } catch (_: Throwable) {}

        if (req != null && currentMediaId != null && currentMediaId != req.targetSongId.toString()) {
            Log.d(TAG, "[STALE_PWR_CHANGED_IGNORED] currentMediaId=$currentMediaId, targetSongId=${req.targetSongId}")
            return
        }

        engineScope.launch {
            syncPhysicalState("onPlayWhenReadyChanged(pwr=$playWhenReady,reason=$reason)")
        }
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        val req = activeRequest
        val currentMediaId = controllerHolder.controller?.currentMediaItem?.mediaId
        val c = controllerHolder.controller
        val rawMsg = "[RAW_PLAYER_STATE] callback=onPlaybackStateChanged state=$playbackState isPlaying=${c?.isPlaying} pwr=${c?.playWhenReady} suppression=${c?.playbackSuppressionReason} item=$currentMediaId idx=${c?.currentMediaItemIndex} cnt=${c?.mediaItemCount} reqId=${req?.requestId} gen=${req?.generation}"
        Log.d(TAG, rawMsg)
        try { com.deckmusic.app.util.AppLogCollector.append(TAG, rawMsg) } catch (_: Throwable) {}

        // 若当前播放槽位的 mediaId 与 activeRequest 不符，说明属于上一首残留现场，直接忽略，避免旧曲目 STATE_ENDED 污染新请求
        if (req != null && currentMediaId != null && currentMediaId != req.targetSongId.toString()) {
            Log.d(TAG, "[STALE_STATE_CHANGED_IGNORED] state=$playbackState, currentMediaId=$currentMediaId, targetSongId=${req.targetSongId}")
            return
        }

        engineScope.launch {
            val controller = controllerHolder.controller ?: return@launch
            if (playbackState == Player.STATE_READY) {
                val duration = controller.duration.coerceAtLeast(0L)
                if (duration > 0L) {
                    _events.emit(PlaybackEvent.PhysicalDurationDiscovered(duration))
                }

                if (req != null && req.generation == activeRequest?.generation && req.requestId == activeRequest?.requestId) {
                    if (!controller.playWhenReady && currentBusinessStatus == PlaybackStatus.Preparing) {
                        val targetVolume = playbackSettingsRepository.settings.value.volume
                        val fadeSeconds = playbackSettingsRepository.settings.value.fadeDurationSeconds
                        logPlayerOp("play(onPlaybackStateChanged_READY)", controller)
                        if (fadeSeconds > 0) {
                            controller.volume = 0f
                            controller.play()
                            fadeIn(controller, targetVolume, fadeSeconds * 1000L)
                        } else {
                            controller.volume = targetVolume
                            controller.play()
                        }
                    }
                }
            }
            syncPhysicalState("onPlaybackStateChanged(state=$playbackState)")
        }
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        val c = controllerHolder.controller
        val transMsg = "[MEDIA_TRANSITION] reason=$reason mediaId=${mediaItem?.mediaId} title=${mediaItem?.mediaMetadata?.title} idx=${c?.currentMediaItemIndex} cnt=${c?.mediaItemCount} reqId=${activeRequest?.requestId} gen=${activeRequest?.generation}"
        Log.i(TAG, transMsg)
        try { com.deckmusic.app.util.AppLogCollector.append(TAG, transMsg) } catch (_: Throwable) {}

        engineScope.launch {
            _events.emit(PlaybackEvent.TrackTransitioned(mediaItem?.mediaId, reason))
        }
    }

    override fun onPlayerError(error: PlaybackException) {
        val uriStr = currentPlayableUri
        val cause = com.deckmusic.app.playback.policy.PlaybackFailureClassifier.classifyPlayerError(
            error = error,
            currentPlayableUri = uriStr,
            isFromCache = false,
            alreadyReResolvedInThisAttempt = false,
        )
        Log.e(TAG, "[EXOPLAYER_ERROR] code=${error.errorCodeName}, classifiedCause=$cause, msg=${error.message}", error)
        val req = activeRequest
        val reqId = req?.requestId ?: 0L
        val gen = req?.generation ?: 0L
        val songId = req?.targetSongId ?: 0L
        engineScope.launch {
            _events.emit(
                PlaybackEvent.FatalPlayerError(
                    requestId = reqId,
                    generation = gen,
                    songId = songId,
                    errorCode = error.errorCode,
                    message = error.message ?: "Player error",
                    cause = cause,
                )
            )
        }
    }

    // endregion

    /**
     * 启动 position 轮询协程（500ms 周期）。
     *
     * **关键设计**：每次迭代动态读取 [activeRequest]，而非在启动时捕获 generation。
     * 这使得 Gapless 自然切歌（[syncGaplessTransition]）后，轮询协程无需重启即可
     * 自动使用新 generation 发出 [PlaybackEvent.PhysicalPositionUpdated]，
     * 避免 Coordinator 因 generation mismatch 而丢弃 position 更新。
     *
     * 主动切歌路径（[executePlan]）会在开头调用 [stopPositionPolling]，
     * 保证旧协程被取消后再启动新协程，不存在多协程并发写入 position 的风险。
     */
    private fun startPositionPolling() {
        stopPositionPolling()
        if (activeRequest == null) {
            Log.d(TAG, "[POLLING_SKIP] No activeRequest, skipping polling start")
            return
        }
        Log.d(TAG, "[POLLING_START] gen=${activeRequest?.generation} reqId=${activeRequest?.requestId} songId=${activeRequest?.targetSongId}")
        positionPollingJob = engineScope.launch {
            while (isActive) {
                val c = controllerHolder.controller
                // 每次迭代读取最新的 activeRequest，使 Gapless 切歌后自然跟随新 generation
                val req = activeRequest
                if (c != null && c.isConnected && req != null && (c.isPlaying || c.playWhenReady)) {
                    val pos = c.currentPosition.coerceAtLeast(0L)
                    val buffered = c.bufferedPosition.coerceAtLeast(0L)
                    _events.emit(PlaybackEvent.PhysicalPositionUpdated(req.generation, pos, buffered))
                }
                delay(500)
            }
        }
    }

    private fun stopPositionPolling() {
        positionPollingJob?.cancel()
        positionPollingJob = null
    }

    /**
     * 实现 [PlaybackEngine.syncGaplessTransition]。
     *
     * 将 [activeRequest] 同步为 [newGeneration] / [newRequestId]，
     * 使正在运行的 [positionPollingJob] 在下一次迭代时自动使用新 generation。
     *
     * 若 polling 协程因某种原因已停止（极端情况），则重新启动，
     * 保证切歌后 position 轮询一定处于活跃状态。
     */
    override suspend fun syncGaplessTransition(
        newGeneration: Long,
        newRequestId: Long,
        newSongId: Long,
    ) {
        Log.d(
            TAG,
            "[GAPLESS_SYNC] activeRequest: gen=${activeRequest?.generation}→$newGeneration " +
                "reqId=${activeRequest?.requestId}→$newRequestId songId=$newSongId",
        )
        activeRequest = PlaybackRequest(
            requestId = newRequestId,
            generation = newGeneration,
            targetSongId = newSongId,
        )
        // 若 pollingJob 已停止（正常 Gapless 下不会发生，因为 isPlaying 保持 true），
        // 重启以确保 position 轮询不会缺席。
        if (positionPollingJob?.isActive != true) {
            Log.w(TAG, "[GAPLESS_SYNC] Polling was inactive after Gapless transition, restarting")
            startPositionPolling()
        }
    }
}
