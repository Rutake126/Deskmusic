package com.deckmusic.app.ui.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import com.deckmusic.app.data.model.LyricsCandidate
import com.deckmusic.app.data.model.Song
import com.deckmusic.app.data.repository.LyricsRepository
import com.deckmusic.app.data.repository.MusicRepository
import com.deckmusic.app.data.repository.PlaybackSettingsRepository
import com.deckmusic.app.service.PlayerControllerHolder
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 全屏播放器 + 迷你播放器共享的 ViewModel。
 *
 * 职责：
 * - 维护单一 [PlayerUiState]（Req 13.3、13.4、13.6）。
 * - 通过 [PlayerControllerHolder] 与 Media3 [androidx.media3.session.MediaController] 通信，
 *   对 ExoPlayer 发出 play / pause / seek / setVolume / setMediaItems 等命令（Req 9.6）。
 * - 实现 [Player.Listener] 的 [onIsPlayingChanged] 与 [onMediaItemTransition]，把外部播放状态
 *   反向同步回 [PlayerUiState]（Req 9.7、9.8）。
 * - 在 `isPlaying && currentSong != null` 时驱动 1000ms 周期协程刷新 `progressMs`（Req 8.13）。
 *
 * 线程模型：所有 [MediaController] 调用使用 [viewModelScope]（默认 Main 调度器），
 * 与 Media3 的应用 looper 期望一致。状态变更全部走 [MutableStateFlow.update]，
 * 永不暴露可变引用（Req 13.6）。
 */
@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val controllerHolder: PlayerControllerHolder,
    private val lyricsRepository: LyricsRepository,
    private val musicRepository: MusicRepository,
    private val playbackSettingsRepository: PlaybackSettingsRepository,
) : ViewModel(), Player.Listener {

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    /**
     * 当前活跃的播放队列。`onMediaItemTransition` 收到回调后，通过 `mediaId` 在此查找
     * 对应的 [Song] 并更新 [PlayerUiState.currentSong]。
     *
     * 仅由 ViewModel 内部读写，故无需额外同步：所有写入点（playFromQueue / next / previous）
     * 都在 main 协程上发生。
     */
    private var currentQueue: List<Song> = emptyList()

    /** 进度轮询协程；仅在 `isPlaying && currentSong != null` 时活跃（Req 8.13）。 */
    private var progressJob: Job? = null
    private var transitionJob: Job? = null
    private var sleepTimerJob: Job? = null

    init {
        // 注册到 controller。Holder 会在底层 MediaController 连接成功后自动转发。
        controllerHolder.addListener(this)

        // 监听状态：仅在 playing && song 存在时启动 1000ms 周期协程刷新进度。
        viewModelScope.launch {
            _state
                .map { it.isPlaying && it.currentSong != null }
                .distinctUntilChanged()
                .collect { shouldPoll ->
                    progressJob?.cancel()
                    if (shouldPoll) {
                        progressJob = launch { runProgressPolling() }
                    } else {
                        progressJob = null
                    }
                }
        }
        viewModelScope.launch {
            playbackSettingsRepository.settings.collect {
                val c = controllerHolder.awaitController()
                val mode = runCatching { PlayMode.valueOf(it.playModeName) }.getOrDefault(PlayMode.LOOP)
                _state.update { current ->
                    current.copy(
                        volume = it.volume,
                        playMode = mode,
                    )
                }
                c.volume = it.volume
                applyPlayMode(c, mode)
            }
        }
    }

    // region 公共 API

    /**
     * 用 [queue] 替换当前播放队列并从 [startIndex] 开始播放（Req 5.10、7.2）。
     *
     * 如 [queue] 为空或 [startIndex] 越界则静默忽略。
     */
    fun playFromQueue(queue: List<Song>, startIndex: Int) {
        if (queue.isEmpty() || startIndex !in queue.indices) return
        currentQueue = queue
        val initial = queue[startIndex]
        musicPlayed(initial)
        _state.update {
            it.copy(
                currentSong = initial,
                queue = queue,
                durationMs = initial.durationMs,
                progressMs = 0L,
                isPlaying = true,
                lyrics = LyricsUiState.Loading,
                lyricCandidates = emptyList(),
                showLyricCandidateSheet = false,
            )
        }
        loadCachedLyrics(initial)
        loadLyricOffset(initial)
        updateFavoriteState(initial)
        viewModelScope.launch {
            val c = controllerHolder.awaitController()
            c.setMediaItems(queue.map { it.toMediaItem() }, startIndex, 0L)
            applyPlayMode(c, _state.value.playMode)
            c.prepare()
            c.volume = _state.value.volume
            c.play()
        }
    }

    /**
     * 首次扫描到歌曲但用户还没有手动选歌时，预载入队列第一首。
     *
     * 这里只设置当前歌曲和 Media3 队列，不调用 play()，避免首次打开应用时自动出声。
     */
    fun initializeQueueIfIdle(queue: List<Song>) {
        if (queue.isEmpty() || _state.value.currentSong != null) return
        currentQueue = queue
        val settings = playbackSettingsRepository.settings.value
        val startIndex = settings.lastSongId
            ?.let { id -> queue.indexOfFirst { it.id == id }.takeIf { it >= 0 } }
            ?: 0
        val initial = queue[startIndex]
        _state.update {
            it.copy(
                currentSong = initial,
                queue = queue,
                durationMs = initial.durationMs,
                progressMs = settings.lastPositionMs.takeIf { initial.id == settings.lastSongId } ?: 0L,
                isPlaying = false,
                lyrics = LyricsUiState.Loading,
                lyricCandidates = emptyList(),
                showLyricCandidateSheet = false,
            )
        }
        loadCachedLyrics(initial)
        loadLyricOffset(initial)
        updateFavoriteState(initial)
        viewModelScope.launch {
            val c = controllerHolder.awaitController()
            c.setMediaItems(queue.map { it.toMediaItem() }, startIndex, _state.value.progressMs)
            applyPlayMode(c, _state.value.playMode)
            c.prepare()
            c.volume = _state.value.volume
        }
    }

    /** 切换播放/暂停（Req 7.7、8.16）。两次连续调用对合（Property 6）。 */
    fun togglePlayPause() {
        if (_state.value.currentSong == null) return
        val target = !_state.value.isPlaying
        _state.update { it.copy(isPlaying = target) }
        viewModelScope.launch {
            val c = controllerHolder.awaitController()
            if (target) c.play() else c.pause()
        }
    }

    /**
     * 切到下一曲（Req 7.8、8.18）。在循环模式下索引 = `(i + 1) mod n`（Property 7）。
     * 当 [currentQueue] 为空或当前曲目不在队列中时静默忽略。
     */
    fun next() {
        val q = currentQueue
        val cur = _state.value.currentSong ?: return
        if (q.isEmpty()) return
        val i = q.indexOfFirst { it.id == cur.id }.takeIf { it >= 0 } ?: return
        val nextIndex = (i + 1) % q.size
        val nextSong = q[nextIndex]
        musicPlayed(nextSong)
        _state.update {
            it.copy(
                currentSong = nextSong,
                durationMs = nextSong.durationMs,
                progressMs = 0L,
                lyrics = LyricsUiState.Loading,
                lyricCandidates = emptyList(),
                showLyricCandidateSheet = false,
            )
        }
        loadCachedLyrics(nextSong)
        loadLyricOffset(nextSong)
        updateFavoriteState(nextSong)
        transitionTo(nextIndex)
    }

    /**
     * 切到上一曲（Req 8.17）。在循环模式下索引 = `(i - 1 + n) mod n`（Property 7）。
     */
    fun previous() {
        val q = currentQueue
        val cur = _state.value.currentSong ?: return
        if (q.isEmpty()) return
        val i = q.indexOfFirst { it.id == cur.id }.takeIf { it >= 0 } ?: return
        val prevIndex = (i - 1 + q.size) % q.size
        val prevSong = q[prevIndex]
        musicPlayed(prevSong)
        _state.update {
            it.copy(
                currentSong = prevSong,
                durationMs = prevSong.durationMs,
                progressMs = 0L,
                lyrics = LyricsUiState.Loading,
                lyricCandidates = emptyList(),
                showLyricCandidateSheet = false,
            )
        }
        loadCachedLyrics(prevSong)
        loadLyricOffset(prevSong)
        updateFavoriteState(prevSong)
        transitionTo(prevIndex)
    }

    /** 跳转到 [positionMs]（Req 8.14）。负值钳到 0。 */
    fun seekTo(positionMs: Long) {
        val pos = positionMs.coerceAtLeast(0L)
        _state.update { it.copy(progressMs = pos) }
        viewModelScope.launch {
            controllerHolder.awaitController().seekTo(pos)
            _state.value.currentSong?.let {
                playbackSettingsRepository.setLastPlaybackState(it.id, pos)
            }
        }
    }

    /**
     * 设置音量直通到 ExoPlayer（Req 8.21、8.22；Property 13）。
     * 输入会被钳到 `[0.0, 1.0]`。
     */
    fun setVolume(volume: Float) {
        val v = volume.coerceIn(0f, 1f)
        _state.update { it.copy(volume = v) }
        viewModelScope.launch {
            controllerHolder.awaitController().volume = v
            playbackSettingsRepository.setVolume(v)
        }
    }

    /**
     * 推进播放模式：`LOOP → SINGLE → SHUFFLE → LOOP`（Req 8.19；Property 12）。
     * 同步更新 Media3 的 repeat / shuffle 行为，避免只有图标变化。
     */
    fun cyclePlayMode() {
        val nextMode = nextPlayMode(_state.value.playMode)
        _state.update { it.copy(playMode = nextMode) }
        viewModelScope.launch {
            applyPlayMode(controllerHolder.awaitController(), nextMode)
            playbackSettingsRepository.setPlayModeName(nextMode.name)
        }
    }

    fun removeFromQueue(songId: Long) {
        val q = currentQueue
        if (q.isEmpty()) return
        val current = _state.value.currentSong
        val nextQueue = q.filterNot { it.id == songId }
        currentQueue = nextQueue
        _state.update { it.copy(queue = nextQueue) }
        viewModelScope.launch {
            val c = controllerHolder.awaitController()
            val index = q.indexOfFirst { it.id == songId }
            if (index >= 0) c.removeMediaItem(index)
            if (current?.id == songId && nextQueue.isNotEmpty()) {
                val next = nextQueue.getOrNull(index.coerceAtMost(nextQueue.lastIndex)) ?: nextQueue.first()
                _state.update { it.copy(currentSong = next, durationMs = next.durationMs, progressMs = 0L) }
                loadCachedLyrics(next)
                loadLyricOffset(next)
                updateFavoriteState(next)
            } else if (nextQueue.isEmpty()) {
                _state.update { it.copy(currentSong = null, isPlaying = false, progressMs = 0L, durationMs = 0L) }
            }
        }
    }

    fun clearQueue() {
        currentQueue = emptyList()
        _state.update {
            it.copy(
                queue = emptyList(),
                currentSong = null,
                isPlaying = false,
                progressMs = 0L,
                durationMs = 0L,
                lyrics = LyricsUiState.Idle,
            )
        }
        viewModelScope.launch {
            controllerHolder.awaitController().clearMediaItems()
        }
    }

    fun addToQueue(song: Song) {
        currentQueue = currentQueue + song
        _state.update { it.copy(queue = currentQueue) }
        viewModelScope.launch {
            controllerHolder.awaitController().addMediaItem(song.toMediaItem())
        }
    }

    fun playNext(song: Song) {
        val current = _state.value.currentSong
        val currentIndex = current?.let { cur -> currentQueue.indexOfFirst { it.id == cur.id } } ?: -1
        val insertIndex = (currentIndex + 1).coerceIn(0, currentQueue.size)
        currentQueue = currentQueue.toMutableList().apply { add(insertIndex, song) }
        _state.update { it.copy(queue = currentQueue) }
        viewModelScope.launch {
            controllerHolder.awaitController().addMediaItem(insertIndex, song.toMediaItem())
        }
    }

    /** 展开全屏播放器抽屉（Req 4.4、7.6）。 */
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

    /** 收起全屏播放器抽屉（Req 8.23）。 */
    fun collapseFullPlayer() {
        _state.update { it.copy(isFullPlayerExpanded = false) }
    }

    /**
     * 切换当前曲目的收藏图标视觉状态（Req 8.2 顶栏右侧）。
     * 仅作用于会话内存，不在本里程碑做持久化。
     */
    fun toggleFavorite() {
        val song = _state.value.currentSong ?: return
        val next = !_state.value.isFavorite
        _state.update { it.copy(isFavorite = next) }
        viewModelScope.launch {
            musicRepository.setFavorite(song.id, next)
        }
    }

    /** 选择视觉化样式标签（Req 8.7、8.8）。 */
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
                                current.copy(
                                    lyrics = LyricsUiState.Empty,
                                    lyricCandidates = emptyList(),
                                    showLyricCandidateSheet = false,
                                )
                            } else {
                                current.copy(
                                    lyrics = LyricsUiState.Empty,
                                    lyricCandidates = candidates,
                                    showLyricCandidateSheet = true,
                                )
                            }
                        } else {
                            current
                        }
                    }
                }
                .onFailure { e ->
                    _state.update { current ->
                        if (current.currentSong?.id == song.id) {
                            current.copy(
                                lyrics = LyricsUiState.Error(e.message ?: "No lyrics found"),
                                lyricCandidates = emptyList(),
                                showLyricCandidateSheet = false,
                            )
                        } else {
                            current
                        }
                    }
                }
        }
    }

    fun selectLyricCandidate(candidate: LyricsCandidate) {
        val song = _state.value.currentSong ?: return
        _state.update {
            it.copy(
                lyrics = LyricsUiState.Loaded(candidate.lines),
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
                .onSuccess { lines ->
                    _state.update { current ->
                        if (current.currentSong?.id == song.id) {
                            current.copy(
                                lyrics = LyricsUiState.Loaded(lines),
                                lyricCandidates = emptyList(),
                                showLyricCandidateSheet = false,
                            )
                        } else {
                            current
                        }
                    }
                }
                .onFailure { e ->
                    _state.update { current ->
                        if (current.currentSong?.id == song.id) {
                            current.copy(
                                lyrics = LyricsUiState.Error(e.message ?: "Invalid lyrics"),
                                lyricCandidates = emptyList(),
                                showLyricCandidateSheet = false,
                            )
                        } else {
                            current
                        }
                    }
                }
        }
    }

    fun dismissLyricCandidateSheet() {
        _state.update { it.copy(showLyricCandidateSheet = false) }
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
        if (minutes <= 0) return
        sleepTimerJob = viewModelScope.launch {
            delay(minutes * 60_000L)
            _state.update { it.copy(isPlaying = false) }
            runCatching {
                controllerHolder.awaitController().pause()
            }
        }
    }

    // endregion

    // region Player.Listener

    /** 同步 ExoPlayer 的 isPlaying 状态到 UI 状态（Req 9.7；Property 15）。 */
    override fun onIsPlayingChanged(isPlaying: Boolean) {
        _state.update { it.copy(isPlaying = isPlaying) }
    }

    /**
     * 同步 ExoPlayer 当前 MediaItem 切换到 UI 状态（Req 9.8；Property 15）。
     *
     * 优先通过 [MediaItem.mediaId]（写入时为 `song.id.toString()`）在 [currentQueue] 中
     * 查找对应的 [Song]；若队列中查不到（例如播放由其它入口发起），则回退用 MediaItem
     * 自带的 [MediaMetadata]（title / artist）构造一个临时 [Song]，保证播放栏总能显示
     * 歌名与艺术家。
     */
    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        val id = mediaItem?.mediaId?.toLongOrNull()
        val fromQueue = id?.let { sid -> currentQueue.firstOrNull { it.id == sid } }
        val song = fromQueue ?: mediaItem?.let { songFromMetadata(it, id) }
        _state.update {
            it.copy(
                currentSong = song,
                durationMs = song?.durationMs ?: 0L,
                progressMs = 0L,
                lyrics = if (song == null) LyricsUiState.Idle else LyricsUiState.Loading,
                lyricCandidates = emptyList(),
                showLyricCandidateSheet = false,
            )
        }
        song?.let(::loadCachedLyrics)
        song?.let(::loadLyricOffset)
        song?.let(::updateFavoriteState)
    }

    override fun onPlayerError(error: PlaybackException) {
        val message = when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> "播放失败：文件不存在或已被移动。"
            PlaybackException.ERROR_CODE_IO_NO_PERMISSION -> "播放失败：没有读取权限，请重新授权或重新导入。"
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED -> "播放失败：当前音频格式暂不支持。"
            else -> "播放失败：${error.message ?: "播放器遇到未知错误"}"
        }
        _state.update { it.copy(isPlaying = false, playbackErrorMessage = message) }
    }

    fun consumePlaybackError() {
        _state.update { it.copy(playbackErrorMessage = null) }
    }

    /**
     * 从 [MediaItem] 的 [MediaMetadata] 兜底构造一个 [Song]，用于队列查不到时仍能显示
     * 歌名 / 艺术家 / 封面。时长此时未知（置 0），由进度轮询协程后续从 controller 读取 duration 更新。
     */
    private fun songFromMetadata(mediaItem: MediaItem, id: Long?): Song? {
        val md = mediaItem.mediaMetadata
        val title = md.title?.toString()
        val artist = md.artist?.toString()
        if (title == null && artist == null) return null
        return Song(
            id = id ?: -1L,
            title = title ?: "",
            artist = artist ?: "",
            album = md.albumTitle?.toString() ?: "",
            durationMs = 0L,
            uri = mediaItem.localConfiguration?.uri ?: android.net.Uri.EMPTY,
            albumArtUri = md.artworkUri,
        )
    }

    // endregion

    // region 内部辅助

    /**
     * 进度轮询协程主体：每 1000ms 从 controller 读取 `currentPosition` 并发布到状态。
     * 协程取消（cancel）即静默退出；任何读取异常都被吞掉以避免影响 UI。
     */
    private suspend fun runProgressPolling() {
        val c = controllerHolder.awaitController()
        while (true) {
            delay(POLLING_INTERVAL_MS)
            val pos = runCatching { c.currentPosition }.getOrDefault(_state.value.progressMs)
            val dur = runCatching { c.duration }.getOrDefault(0L)
            _state.update {
                it.copy(
                    progressMs = pos.coerceAtLeast(0L),
                    durationMs = if (dur > 0L) dur else it.durationMs,
                )
            }
            _state.value.currentSong?.let {
                playbackSettingsRepository.setLastPlaybackState(it.id, pos.coerceAtLeast(0L))
            }
        }
    }

    private fun musicPlayed(song: Song) {
        viewModelScope.launch {
            musicRepository.recordPlayback(song.id)
            playbackSettingsRepository.setLastPlaybackState(song.id, 0L)
        }
    }

    private fun loadCachedLyrics(song: Song) {
        viewModelScope.launch {
            val cached = lyricsRepository.getCachedLyrics(song)
            _state.update { current ->
                if (current.currentSong?.id == song.id) {
                    current.copy(
                        lyrics = cached?.let { LyricsUiState.Loaded(it) } ?: LyricsUiState.Empty,
                        lyricCandidates = emptyList(),
                        showLyricCandidateSheet = false,
                    )
                } else {
                    current
                }
            }
        }
    }

    private fun loadLyricOffset(song: Song) {
        viewModelScope.launch {
            val offset = lyricsRepository.getLyricOffsetMs(song)
            _state.update { current ->
                if (current.currentSong?.id == song.id) current.copy(lyricOffsetMs = offset) else current
            }
        }
    }

    private fun updateFavoriteState(song: Song) {
        viewModelScope.launch {
            val favorites = musicRepository.getFavoriteSongIds()
            _state.update { current ->
                if (current.currentSong?.id == song.id) {
                    current.copy(isFavorite = song.id in favorites)
                } else {
                    current
                }
            }
        }
    }

    private fun transitionTo(index: Int) {
        transitionJob?.cancel()
        transitionJob = viewModelScope.launch {
            val c = controllerHolder.awaitController()
            val settings = playbackSettingsRepository.settings.value
            val fadeMs = settings.fadeDurationSeconds * 1000L
            if (fadeMs <= 0L) {
                if (!settings.gaplessPlaybackEnabled) {
                    c.pause()
                    delay(MANUAL_GAP_MS)
                }
                c.seekTo(index, 0L)
                c.volume = _state.value.volume
                c.play()
                return@launch
            }

            val targetVolume = _state.value.volume
            val halfFadeMs = (fadeMs / 2L).coerceAtLeast(MIN_FADE_SEGMENT_MS)
            fadeVolume(c, from = c.volume, to = 0f, durationMs = halfFadeMs)
            c.seekTo(index, 0L)
            c.volume = 0f
            c.play()
            fadeVolume(c, from = 0f, to = targetVolume, durationMs = halfFadeMs)
        }
    }

    private suspend fun fadeVolume(
        player: Player,
        from: Float,
        to: Float,
        durationMs: Long,
    ) {
        val stepDelay = (durationMs / FADE_STEPS).coerceAtLeast(1L)
        repeat(FADE_STEPS) { step ->
            val fraction = (step + 1).toFloat() / FADE_STEPS
            player.volume = from + (to - from) * fraction
            delay(stepDelay)
        }
        player.volume = to
    }

    private fun applyPlayMode(player: Player, mode: PlayMode) {
        player.repeatMode = when (mode) {
            PlayMode.LOOP -> Player.REPEAT_MODE_ALL
            PlayMode.SINGLE -> Player.REPEAT_MODE_ONE
            PlayMode.SHUFFLE -> Player.REPEAT_MODE_ALL
        }
        player.shuffleModeEnabled = mode == PlayMode.SHUFFLE
    }

    private fun Song.toMediaItem(): MediaItem = MediaItem.Builder()
        .setMediaId(id.toString())
        .setUri(uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setArtworkUri(albumArtUri)
                .build(),
        )
        .build()

    // endregion

    companion object {
        /** 进度轮询周期（毫秒），对应 Req 8.13。 */
        private const val POLLING_INTERVAL_MS: Long = 1000L
        private const val MANUAL_GAP_MS: Long = 600L
        private const val MIN_FADE_SEGMENT_MS: Long = 120L
        private const val FADE_STEPS: Int = 12

        /** 推进播放模式：`LOOP → SINGLE → SHUFFLE → LOOP`（Req 8.19）。 */
        internal fun nextPlayMode(mode: PlayMode): PlayMode = when (mode) {
            PlayMode.LOOP -> PlayMode.SINGLE
            PlayMode.SINGLE -> PlayMode.SHUFFLE
            PlayMode.SHUFFLE -> PlayMode.LOOP
        }
    }
}
