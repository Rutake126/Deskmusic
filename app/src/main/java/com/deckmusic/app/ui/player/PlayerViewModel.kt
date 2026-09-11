package com.deckmusic.app.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.deckmusic.app.data.cover.manager.CoverSearchManager
import com.deckmusic.app.data.cover.model.CoverSearchRequest
import com.deckmusic.app.data.cover.model.CoverSearchStatus
import com.deckmusic.app.data.model.LyricsCandidate
import com.deckmusic.app.data.model.Song
import com.deckmusic.app.data.repository.LyricsRepository
import com.deckmusic.app.data.repository.MusicRepository
import com.deckmusic.app.data.repository.PlaybackSettingsRepository
import com.deckmusic.app.playback.coordinator.PlaybackCoordinator
import com.deckmusic.app.playback.model.PlaybackIntent
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * 全屏播放器 + 迷你播放器共享的 ViewModel (v2.3 极简 UI 观察者)。
 *
 * 核心架构职责：
 * 1. 彻底解耦 ExoPlayer，退回纯 UI 观察者：订阅 [PlaybackCoordinator.state]，驱动 [PlayerUiState]。
 * 2. 外部所有交互操作封装为 [PlaybackIntent]，单向派发至 Coordinator 有界串行管道。
 * 3. 负责纯表现层状态：歌词渲染、封面补全检索、全屏/队列抽屉展开与睡眠定时器。
 */
@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val coordinator: PlaybackCoordinator,
    private val lyricsRepository: LyricsRepository,
    private val musicRepository: MusicRepository,
    private val playbackSettingsRepository: PlaybackSettingsRepository,
    private val coverSearchManager: CoverSearchManager,
    private val sourceHealthManager: com.deckmusic.app.data.playback.SourceHealthManager,
) : ViewModel() {

    companion object {
        fun nextPlayMode(mode: PlayMode): PlayMode = when (mode) {
            PlayMode.LOOP -> PlayMode.SINGLE
            PlayMode.SINGLE -> PlayMode.SHUFFLE
            PlayMode.SHUFFLE -> PlayMode.LOOP
        }
    }

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private var sleepTimerJob: Job? = null
    private var coverSearchJob: Job? = null
    private var lastConsumedErrorMessage: String? = null

    init {
        // 观察全局音源健康状态
        viewModelScope.launch {
            sourceHealthManager.sourceStatuses.collect { statusMap ->
                _state.update { current ->
                    current.copy(sourceStatuses = statusMap.mapValues { it.value.status })
                }
            }
        }

        // 观察底层 Coordinator 物理与业务状态
        viewModelScope.launch {
            coordinator.state.collect { playbackState ->
                val prevSong = _state.value.currentSong
                val newSong = playbackState.currentSong
                val songChanged = prevSong?.id != newSong?.id

                val rawError = playbackState.errorMessage ?: playbackState.skippedSongsHint
                val newError = if (!rawError.isNullOrBlank()) {
                    if (rawError != lastConsumedErrorMessage) {
                        rawError
                    } else {
                        null
                    }
                } else {
                    lastConsumedErrorMessage = null
                    null
                }

                // 状态门禁：切歌与准备过渡期（Resolving / Preparing / Switching）且尚未正式发声时，抑制脏进度闪跳
                val isTransitioning = (playbackState.status == com.deckmusic.app.playback.model.PlaybackStatus.Resolving ||
                    playbackState.status == com.deckmusic.app.playback.model.PlaybackStatus.Preparing ||
                    playbackState.status == com.deckmusic.app.playback.model.PlaybackStatus.Switching) &&
                    !playbackState.isPlaying
                val safeProgress = if (isTransitioning) 0L else playbackState.positionMs
                val safeIsPlaying = playbackState.isPlaying && !isTransitioning

                _state.update { current ->
                    current.copy(
                        currentSong = newSong,
                        queue = playbackState.queue,
                        isPlaying = safeIsPlaying,
                        progressMs = safeProgress,
                        durationMs = playbackState.durationMs,
                        volume = playbackState.volume,
                        playMode = playbackState.playMode,
                        playbackErrorMessage = newError ?: current.playbackErrorMessage,
                    )
                }

                if (songChanged && newSong != null) {
                    lastConsumedErrorMessage = null
                    musicPlayed(newSong)
                    loadCachedLyrics(newSong)
                    loadLyricOffset(newSong)
                    updateFavoriteState(newSong)
                    triggerCoverSearchIfMissing(newSong)
                }
            }
        }
    }

    // region 播放意图派发

    fun playFromQueue(queue: List<Song>, startIndex: Int) {
        if (queue.isEmpty() || startIndex !in queue.indices) return
        lastConsumedErrorMessage = null
        _state.update {
            it.copy(
                playbackErrorMessage = null,
                lyrics = LyricsUiState.Loading,
                lyricCandidates = emptyList(),
                showLyricCandidateSheet = false,
            )
        }
        coordinator.handleIntent(PlaybackIntent.DismissError)
        coordinator.handleIntent(PlaybackIntent.PlayQueue(queue, startIndex))
    }

    fun initializeQueueIfIdle(queue: List<Song>) {
        if (queue.isEmpty() || _state.value.currentSong != null) return
        val settings = playbackSettingsRepository.settings.value
        val startIndex = settings.lastSongId
            ?.let { id -> queue.indexOfFirst { it.id == id }.takeIf { it >= 0 } }
            ?: 0
        coordinator.handleIntent(PlaybackIntent.PlayQueue(queue, startIndex))
    }

    fun togglePlayPause() {
        coordinator.handleIntent(PlaybackIntent.TogglePlayPause)
    }

    fun next() {
        coordinator.handleIntent(PlaybackIntent.Next)
    }

    fun previous() {
        coordinator.handleIntent(PlaybackIntent.Previous)
    }

    fun seekTo(positionMs: Long) {
        val pos = positionMs.coerceAtLeast(0L)
        _state.update { it.copy(progressMs = pos) }
        coordinator.handleIntent(PlaybackIntent.SeekTo(pos))
        _state.value.currentSong?.let { song ->
            viewModelScope.launch {
                playbackSettingsRepository.setLastPlaybackState(song.id, pos)
            }
        }
    }

    fun setVolume(volume: Float) {
        val v = volume.coerceIn(0f, 1f)
        _state.update { it.copy(volume = v) }
        coordinator.handleIntent(PlaybackIntent.SetVolume(v))
        viewModelScope.launch {
            playbackSettingsRepository.setVolume(v)
        }
    }

    fun cyclePlayMode() {
        val nextMode = when (_state.value.playMode) {
            PlayMode.LOOP -> PlayMode.SINGLE
            PlayMode.SINGLE -> PlayMode.SHUFFLE
            PlayMode.SHUFFLE -> PlayMode.LOOP
        }
        _state.update { it.copy(playMode = nextMode) }
        coordinator.handleIntent(PlaybackIntent.SetPlayMode(nextMode))
        viewModelScope.launch {
            playbackSettingsRepository.setPlayModeName(nextMode.name)
        }
    }

    fun removeFromQueue(songId: Long) {
        coordinator.handleIntent(PlaybackIntent.RemoveFromQueue(songId))
    }

    fun clearQueue() {
        coordinator.handleIntent(PlaybackIntent.ClearQueue)
    }

    fun addToQueue(song: Song) {
        coordinator.handleIntent(PlaybackIntent.AddToQueue(song, playNext = false))
    }

    fun playNext(song: Song) {
        coordinator.handleIntent(PlaybackIntent.AddToQueue(song, playNext = true))
    }

    fun updateSongMetadata(songId: Long, title: String, artist: String) {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim().ifEmpty { "未知艺术家" }
        if (cleanTitle.isEmpty()) return

        _state.update { current ->
            val cur = if (current.currentSong?.id == songId) {
                current.currentSong.copy(title = cleanTitle, artist = cleanArtist)
            } else {
                current.currentSong
            }
            val queue = current.queue.map { song ->
                if (song.id == songId) song.copy(title = cleanTitle, artist = cleanArtist) else song
            }
            current.copy(queue = queue, currentSong = cur)
        }
    }

    // endregion

    // region UI 抽屉与表现层控制

    fun expandFullPlayer() {
        _state.update { it.copy(isFullPlayerExpanded = true) }
    }

    fun expandQueue() {
        _state.update {
            it.copy(
                isFullPlayerExpanded = true,
                queueSheetRequest = it.queueSheetRequest + 1L,
            )
        }
    }

    fun collapseFullPlayer() {
        _state.update { it.copy(isFullPlayerExpanded = false) }
    }

    fun toggleFavorite() {
        val song = _state.value.currentSong ?: return
        val next = !_state.value.isFavorite
        _state.update { it.copy(isFavorite = next) }
        viewModelScope.launch {
            musicRepository.setFavorite(song.id, next)
        }
    }

    fun setVisualizerStyle(style: VisualizerStyle) {
        _state.update { it.copy(visualizerStyle = style) }
    }

    fun searchLyricsNow() {
        val song = _state.value.currentSong ?: return
        _state.update {
            it.copy(
                lyrics = LyricsUiState.Loading,
                lyricCandidates = emptyList(),
                showLyricCandidateSheet = false,
            )
        }
        viewModelScope.launch {
            lyricsRepository.searchLyrics(song)
                .onSuccess { candidates ->
                    _state.update { current ->
                        if (current.currentSong?.id == song.id) {
                            if (candidates.isEmpty()) {
                                current.copy(lyrics = LyricsUiState.Empty, showLyricCandidateSheet = false)
                            } else {
                                current.copy(
                                    lyrics = LyricsUiState.Empty,
                                    lyricCandidates = candidates,
                                    showLyricCandidateSheet = true,
                                )
                            }
                        } else current
                    }
                }
                .onFailure { e ->
                    _state.update { current ->
                        if (current.currentSong?.id == song.id) {
                            current.copy(lyrics = LyricsUiState.Error(e.message ?: "No lyrics found"))
                        } else current
                    }
                }
        }
    }

    fun selectLyricCandidate(candidate: LyricsCandidate) {
        val song = _state.value.currentSong ?: return
        val fullLyrics = candidate.lyrics
            ?: candidate.rawLyrics.takeIf { it.isNotBlank() }?.let(com.deckmusic.app.data.lyrics.LyricsParser::parse)
            ?: com.deckmusic.app.data.model.Lyrics.fromLines(candidate.lines)
        _state.update {
            it.copy(
                lyrics = LyricsUiState.Loaded(fullLyrics),
                lyricCandidates = emptyList(),
                showLyricCandidateSheet = false,
            )
        }
        viewModelScope.launch {
            lyricsRepository.saveSelectedLyrics(song, candidate)
        }
    }

    fun saveManualLyrics(rawLyrics: String) {
        val song = _state.value.currentSong ?: return
        viewModelScope.launch {
            lyricsRepository.saveManualLyrics(song, rawLyrics)
                .onSuccess {
                    val parsedLyrics = com.deckmusic.app.data.lyrics.LyricsParser.parse(rawLyrics)
                    _state.update { current ->
                        if (current.currentSong?.id == song.id) {
                            current.copy(lyrics = LyricsUiState.Loaded(parsedLyrics), showLyricCandidateSheet = false)
                        } else current
                    }
                }
                .onFailure { e ->
                    _state.update { current ->
                        if (current.currentSong?.id == song.id) {
                            current.copy(lyrics = LyricsUiState.Error(e.message ?: "Invalid lyrics"))
                        } else current
                    }
                }
        }
    }


    fun dismissLyricCandidateSheet() {
        _state.update { it.copy(showLyricCandidateSheet = false) }
    }

    fun consumePlaybackError() {
        val current = _state.value.playbackErrorMessage
        if (!current.isNullOrBlank()) {
            lastConsumedErrorMessage = current
        }
        _state.update { it.copy(playbackErrorMessage = null) }
        coordinator.handleIntent(PlaybackIntent.DismissError)
    }

    fun retryPlayback() {
        lastConsumedErrorMessage = null
        _state.update { it.copy(playbackErrorMessage = null) }
        coordinator.handleIntent(PlaybackIntent.RetryFromError)
    }

    fun adjustLyricOffset(deltaMs: Long) {
        val song = _state.value.currentSong ?: return
        val next = (_state.value.lyricOffsetMs + deltaMs).coerceIn(-10_000L, 10_000L)
        _state.update { it.copy(lyricOffsetMs = next) }
        viewModelScope.launch {
            lyricsRepository.setLyricOffsetMs(song, next)
        }
    }

    fun startSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            _state.update { it.copy(isSleepTimerActive = false) }
            return
        }
        _state.update { it.copy(isSleepTimerActive = true) }
        sleepTimerJob = viewModelScope.launch {
            delay(minutes * 60_000L)
            coordinator.handleIntent(PlaybackIntent.Pause)
            _state.update { it.copy(isSleepTimerActive = false) }
        }
    }

    // endregion

    // region 内部辅助

    private fun musicPlayed(song: Song) {
        viewModelScope.launch {
            musicRepository.recordPlayback(song)
        }
    }

    private fun loadCachedLyrics(song: Song) {
        viewModelScope.launch {
            _state.update { current ->
                if (current.currentSong?.id == song.id) {
                    current.copy(lyrics = LyricsUiState.Loading)
                } else current
            }
            val cached = lyricsRepository.getLyrics(song)
            if (cached != null && cached.isNotEmpty) {
                _state.update { current ->
                    if (current.currentSong?.id == song.id) {
                        current.copy(lyrics = LyricsUiState.Loaded(cached))
                    } else current
                }
            } else {
                _state.update { current ->
                    if (current.currentSong?.id == song.id) {
                        current.copy(lyrics = LyricsUiState.Idle)
                    } else current
                }
            }
        }
    }


    private fun loadLyricOffset(song: Song) {
        viewModelScope.launch {
            val offset = lyricsRepository.getLyricOffsetMs(song)
            _state.update { current ->
                if (current.currentSong?.id == song.id) {
                    current.copy(lyricOffsetMs = offset)
                } else current
            }
        }
    }

    private fun updateFavoriteState(song: Song) {
        viewModelScope.launch {
            val favorites = musicRepository.getFavoriteSongIds()
            val fav = favorites.contains(song.id)
            _state.update { current ->
                if (current.currentSong?.id == song.id) {
                    current.copy(isFavorite = fav)
                } else current
            }
        }
    }

    private fun triggerCoverSearchIfMissing(song: Song) {
        if (song.albumArtUri != null) return
        coverSearchJob?.cancel()
        coverSearchJob = viewModelScope.launch {
            val req = CoverSearchRequest(
                title = song.title,
                artist = song.artist,
                album = song.album,
                durationMs = song.durationMs,
            )
            val status = coverSearchManager.search(req)
            if (status is CoverSearchStatus.Success) {
                val file = java.io.File(status.path)
                if (file.exists()) {
                    val uri = android.net.Uri.fromFile(file)
                    _state.update { current ->
                        if (current.currentSong?.id == song.id) {
                            current.copy(currentSong = current.currentSong.copy(albumArtUri = uri))
                        } else current
                    }
                }
            }
        }
    }

    // endregion
}
