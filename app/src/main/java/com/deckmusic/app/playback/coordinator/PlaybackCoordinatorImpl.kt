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

    /**
     * 统一消息类型：将外部意图 (PlaybackIntent) 与底层物理事件 (PlaybackEvent)
     * 合并到同一个串行管道中消费，彻底消除两个独立协程间的竞态条件。
     *
     * 之前的架构中，意图与事件分别在两个协程中处理，它们同时操作共享的
     * [queue] 和 [_state]，导致 UI 的 currentSong 可能与实际播放的曲目不一致。
     */
    private sealed interface CoordinatorMessage {
        data class IntentMsg(val intent: PlaybackIntent) : CoordinatorMessage
        data class EventMsg(val event: PlaybackEvent) : CoordinatorMessage
    }

    // 3.1 有界统一管道：容量 128，溢出时丢弃最旧消息
    private val messageChannel = Channel<CoordinatorMessage>(
        capacity = 128,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    // 双重时序防线
    private var currentGeneration: Long = 0L
    private var currentRequestId: Long = 0L
    private var activeTargetSongId: Long? = null
    // 环形切歌防死循环保护集
    private val failedSkipSongIds = mutableSetOf<Long>()

    // 300ms 外设与高频按键防抖
    private var lastNavIntentTimeMs: Long = 0L

    // 快照 400ms Debounce Job
    private var snapshotSaveJob: Job? = null

    init {
        // 单一 Writer 协程：统一串行消费意图与事件，消除并发竞态
        scope.launch {
            for (msg in messageChannel) {
                when (msg) {
                    is CoordinatorMessage.IntentMsg -> processIntentSerial(msg.intent)
                    is CoordinatorMessage.EventMsg -> processEventSerial(msg.event)
                }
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
                messageChannel.send(CoordinatorMessage.IntentMsg(PlaybackIntent.SetWindowPolicy(policy)))
            }
        }

        // 将引擎底层物理事件桥接到统一管道，确保与意图严格按序处理
        scope.launch {
            engine.events.collect { event ->
                messageChannel.send(CoordinatorMessage.EventMsg(event))
            }
        }

        // 冷启动尝试从持久化快照中自愈恢复现场
        scope.launch {
            val restored = snapshotStorage.loadAndValidate()
            if (restored != null && restored.songs.isNotEmpty()) {
                if (_state.value.isPlaying || _state.value.status == PlaybackStatus.Playing || _state.value.status == PlaybackStatus.Resolving) {
                    Log.i(TAG, "[SNAPSHOT_RESTORE] Skipped snapshot restore because playback has already started.")
                    return@launch
                }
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
                Log.i(TAG, "[SNAPSHOT_RESTORE] Restored ${restored.songs.size} items from previous snapshot (status=Stopped).")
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

        messageChannel.trySend(CoordinatorMessage.IntentMsg(intent))
    }

    /**
     * 单写者串行处理外部意图
     */
    private suspend fun processIntentSerial(intent: PlaybackIntent) {
        _diagnostics.update { it.copy(intentProcessedCount = it.intentProcessedCount + 1) }

        when (intent) {
            is PlaybackIntent.PlayQueue -> {
                currentGeneration++
                failedSkipSongIds.clear()
                val initialTarget = intent.queue.getOrNull(intent.startIndex)
                if (initialTarget != null) {
                    // 用户明确点击目标歌曲，最高优先级：强制突破负缓存并驱逐可能失效的 URL 缓存
                    sourceHealthManager.forceRefreshSource(initialTarget.id)
                }
                sourceHealthManager.probeQueue(intent.queue, startIndex = intent.startIndex)
                var targetSong = queue.setQueue(intent.queue, intent.startIndex)
                if (targetSong != null && sourceHealthManager.isKnownUnavailable(targetSong)) {
                    val nextPlayable = queue.next { sourceHealthManager.canAttemptPlayback(it) }
                    if (nextPlayable != null) {
                        targetSong = nextPlayable
                        _state.update { it.copy(skippedSongsHint = "已为您自动跳过暂无可用音源的歌曲") }
                    }
                }
                recoveryPolicy.reset()
                _state.update { it.copy(errorMessage = null, skippedSongsHint = it.skippedSongsHint) }
                if (targetSong != null) {
                    dispatchPlayPlan(targetSong, caller = "PlayQueue")
                }
            }

            is PlaybackIntent.InitQueue -> {
                // 冷启动静默装填：仅在队列与当前歌曲均为空时初始化现场，绝不自动调用 dispatchPlayPlan 物理起播
                if (queue.items.isEmpty() && _state.value.currentSong == null) {
                    val initialTarget = queue.setQueue(intent.queue, intent.startIndex)
                    _state.update {
                        it.copy(
                            status = PlaybackStatus.Stopped,
                            queue = intent.queue,
                            currentIndex = intent.startIndex.coerceIn(0, (intent.queue.size - 1).coerceAtLeast(0)),
                            currentSong = initialTarget,
                            positionMs = 0L,
                            durationMs = initialTarget?.durationMs ?: 0L,
                            errorMessage = null,
                            skippedSongsHint = null,
                        )
                    }
                    scheduleSnapshotSave()
                    Log.i(TAG, "[INIT_QUEUE] Successfully initialized queue (${intent.queue.size} songs) at index ${intent.startIndex}, status=Stopped (NO auto-play)")
                }
            }

            is PlaybackIntent.PlaySong -> {
                currentGeneration++
                failedSkipSongIds.clear()
                // 用户明确点播单曲，最高优先级：强制突破负缓存并重新解析
                sourceHealthManager.forceRefreshSource(intent.song.id)
                sourceHealthManager.probeQueue(listOf(intent.song), startIndex = 0)
                val targetSong = queue.playSong(intent.song)
                recoveryPolicy.reset()
                _state.update { it.copy(errorMessage = null, skippedSongsHint = null) }
                dispatchPlayPlan(targetSong, caller = "PlaySong")
            }

            is PlaybackIntent.Next -> {
                if (_state.value.status == PlaybackStatus.Error || recoveryPolicy.currentSkips >= recoveryPolicy.maxConsecutiveSkips) {
                    recoveryPolicy.reset()
                }
                currentGeneration++
                _state.update { it.copy(errorMessage = null, skippedSongsHint = null) }
                val nextSong = queue.next { sourceHealthManager.canAttemptPlayback(it) }
                if (nextSong != null) {
                    dispatchPlayPlan(nextSong, caller = "Next")
                } else {
                    transitionStatus(PlaybackStatus.Completed)
                }
            }

            is PlaybackIntent.Previous -> {
                if (_state.value.status == PlaybackStatus.Error || recoveryPolicy.currentSkips >= recoveryPolicy.maxConsecutiveSkips) {
                    recoveryPolicy.reset()
                }
                currentGeneration++
                _state.update { it.copy(errorMessage = null, skippedSongsHint = null) }
                val prevSong = queue.previous { sourceHealthManager.canAttemptPlayback(it) }
                if (prevSong != null) {
                    dispatchPlayPlan(prevSong, caller = "Previous")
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
                    if (_state.value.status == PlaybackStatus.Idle || _state.value.status == PlaybackStatus.Stopped || _state.value.currentSong == null) {
                        val first = queue.currentSong ?: queue.items.firstOrNull()?.also { queue.playSong(it) }
                        if (first != null) {
                            dispatchPlayPlan(first, caller = "TogglePlayPause")
                        }
                    } else if (_state.value.status == PlaybackStatus.Resolving || _state.value.status == PlaybackStatus.Preparing) {
                        Log.d(TAG, "[INTENT_IGNORED] TogglePlayPause ignored because status is ${_state.value.status}")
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
                    if (_state.value.status == PlaybackStatus.Idle || _state.value.status == PlaybackStatus.Stopped || _state.value.currentSong == null) {
                        val first = queue.currentSong ?: queue.items.firstOrNull()?.also { queue.playSong(it) }
                        if (first != null) {
                            dispatchPlayPlan(first, caller = "Play")
                        }
                    } else if (_state.value.status == PlaybackStatus.Resolving || _state.value.status == PlaybackStatus.Preparing) {
                        Log.d(TAG, "[INTENT_IGNORED] Play ignored because status is ${_state.value.status}")
                    } else {
                        transitionStatus(PlaybackStatus.Playing)
                        engine.play()
                    }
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
                    sourceHealthManager.forceRefreshSource(current.id)
                    dispatchPlayPlan(current, caller = "RetryFromError")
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
                if ((event.generation != 0L && event.generation != currentGeneration) ||
                    (_state.value.status == PlaybackStatus.Stopped && event.status == PlaybackStatus.Switching)
                ) {
                    Log.w(TAG, "[DISCARD_STALE_STATUS] Discarding status ${event.status} (gen=${event.generation}, currentGen=$currentGeneration, fsmStatus=${_state.value.status})")
                } else {
                    transitionStatus(event.status)
                }
            }

            is PlaybackEvent.IsPlayingChanged -> {
                _state.update { it.copy(isPlaying = event.isPlaying) }
                if (event.isPlaying) {
                    recoveryPolicy.onPlaybackSuccess(queue.currentSong?.id ?: 0L)
                }
            }

            is PlaybackEvent.PhysicalPositionUpdated -> {
                if (event.generation == currentGeneration) {
                    _state.update {
                        it.copy(
                            positionMs = event.positionMs,
                            bufferedPositionMs = event.bufferedPositionMs,
                        )
                    }
                }
            }

            is PlaybackEvent.PhysicalDurationDiscovered -> {
                _state.update { it.copy(durationMs = event.durationMs) }
            }

            is PlaybackEvent.TrackTransitioned -> {
                val mediaId = event.mediaId
                val reason = event.reason
                val current = queue.currentSong
                val idLong = mediaId?.toLongOrNull()
                val targetSong = queue.items.find { it.id == idLong }
                val logMsg = "[MEDIA_TRANSITION] reason=$reason mediaId=$mediaId currentSong=${current?.title}(${current?.id}) targetSong=${targetSong?.title}(${targetSong?.id}) requestId=$currentRequestId generation=$currentGeneration fsmStatus=${_state.value.status}"
                Log.i(TAG, logMsg)
                try { com.deckmusic.app.util.AppLogCollector.append(TAG, logMsg) } catch (_: Throwable) {}

                // 核心防护：
                // reason=3 (PLAYLIST_CHANGED) 为 executePlan(setMediaItems) 主动装填引起的回调，严禁反向递归触发 dispatchPlayPlan！
                // reason=0 (AUTO) 为 Gapless 自然播放过渡到下一曲；
                // reason=1 (SEEK) 为底层或外部（系统通知栏、蓝牙设备、锁屏）发生的媒体项 Seek 跳转；
                // reason=2 (REPEAT) 为单曲重复；
                // 仅当 reason 为 PLAYLIST_CHANGED (3) 时直接忽略，避免与 executePlan 形成循环回调。
                if (reason == androidx.media3.common.Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) {
                    return
                }

                if (targetSong != null && targetSong.id != queue.currentSong?.id) {
                    currentGeneration++
                    val isUnavailable = sourceHealthManager.isKnownUnavailable(targetSong)
                    if (isUnavailable) {
                        // 目标歌曲已知不可用，走主动 executePlan 路径，
                        // executePlan 会在内部更新 Engine.activeRequest，
                        // 无需在此处调用 syncGaplessTransition。
                        val reenterMsg = "[MEDIA_TRANSITION_REENTER] reason=$reason targetSong=${targetSong.title}(${targetSong.id}) isKnownUnavailable=true"
                        Log.w(TAG, reenterMsg)
                        try { com.deckmusic.app.util.AppLogCollector.append(TAG, reenterMsg) } catch (_: Throwable) {}
                        val nextPlayable = queue.next { sourceHealthManager.canAttemptPlayback(it) }
                        if (nextPlayable != null) {
                            dispatchPlayPlan(nextPlayable, caller = "TrackTransitioned_Unavailable")
                            return
                        }
                    }
                        // --- P0 修复：同步 Engine 的 activeRequest ---
                        // TrackTransitioned（Gapless 自然切歌）不走 executePlan 路径，
                        // 必须手动同步 Engine.activeRequest.generation = currentGeneration，
                        // 否则 positionPollingJob 发出的 PhysicalPositionUpdated(oldGen)
                        // 会因 generation mismatch 被 processEventSerial 丢弃，
                        // 导致音乐正常播放但进度条永远停在 0。
                        currentRequestId++
                        _diagnostics.update {
                            it.copy(
                                currentRequestId = currentRequestId,
                                currentGeneration = currentGeneration,
                            )
                        }
                        engine.syncGaplessTransition(currentGeneration, currentRequestId, targetSong.id)
                        // -------------------------------------------
                        queue.playSong(targetSong)
                        syncQueueState()
                        scheduleSnapshotSave()
                    }
                }

            is PlaybackEvent.StreamReady -> {
                sourceHealthManager.markAvailable(event.song.id, "")
                _state.update { it.copy(isRecovering = false, errorMessage = null, skippedSongsHint = null) }
            }

            is PlaybackEvent.ResolveFailure -> {
                when (event.cause) {
                    is com.deckmusic.app.playback.model.ResolveFailureCause.NotFound,
                    is com.deckmusic.app.playback.model.ResolveFailureCause.NoCopyright -> {
                        // 仅当明确无源或无版权时，标记 UNAVAILABLE（30分钟冷却）
                        sourceHealthManager.markUnavailable(event.song.id, event.cause.toString())
                    }
                    is com.deckmusic.app.playback.model.ResolveFailureCause.HttpForbidden -> {
                        // 权限或鉴权受限 (如 104003)，标记 PERMISSION_DENIED，绝不进入 30 分钟无源冷却
                        sourceHealthManager.markPermissionDenied(event.song.id, event.cause.toString())
                    }
                    is com.deckmusic.app.playback.model.ResolveFailureCause.StaleUrl -> {
                        // 判定为直链失效，标记临时状态并驱动后续重试
                        sourceHealthManager.markTemporaryError(event.song.id, "Stale URL")
                    }
                    else -> {
                        // 网络抖动、超时、5xx 等临时错误，绝不标记 UNAVAILABLE
                        sourceHealthManager.markTemporaryError(event.song.id, event.cause.toString())
                    }
                }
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

    private suspend fun dispatchPlayPlan(song: Song, caller: String = "Unknown") {
        val fsmStatus = _state.value.status
        val isPlaying = _state.value.isPlaying
        val currentSong = _state.value.currentSong
        val stackSnippet = Throwable().stackTrace.take(6).joinToString(" <- ") {
            "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}"
        }
        val dispatchMsg = "[DISPATCH_PLAN] caller=$caller targetSong=${song.title}(id=${song.id}) currentSong=${currentSong?.title}(id=${currentSong?.id}) fsmStatus=$fsmStatus isPlaying=$isPlaying reqId=${currentRequestId + 1} gen=$currentGeneration stack=$stackSnippet"
        Log.i(TAG, dispatchMsg)
        try { com.deckmusic.app.util.AppLogCollector.append(TAG, dispatchMsg) } catch (_: Throwable) {}

        // 1. 幂等性防护：若当前同一首歌曲已经在解析/准备中，丢弃重复规划
        if (song.id == activeTargetSongId && (fsmStatus == PlaybackStatus.Resolving || fsmStatus == PlaybackStatus.Preparing)) {
            val dupMsg = "[PLAN_DUPLICATE] requestId=$currentRequestId generation=$currentGeneration targetSong=${song.title}(${song.id}) fsmStatus=$fsmStatus currentSong=${currentSong?.title}(${currentSong?.id})"
            Log.w(TAG, dupMsg)
            try { com.deckmusic.app.util.AppLogCollector.append(TAG, dupMsg) } catch (_: Throwable) {}
            return
        }

        // 2. FSM 状态推进：若处于 Playing 或 Buffering，经由 Switching 转入 Resolving
        if (fsmStatus == PlaybackStatus.Playing || fsmStatus == PlaybackStatus.Buffering) {
            val switchingAccepted = transitionStatus(PlaybackStatus.Switching)
            if (!switchingAccepted) {
                val rejectMsg = "[PLAN_REJECT] FSM rejected transition from $fsmStatus to Switching: requestId=${currentRequestId + 1} generation=$currentGeneration targetSong=${song.title}(${song.id}) fsmStatus=${_state.value.status} currentSong=${currentSong?.title}(${currentSong?.id})"
                Log.e(TAG, rejectMsg)
                try { com.deckmusic.app.util.AppLogCollector.append(TAG, rejectMsg) } catch (_: Throwable) {}
                return
            }
        }

        val accepted = transitionStatus(PlaybackStatus.Resolving)
        if (!accepted) {
            val rejectMsg = "[PLAN_REJECT] FSM rejected transition to Resolving: requestId=${currentRequestId + 1} generation=$currentGeneration targetSong=${song.title}(${song.id}) fsmStatus=${_state.value.status} currentSong=${currentSong?.title}(${currentSong?.id})"
            Log.e(TAG, rejectMsg)
            try { com.deckmusic.app.util.AppLogCollector.append(TAG, rejectMsg) } catch (_: Throwable) {}
            return
        }

        activeTargetSongId = song.id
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

        val acceptMsg = "[PLAN_ACCEPT] requestId=${request.requestId} generation=${request.generation} targetSong=${song.title}(${song.id}) fsmStatus=${_state.value.status} currentSong=${currentSong?.title}(${currentSong?.id})"
        Log.i(TAG, acceptMsg)
        try { com.deckmusic.app.util.AppLogCollector.append(TAG, acceptMsg) } catch (_: Throwable) {}

        _state.update {
            it.copy(
                errorMessage = null,
                skippedSongsHint = null,
                positionMs = 0L,
                bufferedPositionMs = 0L,
                isPlaying = false,
            )
        }

        val plan = PlaybackPlan(
            request = request,
            currentSong = song,
            nextSong = queue.peekNext { sourceHealthManager.canAttemptPlayback(it) },
            previousSong = queue.peekPrevious { sourceHealthManager.canAttemptPlayback(it) },
            policy = _diagnostics.value.windowPolicy,
        )

        syncQueueState()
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
                failedSkipSongIds.add(event.song.id)
                transitionStatus(PlaybackStatus.Switching)
                currentGeneration++
                val nextSong = queue.next { it.id !in failedSkipSongIds && sourceHealthManager.canAttemptPlayback(it) }
                if (nextSong != null) {
                    dispatchPlayPlan(nextSong, caller = "SKIP_TO_NEXT")
                } else {
                    Log.w(TAG, "[SKIP_EXHAUSTED] All candidates in current queue cycle have been attempted, stopping skip loop")
                    transitionStatus(PlaybackStatus.Completed)
                    _state.update { it.copy(skippedSongsHint = "当前队列中的在线歌曲暂无可播源，已停止切歌") }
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
        // 核心防御：严禁使用当前 Coordinator 状态伪造 request！
        // 校验代际与请求 ID，若错误属于上一首被切走的歌曲，坚决丢弃，绝对不能误杀新歌曲！
        if (event.generation != currentGeneration || event.requestId != currentRequestId) {
            Log.w(TAG, "[DISCARD_STALE_PLAYER_ERROR] Discarding error from stale request: event=$event, currentGen=$currentGeneration, currentReqId=$currentRequestId")
            return
        }
        val current = queue.currentSong
        if (current != null && current.id == event.songId) {
            when (event.cause) {
                is com.deckmusic.app.playback.model.ResolveFailureCause.NotFound,
                is com.deckmusic.app.playback.model.ResolveFailureCause.NoCopyright -> {
                    sourceHealthManager.markUnavailable(current.id, event.cause.toString())
                }
                is com.deckmusic.app.playback.model.ResolveFailureCause.StaleUrl -> {
                    sourceHealthManager.markTemporaryError(current.id, "Stale URL detected by player")
                }
                else -> {
                    sourceHealthManager.markTemporaryError(current.id, event.message)
                }
            }

            val req = PlaybackRequest(event.requestId, event.generation, current.id)
            handleResolveFailure(
                PlaybackEvent.ResolveFailure(
                    request = req,
                    song = current,
                    cause = event.cause,
                )
            )
        }
    }

    private fun transitionStatus(newStatus: PlaybackStatus): Boolean {
        val current = _state.value.status
        if (current == newStatus) return true

        val isValid = PlaybackTransitionValidator.validateAndLog(current, newStatus)
        if (isValid) {
            _state.update { it.copy(status = newStatus) }
            return true
        }
        return false
    }

    private fun syncQueueState() {
        val current = queue.currentSong
        _state.update {
            val isSongChanged = current?.id != it.currentSong?.id
            it.copy(
                queue = queue.items,
                currentIndex = queue.currentIndex,
                currentSong = current,
                durationMs = current?.durationMs ?: it.durationMs,
                positionMs = if (isSongChanged) 0L else it.positionMs,
                bufferedPositionMs = if (isSongChanged) 0L else it.bufferedPositionMs,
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
