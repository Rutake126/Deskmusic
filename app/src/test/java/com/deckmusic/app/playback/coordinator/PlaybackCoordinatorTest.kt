package com.deckmusic.app.playback.coordinator

import android.net.Uri
import com.deckmusic.app.data.model.Song
import com.deckmusic.app.playback.engine.PlaybackEngine
import com.deckmusic.app.playback.model.PlaybackEvent
import com.deckmusic.app.playback.model.PlaybackIntent
import com.deckmusic.app.playback.model.PlaybackPlan
import com.deckmusic.app.playback.model.PlaybackStatus
import com.deckmusic.app.playback.queue.QueueSnapshotStorage
import com.deckmusic.app.ui.player.PlayMode
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackCoordinatorTest {

    private val testDispatcher = StandardTestDispatcher()
    private val engine = mockk<PlaybackEngine>(relaxed = true)
    private val snapshotStorage = mockk<QueueSnapshotStorage>(relaxed = true)
    private val sourceHealthManager = mockk<com.deckmusic.app.data.playback.SourceHealthManager>(relaxed = true)
    private val playbackSettingsRepository = mockk<com.deckmusic.app.data.repository.PlaybackSettingsRepository>(relaxed = true)
    private val settingsFlow = MutableStateFlow(com.deckmusic.app.data.model.PlaybackSettings())
    private val engineEvents = MutableSharedFlow<PlaybackEvent>(extraBufferCapacity = 64)

    private fun createSong(id: Long, title: String = "Song $id"): Song {
        return Song(
            id = id,
            title = title,
            artist = "Artist",
            album = "Album",
            durationMs = 180_000L,
            uri = mockk<Uri>(relaxed = true),
            albumArtUri = null,
            sourcePath = "/storage/music/$id.mp3",
        )
    }

    private fun createCoordinator(): PlaybackCoordinatorImpl {
        io.mockk.every { sourceHealthManager.isPlayable(any()) } returns true
        io.mockk.every { sourceHealthManager.canAttemptPlayback(any()) } returns true
        io.mockk.every { sourceHealthManager.isKnownUnavailable(any()) } returns false
        return PlaybackCoordinatorImpl(
            engine = engine,
            snapshotStorage = snapshotStorage,
            sourceHealthManager = sourceHealthManager,
            playbackSettingsRepository = playbackSettingsRepository,
            ioDispatcher = testDispatcher,
            mainDispatcher = testDispatcher,
        )
    }

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        coEvery { engine.events } returns engineEvents
        coEvery { snapshotStorage.loadAndValidate() } returns null
        io.mockk.every { playbackSettingsRepository.settings } returns settingsFlow
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `test play queue intent dispatches plan to engine`() = runTest(testDispatcher) {
        val coordinator = createCoordinator()

        val songs = listOf(createSong(1), createSong(2))
        coordinator.handleIntent(PlaybackIntent.PlayQueue(songs, 0))
        advanceUntilIdle()

        assertEquals(1L, coordinator.state.value.currentSong?.id)
        assertEquals(PlaybackStatus.Resolving, coordinator.state.value.status)
        coVerify(atLeast = 1) { engine.executePlan(any()) }
    }

    @Test
    fun `test rapid navigation intents are debounced within 300ms`() = runTest(testDispatcher) {
        val coordinator = createCoordinator()

        val songs = (1L..10L).map { createSong(it) }
        coordinator.handleIntent(PlaybackIntent.PlayQueue(songs, 0))
        advanceUntilIdle()

        // Send two Next intents immediately without waiting 300ms
        coordinator.handleIntent(PlaybackIntent.Next)
        coordinator.handleIntent(PlaybackIntent.Next)
        advanceUntilIdle()

        // Second rapid intent should be dropped due to debounce
        assertNotNull(coordinator.diagnostics.value.lastDroppedIntent)
    }

    @Test
    fun `test toggle play pause pauses when already playing`() = runTest(testDispatcher) {
        val coordinator = createCoordinator()

        val songs = listOf(createSong(1))
        coordinator.handleIntent(PlaybackIntent.PlayQueue(songs, 0))
        advanceUntilIdle()

        // Simulate engine reporting playing
        engineEvents.emit(PlaybackEvent.IsPlayingChanged(true))
        advanceUntilIdle()

        assertEquals(true, coordinator.state.value.isPlaying)

        // Toggle pause
        coordinator.handleIntent(PlaybackIntent.TogglePlayPause)
        advanceUntilIdle()

        coVerify { engine.pause() }
    }

    @Test
    fun `test dismiss error intent clears error message and skipped hint`() = runTest(testDispatcher) {
        val coordinator = createCoordinator()

        val songs = listOf(createSong(1))
        coordinator.handleIntent(PlaybackIntent.PlayQueue(songs, 0))
        advanceUntilIdle()

        // Simulate circuit break
        engineEvents.emit(PlaybackEvent.CircuitBroken(5))
        advanceUntilIdle()

        assertEquals(PlaybackStatus.Error, coordinator.state.value.status)
        assertNotNull(coordinator.state.value.errorMessage)

        // Dismiss error
        coordinator.handleIntent(PlaybackIntent.DismissError)
        advanceUntilIdle()

        assertEquals(null, coordinator.state.value.errorMessage)
        assertEquals(null, coordinator.state.value.skippedSongsHint)
    }

    @Test
    fun `test playing new song clears error message from previous error`() = runTest(testDispatcher) {
        val coordinator = createCoordinator()

        val songs = listOf(createSong(1), createSong(2))
        coordinator.handleIntent(PlaybackIntent.PlayQueue(songs, 0))
        advanceUntilIdle()

        // Simulate circuit break
        engineEvents.emit(PlaybackEvent.CircuitBroken(5))
        advanceUntilIdle()

        assertNotNull(coordinator.state.value.errorMessage)

        // User plays next song
        advanceTimeBy(350)
        coordinator.handleIntent(PlaybackIntent.Next)
        advanceUntilIdle()

        assertEquals(null, coordinator.state.value.errorMessage)
    }

    @Test
    fun `gapless playback setting updates windowPolicy dynamically`() = runTest(testDispatcher) {
        val coordinator = createCoordinator()
        advanceUntilIdle()

        // Default gapless = true
        assertEquals(2, coordinator.diagnostics.value.windowPolicy.windowSize)
        assertEquals(1, coordinator.diagnostics.value.windowPolicy.prefetchAhead)

        // Turn off gapless
        settingsFlow.value = settingsFlow.value.copy(gaplessPlaybackEnabled = false)
        advanceUntilIdle()

        assertEquals(1, coordinator.diagnostics.value.windowPolicy.windowSize)
        assertEquals(0, coordinator.diagnostics.value.windowPolicy.prefetchAhead)
    }

    @Test
    fun `test switching track resets position and bufferedPosition to 0`() = runTest(testDispatcher) {
        val coordinator = createCoordinator()
        val songs = listOf(createSong(1), createSong(2))
        coordinator.handleIntent(PlaybackIntent.PlayQueue(songs, 0))
        advanceUntilIdle()

        val gen = coordinator.diagnostics.value.currentGeneration
        engineEvents.emit(PlaybackEvent.PhysicalPositionUpdated(gen, 50_000L, 60_000L))
        advanceUntilIdle()

        assertEquals(50_000L, coordinator.state.value.positionMs)
        assertEquals(60_000L, coordinator.state.value.bufferedPositionMs)

        // 切歌至下一首
        advanceTimeBy(350)
        coordinator.handleIntent(PlaybackIntent.Next)
        advanceUntilIdle()

        assertEquals(2L, coordinator.state.value.currentSong?.id)
        assertEquals(0L, coordinator.state.value.positionMs)
        assertEquals(0L, coordinator.state.value.bufferedPositionMs)
    }

    @Test
    fun `test physical position with stale generation is discarded`() = runTest(testDispatcher) {
        val coordinator = createCoordinator()
        val songs = listOf(createSong(1), createSong(2))
        coordinator.handleIntent(PlaybackIntent.PlayQueue(songs, 0))
        advanceUntilIdle()

        val initialGen = coordinator.diagnostics.value.currentGeneration

        // 切歌自增 generation
        advanceTimeBy(350)
        coordinator.handleIntent(PlaybackIntent.Next)
        advanceUntilIdle()

        val newGen = coordinator.diagnostics.value.currentGeneration
        org.junit.jupiter.api.Assertions.assertTrue(newGen > initialGen)

        // 来自旧 generation 的残余进度事件到达
        engineEvents.emit(PlaybackEvent.PhysicalPositionUpdated(initialGen, 88_888L, 99_999L))
        advanceUntilIdle()

        // 应被丢弃，当前进度保持为 0
        assertEquals(0L, coordinator.state.value.positionMs)
        assertEquals(0L, coordinator.state.value.bufferedPositionMs)

        // 来自新 generation 的进度事件被正常接受
        engineEvents.emit(PlaybackEvent.PhysicalPositionUpdated(newGen, 1_234L, 5_678L))
        advanceUntilIdle()

        assertEquals(1_234L, coordinator.state.value.positionMs)
        assertEquals(5_678L, coordinator.state.value.bufferedPositionMs)
    }

    @Test
    fun `test fatal player error with stale generation or request is discarded and does not skip new song`() = runTest(testDispatcher) {
        val coordinator = createCoordinator()
        val songs = listOf(createSong(1), createSong(2), createSong(3))
        coordinator.handleIntent(PlaybackIntent.PlayQueue(songs, 0))
        advanceUntilIdle()

        val oldGen = coordinator.diagnostics.value.currentGeneration
        val oldReqId = coordinator.diagnostics.value.currentRequestId

        // 用户切歌到第 2 首
        advanceTimeBy(350)
        coordinator.handleIntent(PlaybackIntent.Next)
        advanceUntilIdle()

        assertEquals(2L, coordinator.state.value.currentSong?.id)

        // 旧歌曲的底层错误迟到（携带 oldGen 和 oldReqId）
        engineEvents.emit(
            PlaybackEvent.FatalPlayerError(
                requestId = oldReqId,
                generation = oldGen,
                songId = 1L,
                errorCode = 404,
                message = "HTTP 404",
                cause = com.deckmusic.app.playback.model.ResolveFailureCause.NotFound,
            )
        )
        advanceUntilIdle()

        // 绝不应该影响当前第 2 首歌，当前歌曲仍然是 2，没有被错误跳过
        assertEquals(2L, coordinator.state.value.currentSong?.id)
        org.junit.jupiter.api.Assertions.assertNotEquals(PlaybackStatus.Error, coordinator.state.value.status)
    }

    // ===========================================================================
    // P0 回归测试：Gapless TrackTransitioned generation 同步
    //
    // 防御目标：
    //   TrackTransitioned 递增 currentGeneration 但 Engine.activeRequest.generation
    //   未同步，导致 PhysicalPositionUpdated 因 generation mismatch 被丢弃，
    //   进度条永远停在 0。
    //   修复：TrackTransitioned 后调用 engine.syncGaplessTransition()。
    // ===========================================================================

    @Test
    fun `gapless TrackTransitioned calls engine syncGaplessTransition with new generation`() = runTest(testDispatcher) {
        val coordinator = createCoordinator()
        val songs = listOf(createSong(1), createSong(2))
        coordinator.handleIntent(PlaybackIntent.PlayQueue(songs, 0))
        advanceUntilIdle()

        val genBeforeTransition = coordinator.diagnostics.value.currentGeneration

        // 模拟 ExoPlayer Gapless 自然切换到第 2 首
        engineEvents.emit(PlaybackEvent.TrackTransitioned(mediaId = "2"))
        advanceUntilIdle()

        val genAfterTransition = coordinator.diagnostics.value.currentGeneration

        // generation 必须递增
        assert(genAfterTransition > genBeforeTransition) {
            "Gapless TrackTransitioned 后 currentGeneration 应该递增"
        }
        // currentSong 必须更新为第 2 首
        assertEquals(2L, coordinator.state.value.currentSong?.id)
        // Engine.syncGaplessTransition 必须被调用，携带新 generation
        coVerify(exactly = 1) {
            engine.syncGaplessTransition(
                newGeneration = genAfterTransition,
                newRequestId = coordinator.diagnostics.value.currentRequestId,
                newSongId = 2L,
            )
        }
    }

    @Test
    fun `gapless TrackTransitioned then new generation position is accepted`() = runTest(testDispatcher) {
        val coordinator = createCoordinator()
        val songs = listOf(createSong(1), createSong(2))
        coordinator.handleIntent(PlaybackIntent.PlayQueue(songs, 0))
        advanceUntilIdle()

        // 模拟 A 播放中 position 更新
        val genA = coordinator.diagnostics.value.currentGeneration
        engineEvents.emit(PlaybackEvent.PhysicalPositionUpdated(genA, 30_000L, 40_000L))
        advanceUntilIdle()
        assertEquals(30_000L, coordinator.state.value.positionMs)

        // 模拟 Gapless 切换到 B
        engineEvents.emit(PlaybackEvent.TrackTransitioned(mediaId = "2"))
        advanceUntilIdle()
        val genB = coordinator.diagnostics.value.currentGeneration

        // 切歌后 positionMs 应重置为 0（syncQueueState 会重置）
        assertEquals(0L, coordinator.state.value.positionMs)

        // 新 generation 的 position 事件必须被接受（P0 修复核心验证）
        engineEvents.emit(PlaybackEvent.PhysicalPositionUpdated(genB, 5_000L, 8_000L))
        advanceUntilIdle()

        assertEquals(
            5_000L,
            coordinator.state.value.positionMs,
            "Gapless 切歌后来自新 generation($genB) 的 position 事件必须被接受",
        )
    }

    @Test
    fun `gapless TrackTransitioned then old generation position is still discarded`() = runTest(testDispatcher) {
        val coordinator = createCoordinator()
        val songs = listOf(createSong(1), createSong(2))
        coordinator.handleIntent(PlaybackIntent.PlayQueue(songs, 0))
        advanceUntilIdle()

        val genA = coordinator.diagnostics.value.currentGeneration

        // Gapless 切换到 B，generation 递增
        engineEvents.emit(PlaybackEvent.TrackTransitioned(mediaId = "2"))
        advanceUntilIdle()

        val genB = coordinator.diagnostics.value.currentGeneration
        assert(genB > genA)

        // 来自旧 generation（A 歌曲）的残余 position 事件仍必须被丢弃
        engineEvents.emit(PlaybackEvent.PhysicalPositionUpdated(genA, 99_999L, 99_999L))
        advanceUntilIdle()

        assertEquals(
            0L,
            coordinator.state.value.positionMs,
            "Gapless 切歌后来自旧 generation($genA) 的 position 事件必须被丢弃",
        )
    }

    @Test
    fun `seek TrackTransitioned reason 1 updates currentSong to target song`() = runTest(testDispatcher) {
        val coordinator = createCoordinator()
        val songs = listOf(createSong(1), createSong(2))
        coordinator.handleIntent(PlaybackIntent.PlayQueue(songs, 0))
        advanceUntilIdle()

        // 模拟 ExoPlayer 收到系统通知栏 / 外部指令 seek 切换到第 2 首 (reason = 1)
        engineEvents.emit(
            PlaybackEvent.TrackTransitioned(
                mediaId = "2",
                reason = androidx.media3.common.Player.MEDIA_ITEM_TRANSITION_REASON_SEEK,
            )
        )
        advanceUntilIdle()

        // currentSong 必须更新为第 2 首，彻底杜绝系统通知栏在播 B 歌而 App 界面停留在 A 歌的 Bug
        assertEquals(2L, coordinator.state.value.currentSong?.id)
    }

    @Test
    fun `rapid active switching A to B to C to D only leaves D current song and rejects stale positions`() = runTest(testDispatcher) {
        val coordinator = createCoordinator()
        val songs = (1L..4L).map { createSong(it) }
        coordinator.handleIntent(PlaybackIntent.PlayQueue(songs, 0))
        advanceUntilIdle()

        val genA = coordinator.diagnostics.value.currentGeneration

        // 快速连续主动切歌 A→B→C→D（每次等待超过 debounce 300ms）
        Thread.sleep(350)
        coordinator.handleIntent(PlaybackIntent.Next)
        advanceUntilIdle()
        val genB = coordinator.diagnostics.value.currentGeneration

        Thread.sleep(350)
        coordinator.handleIntent(PlaybackIntent.Next)
        advanceUntilIdle()
        val genC = coordinator.diagnostics.value.currentGeneration

        Thread.sleep(350)
        coordinator.handleIntent(PlaybackIntent.Next)
        advanceUntilIdle()
        val genD = coordinator.diagnostics.value.currentGeneration

        // 最终 currentSong 必须是 D（第 4 首）
        assertEquals(4L, coordinator.state.value.currentSong?.id)

        // generation 严格递增
        assert(genA < genB && genB < genC && genC < genD) {
            "每次主动切歌 generation 必须严格递增: A=$genA B=$genB C=$genC D=$genD"
        }

        // A/B/C 的残余 position 事件不得影响 D
        listOf(genA, genB, genC).forEach { staleGen ->
            engineEvents.emit(PlaybackEvent.PhysicalPositionUpdated(staleGen, 99_000L, 99_000L))
        }
        advanceUntilIdle()

        assertEquals(
            0L,
            coordinator.state.value.positionMs,
            "快速切歌后 A/B/C 旧 position 不得写入 D",
        )

        // D 的 position 正常被接受
        engineEvents.emit(PlaybackEvent.PhysicalPositionUpdated(genD, 2_500L, 5_000L))
        advanceUntilIdle()
        assertEquals(2_500L, coordinator.state.value.positionMs)
    }

    @Test
    fun `pause stops isPlaying and resume allows position updates again`() = runTest(testDispatcher) {
        val coordinator = createCoordinator()
        val songs = listOf(createSong(1))
        coordinator.handleIntent(PlaybackIntent.PlayQueue(songs, 0))
        advanceUntilIdle()

        val gen = coordinator.diagnostics.value.currentGeneration

        // 播放中 position 正常更新
        engineEvents.emit(PlaybackEvent.IsPlayingChanged(true))
        engineEvents.emit(PlaybackEvent.PhysicalPositionUpdated(gen, 10_000L, 20_000L))
        advanceUntilIdle()
        assertEquals(10_000L, coordinator.state.value.positionMs)
        assertEquals(true, coordinator.state.value.isPlaying)

        // 暂停
        engineEvents.emit(PlaybackEvent.IsPlayingChanged(false))
        advanceUntilIdle()
        assertEquals(false, coordinator.state.value.isPlaying)
        // position 保持不变
        assertEquals(10_000L, coordinator.state.value.positionMs)

        // 恢复播放，position 继续更新
        engineEvents.emit(PlaybackEvent.IsPlayingChanged(true))
        engineEvents.emit(PlaybackEvent.PhysicalPositionUpdated(gen, 15_000L, 25_000L))
        advanceUntilIdle()

        assertEquals(true, coordinator.state.value.isPlaying)
        assertEquals(15_000L, coordinator.state.value.positionMs)
    }

    @Test
    fun `stale StatusChanged events from old generation are discarded and do not corrupt Resolving FSM`() = runTest(testDispatcher) {
        val coordinator = createCoordinator()
        val songs = listOf(createSong(1), createSong(2))
        coordinator.handleIntent(PlaybackIntent.PlayQueue(songs, 0))
        advanceUntilIdle()

        val gen1 = coordinator.diagnostics.value.currentGeneration
        assertEquals(PlaybackStatus.Resolving, coordinator.state.value.status)

        // 模拟来自旧代际 (gen0) 的残留 Switching 和 Playing 事件
        engineEvents.emit(PlaybackEvent.StatusChanged(PlaybackStatus.Switching, generation = 0L - 1))
        engineEvents.emit(PlaybackEvent.StatusChanged(PlaybackStatus.Playing, generation = 0L - 1))
        advanceUntilIdle()

        // 状态应安全保持在 Resolving，旧事件被丢弃，未触发非法转移
        assertEquals(PlaybackStatus.Resolving, coordinator.state.value.status)

        // 当前代际的合法事件顺利推进状态机：Resolving -> Preparing -> Buffering -> Playing
        engineEvents.emit(PlaybackEvent.StatusChanged(PlaybackStatus.Preparing, generation = gen1))
        advanceUntilIdle()
        assertEquals(PlaybackStatus.Preparing, coordinator.state.value.status)

        engineEvents.emit(PlaybackEvent.StatusChanged(PlaybackStatus.Buffering, generation = gen1))
        advanceUntilIdle()
        assertEquals(PlaybackStatus.Buffering, coordinator.state.value.status)

        engineEvents.emit(PlaybackEvent.StatusChanged(PlaybackStatus.Playing, generation = gen1))
        advanceUntilIdle()
        assertEquals(PlaybackStatus.Playing, coordinator.state.value.status)
    }

    @Test
    fun `TogglePlayPause during Resolving does not trigger illegal transition to Playing`() = runTest(testDispatcher) {
        val coordinator = createCoordinator()
        val songs = listOf(createSong(1))
        coordinator.handleIntent(PlaybackIntent.PlayQueue(songs, 0))
        advanceUntilIdle()

        assertEquals(PlaybackStatus.Resolving, coordinator.state.value.status)

        // 在 Resolving 阶段触发 TogglePlayPause，不应强制将状态变为 Playing
        coordinator.handleIntent(PlaybackIntent.TogglePlayPause)
        advanceUntilIdle()

        assertEquals(PlaybackStatus.Resolving, coordinator.state.value.status)
    }

    @Test
    fun `regression A - Stopped with currentSong - TogglePlayPause dispatches PlayPlan instead of direct engine play`() = runTest(testDispatcher) {
        val coordinator = createCoordinator()
        val songs = listOf(createSong(1, "渡情"))
        coordinator.handleIntent(PlaybackIntent.PlayQueue(songs, 0))
        advanceUntilIdle()

        // 停止播放进入 Stopped 状态，保留 currentSong
        coordinator.handleIntent(PlaybackIntent.Stop)
        advanceUntilIdle()
        assertEquals(PlaybackStatus.Stopped, coordinator.state.value.status)
        assertNotNull(coordinator.state.value.currentSong)

        // 在 Stopped 状态下点击 TogglePlayPause
        coordinator.handleIntent(PlaybackIntent.TogglePlayPause)
        advanceUntilIdle()

        // 验证：必须触发 dispatchPlayPlan 进入 Resolving，而不是在 Stopped 状态下调用 transitionStatus(Playing)
        assertEquals(PlaybackStatus.Resolving, coordinator.state.value.status)
        coVerify(atLeast = 2) { engine.executePlan(any()) }
    }

    @Test
    fun `regression B - Stopped with currentSong - Play intent dispatches PlayPlan`() = runTest(testDispatcher) {
        val coordinator = createCoordinator()
        val songs = listOf(createSong(1, "渡情"))
        coordinator.handleIntent(PlaybackIntent.PlayQueue(songs, 0))
        advanceUntilIdle()

        coordinator.handleIntent(PlaybackIntent.Stop)
        advanceUntilIdle()
        assertEquals(PlaybackStatus.Stopped, coordinator.state.value.status)

        // 在 Stopped 状态下派发 Play 意图
        coordinator.handleIntent(PlaybackIntent.Play)
        advanceUntilIdle()

        // 验证重新建立播放计划并进入 Resolving
        assertEquals(PlaybackStatus.Resolving, coordinator.state.value.status)
        coVerify(atLeast = 2) { engine.executePlan(any()) }
    }

    @Test
    fun `regression C - Stopped status discards stale Switching event without ILLEGAL_TRANSITION`() = runTest(testDispatcher) {
        val coordinator = createCoordinator()
        val songs = listOf(createSong(1))
        coordinator.handleIntent(PlaybackIntent.PlayQueue(songs, 0))
        advanceUntilIdle()

        coordinator.handleIntent(PlaybackIntent.Stop)
        advanceUntilIdle()
        assertEquals(PlaybackStatus.Stopped, coordinator.state.value.status)

        // 发射来自旧曲目的 Switching 事件
        engineEvents.emit(PlaybackEvent.StatusChanged(PlaybackStatus.Switching, generation = 0L))
        advanceUntilIdle()

        // 验证事件被安全丢弃，状态机依然维持 Stopped
        assertEquals(PlaybackStatus.Stopped, coordinator.state.value.status)
    }

    @Test
    fun `regression D - Playing status with current song STATE_ENDED transitions naturally`() = runTest(testDispatcher) {
        val coordinator = createCoordinator()
        val songs = listOf(createSong(1), createSong(2))
        coordinator.handleIntent(PlaybackIntent.PlayQueue(songs, 0))
        advanceUntilIdle()

        val gen = coordinator.diagnostics.value.currentGeneration
        engineEvents.emit(PlaybackEvent.StatusChanged(PlaybackStatus.Preparing, generation = gen))
        engineEvents.emit(PlaybackEvent.StatusChanged(PlaybackStatus.Playing, generation = gen))
        advanceUntilIdle()
        assertEquals(PlaybackStatus.Playing, coordinator.state.value.status)

        // 当前歌曲自然播放结束，发射合法 Switching 事件
        engineEvents.emit(PlaybackEvent.StatusChanged(PlaybackStatus.Switching, generation = gen))
        advanceUntilIdle()
        assertEquals(PlaybackStatus.Switching, coordinator.state.value.status)
    }

    @Test
    fun `regression E - Rapid A to B to C does not allow stale events to corrupt current state`() = runTest(testDispatcher) {
        val coordinator = createCoordinator()
        val songs = listOf(createSong(1), createSong(2), createSong(3))
        coordinator.handleIntent(PlaybackIntent.PlayQueue(songs, 0))
        advanceUntilIdle()
        val genA = coordinator.diagnostics.value.currentGeneration

        // 切到 B
        coordinator.handleIntent(PlaybackIntent.PlaySong(songs[1]))
        advanceUntilIdle()
        val genB = coordinator.diagnostics.value.currentGeneration

        // 模拟 A 的晚到事件，必须被丢弃
        engineEvents.emit(PlaybackEvent.StatusChanged(PlaybackStatus.Playing, generation = genA))
        engineEvents.emit(PlaybackEvent.StatusChanged(PlaybackStatus.Switching, generation = genA))
        advanceUntilIdle()
        assertEquals(PlaybackStatus.Resolving, coordinator.state.value.status)

        // 切到 C
        coordinator.handleIntent(PlaybackIntent.PlaySong(songs[2]))
        advanceUntilIdle()
        val genC = coordinator.diagnostics.value.currentGeneration

        // 模拟 B 的晚到事件，必须被丢弃
        engineEvents.emit(PlaybackEvent.StatusChanged(PlaybackStatus.Playing, generation = genB))
        advanceUntilIdle()
        assertEquals(PlaybackStatus.Resolving, coordinator.state.value.status)

        // C 的合法事件顺利推进
        engineEvents.emit(PlaybackEvent.StatusChanged(PlaybackStatus.Preparing, generation = genC))
        advanceUntilIdle()
        assertEquals(PlaybackStatus.Preparing, coordinator.state.value.status)

        engineEvents.emit(PlaybackEvent.StatusChanged(PlaybackStatus.Playing, generation = genC))
        advanceUntilIdle()
        assertEquals(PlaybackStatus.Playing, coordinator.state.value.status)
    }

    @Test
    fun `regression F - Stopped to playing full lifecycle Stopped to Resolving to Preparing to Playing`() = runTest(testDispatcher) {
        val coordinator = createCoordinator()
        val songs = listOf(createSong(1, "渡情"))
        coordinator.handleIntent(PlaybackIntent.PlayQueue(songs, 0))
        advanceUntilIdle()

        coordinator.handleIntent(PlaybackIntent.Stop)
        advanceUntilIdle()
        assertEquals(PlaybackStatus.Stopped, coordinator.state.value.status)

        // 用户点击播放，从 Stopped 重新调度进入 Resolving
        coordinator.handleIntent(PlaybackIntent.TogglePlayPause)
        advanceUntilIdle()
        assertEquals(PlaybackStatus.Resolving, coordinator.state.value.status)

        val newGen = coordinator.diagnostics.value.currentGeneration

        // Preparing
        engineEvents.emit(PlaybackEvent.StatusChanged(PlaybackStatus.Preparing, generation = newGen))
        advanceUntilIdle()
        assertEquals(PlaybackStatus.Preparing, coordinator.state.value.status)

        // Buffering
        engineEvents.emit(PlaybackEvent.StatusChanged(PlaybackStatus.Buffering, generation = newGen))
        advanceUntilIdle()
        assertEquals(PlaybackStatus.Buffering, coordinator.state.value.status)

        // Playing
        engineEvents.emit(PlaybackEvent.StatusChanged(PlaybackStatus.Playing, generation = newGen))
        advanceUntilIdle()
        assertEquals(PlaybackStatus.Playing, coordinator.state.value.status)
    }

    @Test
    fun `regression G - track switching resets isPlaying to false during transition`() = runTest(testDispatcher) {
        val coordinator = createCoordinator()
        val songs = listOf(createSong(1, "Song 1"), createSong(2, "Song 2"))
        coordinator.handleIntent(PlaybackIntent.PlayQueue(songs, 0))
        advanceUntilIdle()

        // 模拟第 1 首开始发声播放
        engineEvents.emit(PlaybackEvent.IsPlayingChanged(true))
        advanceUntilIdle()
        assertEquals(true, coordinator.state.value.isPlaying)

        // 用户切换到第 2 首
        coordinator.handleIntent(PlaybackIntent.PlaySong(songs[1]))
        advanceUntilIdle()

        // 切歌过渡期间 isPlaying 必须被立即重置为 false，杜绝 UI 误显播放中
        assertEquals(false, coordinator.state.value.isPlaying)
        assertEquals(2L, coordinator.state.value.currentSong?.id)

        // 直到底层真正发声播放第 2 首
        engineEvents.emit(PlaybackEvent.IsPlayingChanged(true))
        advanceUntilIdle()
        assertEquals(true, coordinator.state.value.isPlaying)
    }

    @Test
    fun `test init queue intent sets queue in stopped status and does not dispatch plan to engine`() = runTest(testDispatcher) {
        val coordinator = createCoordinator()

        val songs = listOf(createSong(1), createSong(2))
        coordinator.handleIntent(PlaybackIntent.InitQueue(songs, 0))
        advanceUntilIdle()

        assertEquals(1L, coordinator.state.value.currentSong?.id)
        assertEquals(PlaybackStatus.Stopped, coordinator.state.value.status)
        assertEquals(false, coordinator.state.value.isPlaying)
        assertEquals(2, coordinator.state.value.queue.size)
        // Ensure engine.executePlan was NEVER called!
        coVerify(exactly = 0) { engine.executePlan(any()) }
    }
}


