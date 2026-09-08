package com.deckmusic.app.data.playback

import android.util.Log
import com.deckmusic.app.data.model.Song
import com.deckmusic.app.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 音源健康状态管理与后台静默预探测调度中心。
 *
 * 核心设计原则：
 * 1. 状态统一收敛：维护全局歌曲音源状态 [sourceStatuses]，解耦 UI 与底层播放器。
 * 2. 杜绝永久不可用：记录 [SongSourceInfo.checkedAt]，超过冷却期自动恢复重检，包容网络与源的时效恢复。
 * 3. 异步并发限流：通过 [Semaphore] 控制后台静默探测并发度（最大 3 个并发），保护第三方音源与网络性能。
 * 4. 故障快速回写：ExoPlayer 异常或解析失败时立即标记为不可用，驱动播放队列智能跨过。
 */
@Singleton
class SourceHealthManager @Inject constructor(
    private val playableResolver: PlayableMediaItemResolver,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    companion object {
        private const val TAG = "SourceHealthManager"
        private const val MAX_PROBE_CONCURRENCY = 3
    }

    private val managerScope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val probeSemaphore = Semaphore(MAX_PROBE_CONCURRENCY)

    private val _sourceStatuses = MutableStateFlow<Map<Long, SongSourceInfo>>(emptyMap())
    val sourceStatuses: StateFlow<Map<Long, SongSourceInfo>> = _sourceStatuses.asStateFlow()

    private var batchProbeJob: Job? = null

    /**
     * 获取指定歌曲的即时音源状态。
     */
    fun getStatus(song: Song): SourceStatus {
        val isLocal = !song.sourcePath.startsWith("online://")
        if (isLocal) return SourceStatus.AVAILABLE

        val info = _sourceStatuses.value[song.id] ?: return SourceStatus.UNKNOWN
        if (info.isExpired()) {
            return SourceStatus.EXPIRED
        }
        return info.status
    }

    /**
     * 判断歌曲是否可播放。
     * - 本地歌曲直接返回 true
     * - 已探测 AVAILABLE 返回 true
     * - UNKNOWN / CHECKING 允许尝试
     * - UNAVAILABLE / ERROR 且处于冷却期内返回 false
     */
    fun isPlayable(song: Song): Boolean {
        val isLocal = !song.sourcePath.startsWith("online://")
        if (isLocal) return true

        val info = _sourceStatuses.value[song.id] ?: return true
        return info.isPlayable()
    }

    /**
     * 单曲主动探测音源。
     */
    suspend fun probeSong(song: Song, force: Boolean = false): SourceStatus {
        val isLocal = !song.sourcePath.startsWith("online://")
        if (isLocal) {
            updateInfo(song.id, SourceStatus.AVAILABLE, sourceUrl = song.uri.toString(), isLocal = true)
            return SourceStatus.AVAILABLE
        }

        val existing = _sourceStatuses.value[song.id]
        if (!force && existing != null && !existing.isExpired()) {
            if (existing.status == SourceStatus.AVAILABLE || existing.status == SourceStatus.UNAVAILABLE) {
                return existing.status
            }
        }

        updateInfo(song.id, SourceStatus.CHECKING, isLocal = false)

        return probeSemaphore.withPermit {
            try {
                Log.d(TAG, "[PROBE_START] probing songId=${song.id}, title=${song.title}")
                val stream = playableResolver.resolveStream(song)
                if (stream != null && PlayableMediaItemResolver.isPlayableUri(stream.playableUri)) {
                    Log.i(TAG, "[PROBE_SUCCESS] songId=${song.id}, title=${song.title}, uri=${stream.playableUri}")
                    updateInfo(
                        songId = song.id,
                        status = SourceStatus.AVAILABLE,
                        sourceUrl = stream.playableUri.toString(),
                        isLocal = false,
                    )
                    SourceStatus.AVAILABLE
                } else {
                    Log.w(TAG, "[PROBE_UNAVAILABLE] songId=${song.id}, title=${song.title}")
                    updateInfo(
                        songId = song.id,
                        status = SourceStatus.UNAVAILABLE,
                        failReason = "No playable stream returned",
                        isLocal = false,
                    )
                    SourceStatus.UNAVAILABLE
                }
            } catch (t: Throwable) {
                Log.e(TAG, "[PROBE_ERROR] songId=${song.id}, title=${song.title}", t)
                updateInfo(
                    songId = song.id,
                    status = SourceStatus.ERROR,
                    failReason = t.message ?: "Unknown error",
                    isLocal = false,
                )
                SourceStatus.ERROR
            }
        }
    }

    /**
     * 队列或歌单进入时，后台静默批量探测音源（低优先级、并发限制）。
     */
    fun probeQueue(songs: List<Song>) {
        batchProbeJob?.cancel()
        batchProbeJob = managerScope.launch {
            val toProbe = songs.filter { song ->
                song.sourcePath.startsWith("online://") && !isDefinitelyAvailable(song.id)
            }
            if (toProbe.isEmpty()) return@launch

            Log.d(TAG, "[BATCH_PROBE] Start probing ${toProbe.size} songs in background")
            for (song in toProbe) {
                probeSong(song, force = false)
            }
        }
    }

    /**
     * 标记指定歌曲为不可用（如 ExoPlayer 播放抛错或多源解析失败时调用）。
     */
    fun markUnavailable(songId: Long, reason: String) {
        managerScope.launch {
            playableResolver.invalidateCache(songId)
            updateInfo(
                songId = songId,
                status = SourceStatus.UNAVAILABLE,
                failReason = reason,
                isLocal = false,
            )
            Log.w(TAG, "[MARK_UNAVAILABLE] songId=$songId, reason=$reason")
        }
    }

    /**
     * 标记指定歌曲为可用。
     */
    fun markAvailable(songId: Long, streamUrl: String) {
        updateInfo(
            songId = songId,
            status = SourceStatus.AVAILABLE,
            sourceUrl = streamUrl,
            isLocal = false,
        )
    }

    /**
     * 重置状态（例如用户在 UI 点击重新探测）。
     */
    fun resetStatus(songId: Long) {
        _sourceStatuses.update { current ->
            current - songId
        }
    }

    private fun isDefinitelyAvailable(songId: Long): Boolean {
        val info = _sourceStatuses.value[songId] ?: return false
        return info.status == SourceStatus.AVAILABLE && !info.isExpired()
    }

    private fun updateInfo(
        songId: Long,
        status: SourceStatus,
        sourceUrl: String? = null,
        failReason: String? = null,
        isLocal: Boolean = false,
    ) {
        _sourceStatuses.update { map ->
            val updated = SongSourceInfo(
                songId = songId,
                status = status,
                sourceUrl = sourceUrl,
                checkedAt = System.currentTimeMillis(),
                failReason = failReason,
                isLocal = isLocal,
            )
            map + (songId to updated)
        }
    }
}
