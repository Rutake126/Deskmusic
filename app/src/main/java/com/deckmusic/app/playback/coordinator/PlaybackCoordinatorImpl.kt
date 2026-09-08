package com.deckmusic.app.playback.coordinator

import android.util.Log
import com.deckmusic.app.data.model.Song
import com.deckmusic.app.di.IoDispatcher
import com.deckmusic.app.di.MainDispatcher
import com.deckmusic.app.playback.engine.PlaybackEngine
import com.deckmusic.app.playback.model.PlaybackDiagnostics
import com.deckmusic.app.playback.model.PlaybackEvent
import com.deckmusic.app.playback.model.PlaybackIntent
import com.deckmusic.app.playback.model.PlaybackPlan
import com.deckmusic.app.playback.model.PlaybackRequest
import com.deckmusic.app.playback.model.PlaybackState
import com.deckmusic.app.playback.model.PlaybackStatus
import com.deckmusic.app.playback.model.PlaybackTransitionValidator
import com.deckmusic.app.playback.model.RecoveryAction
import com.deckmusic.app.playback.model.WindowPolicy
import com.deckmusic.app.playback.policy.PlaybackRecoveryPolicy
import com.deckmusic.app.playback.queue.PlaybackQueue
import com.deckmusic.app.playback.queue.QueueSnapshotStorage
import com.deckmusic.app.ui.player.PlayMode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.deckmusic.app.data.playback.SourceHealthManager
import com.deckmusic.app.data.repository.PlaybackSettingsRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaybackCoordinatorImpl @Inject constructor(
    private val engine: PlaybackEngine,
    private val snapshotStorage: QueueSnapshotStorage,
    private val sourceHealthManager: SourceHealthManager,
    private val playbackSettingsRepository: PlaybackSettingsRepository,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    @MainDispatcher private val mainDispatcher: CoroutineDispatcher,
) : PlaybackCoordinator {

    companion object {
        private const val TAG = "PlaybackCoordinator"
        private const val DEBOUNCE_INTERVAL_MS = 300L
        private const val SNAPSHOT_DEBOUNCE_MS = 400L
    }

    private val scope = CoroutineScope(SupervisorJob() + mainDispatcher)

    private val queue = PlaybackQueue()
    private val recoveryPolicy = PlaybackRecoveryPolicy(maxConsecutiveSkips = 5)

    private val _state = MutableStateFlow(PlaybackState())
    override val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val _diagnostics = MutableStateFlow(PlaybackDiagnostics())
    override val diagnostics: StateFlow<PlaybackDiagnostics> = _diagnostics.asStateFlow()

    // 3.1 有界管道：容量 64，溢出时丢弃最旧指令
    private val intentChannel = Channel<PlaybackIntent>(
        capacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    // 双重时序防线
    private var currentGeneration: Long = 0L
    private var currentRequestId: Long = 0L

    // 300ms 外设与高频按键防抖
    private var lastNavIntentTimeMs: Long = 0L

    // 快照 400ms Debounce Job
    private var snapshotSaveJob: Job? = null

    init {
        // 单协程串行消费外部意图（Single Writer）
        scope.launch {
            for (intent in intentChannel) {
                processIntentSerial(intent)
            }
        }

        // 联动播放设置：观察无缝播放开关并同步物理滑动窗口策略
        scope.launch {
            playbackSettingsRepository.settings.collect { settings ->
                val policy = if (settings.gaplessPlaybackEnabled) {
                    WindowPolicy(windowSize = 2, prefetchAhead = 1)
                } else {
                    WindowPolicy(windowSize = 1, prefetchAhead = 0, lowDataMode = true, localAggressive = false)
                }
                intentChannel.send(PlaybackIntent.SetWindowPolicy(policy))
            }
        }

        // 引擎底层物理事件串行化汇入
        scope.launch {
            engine.events.collect { event ->
                processEventSerial(event)
            }
        }

        // 冷启动尝试从持久化快照中自愈恢复现场
        scope.launch {
            val restored = snapshotStorage.loadAndValidate()
            if (restored != null && restored.songs.isNotEmpty()) {
                val song = queue.setQueue(restored.songs, restored.currentIndex)
                queue.setPlayMode(restored.playMode)
                queue.restoreHistory(restored.shuffleHistory)

                _state.update {
                    it.copy(
                        status = PlaybackStatus.Stopped,
                        queue = restored.songs,
                        currentIndex = restored.currentIndex,
                        currentSong = song,
                        playMode = restored.playMode,
                        positionMs = restored.lastPositionMs,
                        durationMs = song?.durationMs ?: 0L,
                    )
                }
                Log.i(TAG, "[SNAPSHOT_RESTORE] Restored ${restored.songs.size} items from previous snapshot.")
            }
        }
    }

    override fun handleIntent(intent: PlaybackIntent) {
        val now = System.currentTimeMillis()

        // 3.2 意图合并与 300ms 防抖过滤
        when (intent) {
            is PlaybackIntent.Next, is PlaybackIntent.Previous -> {
                if (now - lastNavIntentTimeMs < DEBOUNCE_INTERVAL_MS) {
                    _diagnostics.update { it.copy(lastDroppedIntent = intent::class.simpleName) }
                    Log.d(TAG, "[INTENT_DEBOUNCED] Dropped rapid navigation intent: $intent")
                    return
                }
                lastNavIntentTimeMs = now
            }
            else -> {}
        }

        intentChannel.trySend(intent)
    }

    /**
     * 单写者串行处理外部意图
     */
    private suspend fun processIntentSerial(intent: PlaybackIntent) {
        _diagnostics.update { it.copy(intentProcessedCount = it.intentProcessedCount + 1) }

        when (intent) {
            is PlaybackIntent.PlayQueue -> {
                currentGeneration++
                sourceHealthManager.probeQueue(intent.queue)
                var targetSong = queue.setQueue(intent.queue, intent.startIndex)
                if (targetSong != null && !sourceHealthManager.isPlayable(targetSong)) {
                    val nextPlayable = queue.next { sourceHealthManager.isPlayable(it) }
                    if (nextPlayable != null) {
                        targetSong = nextPlayable
                        _state.update { it.copy(skippedSongsHint = "已为您自动跳过暂无可用音源的歌曲") }
                    }
                }
                recoveryPolicy.reset()
                _state.update { it.copy(errorMessage = null, skippedSongsHint = it.skippedSongsHint) }
                if (targetSong != null) {
                    dispatchPlayPlan(targetSong)
                }
            }

            is PlaybackIntent.PlaySong -> {
                currentGeneration++
                sourceHealthManager.probeQueue(listOf(intent.song))
                val targetSong = queue.playSong(intent.song)
                recoveryPolicy.reset()
                _state.update { it.copy(errorMessage = null, skippedSongsHint = null) }
                dispatchPlayPlan(targetSong)
            }

            is PlaybackIntent.Next -> {
                if (_state.value.status == PlaybackStatus.Error || recoveryPolicy.currentSkips >= recoveryPolicy.maxConsecutiveSkips) {
                    recoveryPolicy.reset()
                }
                _state.update { it.copy(errorMessage = null, skippedSongsHint = null) }
                val nextSong = queue.next { sourceHealthManager.isPlayable(it) }
                if (nextSong != null) {
                    dispatchPlayPlan(nextSong)
                } else {
                    transitionStatus(PlaybackStatus.Completed)
                }
            }

            is PlaybackIntent.Previous -> {
                if (_state.value.status == PlaybackStatus.Error || recoveryPolicy.currentSkips >= recoveryPolicy.maxConsecutiveSkips) {
                    recoveryPolicy.reset()
                }
                _state.update { it.copy(errorMessage = null, skippedSongsHint = null) }
                val prevSong = queue.previous { sourceHealthManager.isPlayable(it) }
                if (prevSong != null) {
                    dispatchPlayPlan(prevSong)
                }
            }

            is PlaybackIntent.TogglePlayPause -> {
                if (_state.value.isPlaying) {
                    transitionStatus(PlaybackStatus.Paused)
                    engine.pause()
                } else {
                    if (_state.value.status == PlaybackStatus.Error || recoveryPolicy.currentSkips >= recoveryPolicy.maxConsecutiveSkips) {
                        recoveryPolicy.reset()
                        _state.update { it.copy(errorMessage = null, skippedSongsHint = null) }
                    }
                    if (_state.value.status == PlaybackStatus.Idle || _state.value.currentSong == null) {
                        val first = queue.currentSong ?: queue.items.firstOrNull()
                        if (first != null) {
                            dispatchPlayPlan(first)
                        }
                    } else {
                        transitionStatus(PlaybackStatus.Playing)
                        engine.play()
                    }
                }
            }

            is PlaybackIntent.Play -> {
                if (!_state.value.isPlaying) {
                    if (_state.value.status == PlaybackStatus.Error || recoveryPolicy.currentSkips >= recoveryPolicy.maxConsecutiveSkips) {
                        recoveryPolicy.reset()
                        _state.update { it.copy(errorMessage = null, skippedSongsHint = null) }
                    }
                    transitionStatus(PlaybackStatus.Playing)
                    engine.play()
                }
            }

            is PlaybackIntent.Pause -> {
                if (_state.value.isPlaying) {
                    transitionStatus(PlaybackStatus.Paused)
                    engine.pause()
                }
            }

            is PlaybackIntent.Stop -> {
                transitionStatus(PlaybackStatus.Stopped)
                engine.stop()
            }

            is PlaybackIntent.SeekTo -> {
                _state.update { it.copy(positionMs = intent.positionMs) }
                engine.seekTo(intent.positionMs)
            }

            is PlaybackIntent.SetVolume -> {
                _state.update { it.copy(volume = intent.volume) }
                engine.setVolume(intent.volume)
            }

            is PlaybackIntent.SetPlayMode -> {
                queue.setPlayMode(intent.mode)
                _state.update { it.copy(playMode = intent.mode) }
                scheduleSnapshotSave()
            }

            is PlaybackIntent.AddToQueue -> {
                sourceHealthManager.probeQueue(listOf(intent.song))
                queue.addToQueue(intent.song, intent.playNext)
                syncQueueState()
                scheduleSnapshotSave()
            }

            is PlaybackIntent.RemoveFromQueue -> {
                queue.removeFromQueue(intent.songId)
                syncQueueState()
                scheduleSnapshotSave()
            }

            is PlaybackIntent.ReorderQueue -> {
                queue.reorder(intent.fromIndex, intent.toIndex)
                syncQueueState()
                scheduleSnapshotSave()
            }

            is PlaybackIntent.ClearQueue -> {
                queue.clear()
                transitionStatus(PlaybackStatus.Idle)
                engine.stop()
                _state.update {
                    it.copy(
                        currentSong = null,
                        queue = emptyList(),
                        currentIndex = -1,
                        isPlaying = false,
                        positionMs = 0L,
                        durationMs = 0L,
                        errorMessage = null,
                        skippedSongsHint = null,
                    )
                }
                scheduleSnapshotSave()
            }

            is PlaybackIntent.RetryFromError -> {
                recoveryPolicy.reset()
                _state.update { it.copy(errorMessage = null, skippedSongsHint = null) }
                val current = queue.currentSong
                if (current != null) {
                    dispatchPlayPlan(current)
                }
            }

            is PlaybackIntent.DismissError -> {
                _state.update { it.copy(errorMessage = null, skippedSongsHint = null) }
            }

            is PlaybackIntent.SetWindowPolicy -> {
                _diagnostics.update { it.copy(windowPolicy = intent.policy) }
            }
        }
    }

    /**
     * 单写者串行处理底层物理事件
     */
    private suspend fun processEventSerial(event: PlaybackEvent) {
        when (event) {
            is PlaybackEvent.StatusChanged -> {
                transitionStatus(event.status)
            }

            is PlaybackEvent.IsPlayingChanged -> {
                _state.update { it.copy(isPlaying = event.isPlaying) }
                if (event.isPlaying) {
                    recoveryPolicy.onPlaybackSuccess(queue.currentSong?.id ?: 0L)
                }
            }

            is PlaybackEvent.PhysicalPositionUpdated -> {
                _state.update {
                    it.copy(
                        positionMs = event.positionMs,
                        bufferedPositionMs = event.bufferedPositionMs,
                    )
                }
            }

            is PlaybackEvent.PhysicalDurationDiscovered -> {
                _state.update { it.copy(durationMs = event.durationMs) }
            }

            is PlaybackEvent.TrackTransitioned -> {
                // 底层 ExoPlayer 自然流转下一首
                val mediaId = event.mediaId
                if (mediaId != null) {
                    val idLong = mediaId.toLongOrNull()
                    val targetSong = queue.items.find { it.id == idLong }
                    if (targetSong != null) {
                        if (!sourceHealthManager.isPlayable(targetSong)) {
                            val nextPlayable = queue.next { sourceHealthManager.isPlayable(it) }
                            if (nextPlayable != null) {
                                dispatchPlayPlan(nextPlayable)
                                return
                            }
                        }
                        queue.playSong(targetSong)
                        syncQueueState()
                        scheduleSnapshotSave()
                    }
                }
            }

            is PlaybackEvent.StreamReady -> {
                sourceHealthManager.markAvailable(event.song.id, "")
                _state.update { it.copy(isRecovering = false, errorMessage = null, skippedSongsHint = null) }
            }

            is PlaybackEvent.ResolveFailure -> {
                sourceHealthManager.markUnavailable(event.song.id, event.cause.toString())
                handleResolveFailure(event)
            }

            is PlaybackEvent.FatalPlayerError -> {
                handlePlayerFatalError(event)
            }

            is PlaybackEvent.CircuitBroken -> {
                transitionStatus(PlaybackStatus.Error)
                _state.update {
                    it.copy(
                        isPlaying = false,
                        errorMessage = "连续多次播放失败，已暂停切歌",
                        skippedSongsHint = null,
                    )
                }
            }

            is PlaybackEvent.RecoveryActionTaken -> {
                // Diagnostics 记录
            }

            is PlaybackEvent.ControllerReconnected -> {
                _diagnostics.update { it.copy(lastControllerDisconnectMs = event.wasDisconnectedMs) }
            }
        }
    }

    private suspend fun dispatchPlayPlan(song: Song) {
        _state.update { it.copy(errorMessage = null, skippedSongsHint = null) }
        currentRequestId++
        val request = PlaybackRequest(
            requestId = currentRequestId,
            generation = currentGeneration,
            targetSongId = song.id,
        )

        _diagnostics.update {
            it.copy(
                currentRequestId = request.requestId,
                currentGeneration = request.generation,
            )
        }

        val plan = PlaybackPlan(
            request = request,
            currentSong = song,
            nextSong = queue.peekNext { sourceHealthManager.isPlayable(it) },
            previousSong = queue.peekPrevious { sourceHealthManager.isPlayable(it) },
            policy = _diagnostics.value.windowPolicy,
        )

        syncQueueState()
        transitionStatus(PlaybackStatus.Resolving)
        scheduleSnapshotSave()

        engine.executePlan(plan)
    }

    private suspend fun handleResolveFailure(event: PlaybackEvent.ResolveFailure) {
        if (event.request.generation != currentGeneration || event.request.requestId != currentRequestId) {
            Log.w(TAG, "[DISCARD_STALE_FAILURE] generation/requestId mismatch")
            return
        }

        // 若已处于熔断 Error 状态且已有错误消息，避免重复触发相同熔断提示
        if (_state.value.status == PlaybackStatus.Error && _state.value.errorMessage != null) {
            Log.w(TAG, "[DISCARD_REDUNDANT_FAILURE] Already in Error status, ignoring duplicate failure")
            return
        }

        transitionStatus(PlaybackStatus.Recovering)
        _state.update { it.copy(isRecovering = true) }

        val decision = recoveryPolicy.evaluate(event.song, event.cause)
        Log.i(TAG, "[RECOVERY_DECISION] Action=${decision.action}, hint=${decision.hintMessage}")

        when (decision.action) {
            RecoveryAction.RETRY_SAME_SOURCE -> {
                val plan = PlaybackPlan(
                    request = event.request,
                    currentSong = event.song,
                    nextSong = queue.peekNext(),
                    policy = _diagnostics.value.windowPolicy,
                )
                engine.retryCurrentSource(plan)
            }

            RecoveryAction.SWITCH_PROVIDER -> {
                // 同样进行源重试
                val plan = PlaybackPlan(
                    request = event.request,
                    currentSong = event.song,
                    nextSong = queue.peekNext(),
                    policy = _diagnostics.value.windowPolicy,
                )
                engine.retryCurrentSource(plan)
            }

            RecoveryAction.SKIP_TO_NEXT -> {
                if (decision.hintMessage != null) {
                    _state.update { it.copy(skippedSongsHint = decision.hintMessage) }
                }
                transitionStatus(PlaybackStatus.Switching)
                val nextSong = queue.next { sourceHealthManager.isPlayable(it) }
                if (nextSong != null) {
                    dispatchPlayPlan(nextSong)
                } else {
                    transitionStatus(PlaybackStatus.Completed)
                }
            }

            RecoveryAction.CIRCUIT_BREAK -> {
                transitionStatus(PlaybackStatus.Error)
                _state.update {
                    it.copy(
                        isRecovering = false,
                        isPlaying = false,
                        errorMessage = decision.hintMessage ?: "连续多次播放失败，已暂停切歌",
                        skippedSongsHint = null,
                    )
                }
            }
        }
    }

    private suspend fun handlePlayerFatalError(event: PlaybackEvent.FatalPlayerError) {
        if (_state.value.status == PlaybackStatus.Error) {
            Log.w(TAG, "[DISCARD_FATAL_ERROR] Already in Error status")
            return
        }
        val current = queue.currentSong
        if (current != null) {
            val req = PlaybackRequest(currentRequestId, currentGeneration, current.id)
            handleResolveFailure(
                PlaybackEvent.ResolveFailure(
                    request = req,
                    song = current,
                    cause = com.deckmusic.app.playback.model.ResolveFailureCause.Unknown(Throwable(event.message)),
                )
            )
        }
    }

    private fun transitionStatus(newStatus: PlaybackStatus) {
        val current = _state.value.status
        if (current == newStatus) return

        val isValid = PlaybackTransitionValidator.validateAndLog(current, newStatus)
        if (isValid) {
            _state.update { it.copy(status = newStatus) }
        }
    }

    private fun syncQueueState() {
        val current = queue.currentSong
        _state.update {
            it.copy(
                queue = queue.items,
                currentIndex = queue.currentIndex,
                currentSong = current,
                durationMs = current?.durationMs ?: it.durationMs,
                playMode = queue.playMode,
            )
        }
    }

    private fun scheduleSnapshotSave() {
        snapshotSaveJob?.cancel()
        snapshotSaveJob = scope.launch(ioDispatcher) {
            delay(SNAPSHOT_DEBOUNCE_MS)
            snapshotStorage.save(
                queue = queue.items,
                currentIndex = queue.currentIndex,
                playMode = queue.playMode,
                shuffleHistory = queue.navigationHistory,
                lastPositionMs = _state.value.positionMs,
            )
        }
    }
}
