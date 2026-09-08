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
}

