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
     * 判断歌曲是否为已知明确不可用（用于切歌自动跳过判定）。
     * - 本地歌曲直接返回 false（永不跳过）
     * - 明确处于 UNAVAILABLE 且冷却期未过返回 true（应该跳过）
     * - 其余 UNKNOWN、CHECKING、TEMPORARY_ERROR 等均返回 false（允许尝试解析）
     */
    fun isKnownUnavailable(song: Song): Boolean {
        val isLocal = !song.sourcePath.startsWith("online://")
        if (isLocal) return false

        val info = _sourceStatuses.value[song.id] ?: return false
        return info.isKnownUnavailable()
    }

    /**
     * 判断歌曲是否允许尝试播放（非已知明确不可用即允许尝试）。
     */
    fun canAttemptPlayback(song: Song): Boolean = !isKnownUnavailable(song)

    /**
     * 兼容保留历史方法，指向 [canAttemptPlayback]。
     */
    fun isPlayable(song: Song): Boolean = canAttemptPlayback(song)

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
                val res = playableResolver.resolveStreamResult(song, bypassCache = force, caller = "PROBE")
                when (res) {
                    is ResolveResult.Success -> {
                        Log.i(TAG, "[PROBE_SUCCESS] songId=${song.id}, title=${song.title}, uri=${res.stream.playableUri}")
                        updateInfo(
                            songId = song.id,
                            status = SourceStatus.AVAILABLE,
                            sourceUrl = res.stream.playableUri.toString(),
                            isLocal = false,
                        )
                        SourceStatus.AVAILABLE
                    }
                    is ResolveResult.NoSource -> {
                        // 降权：后台预探测不作为权威无源依据，仅标记 TEMPORARY_ERROR，严禁标记 30 分钟冷却的 UNAVAILABLE
                        Log.w(TAG, "[PROBE_INCONCLUSIVE] songId=${song.id}, title=${song.title}, reason=${res.reason}")
                        updateInfo(
                            songId = song.id,
                            status = SourceStatus.TEMPORARY_ERROR,
                            failReason = res.reason,
                            isLocal = false,
                        )
                        SourceStatus.TEMPORARY_ERROR
                    }
                    is ResolveResult.AuthFailure -> {
                        Log.w(TAG, "[PROBE_AUTH_FAIL] songId=${song.id}, title=${song.title}, msg=${res.message}")
                        updateInfo(
                            songId = song.id,
                            status = SourceStatus.AUTH_REQUIRED,
                            failReason = res.message,
                            isLocal = false,
                        )
                        SourceStatus.AUTH_REQUIRED
                    }
                    is ResolveResult.RateLimited -> {
                        Log.w(TAG, "[PROBE_RATE_LIMITED] songId=${song.id}, title=${song.title}, msg=${res.message}")
                        updateInfo(
                            songId = song.id,
                            status = SourceStatus.RATE_LIMITED,
                            failReason = res.message,
                            isLocal = false,
                        )
                        SourceStatus.RATE_LIMITED
                    }
                    is ResolveResult.TemporaryFailure -> {
                        Log.w(TAG, "[PROBE_TEMP_FAIL] songId=${song.id}, title=${song.title}, msg=${res.message}")
                        updateInfo(
                            songId = song.id,
                            status = SourceStatus.TEMPORARY_ERROR,
                            failReason = res.message,
                            isLocal = false,
                        )
                        SourceStatus.TEMPORARY_ERROR
                    }
                    else -> {
                        Log.w(TAG, "[PROBE_OTHER_FAIL] songId=${song.id}, title=${song.title}")
                        updateInfo(
                            songId = song.id,
                            status = SourceStatus.TEMPORARY_ERROR,
                            failReason = "Probe inconclusive",
                            isLocal = false,
                        )
                        SourceStatus.TEMPORARY_ERROR
                    }
                }
            } catch (t: Throwable) {
                Log.e(TAG, "[PROBE_ERROR] songId=${song.id}, title=${song.title}", t)
                updateInfo(
                    songId = song.id,
                    status = SourceStatus.TEMPORARY_ERROR,
                    failReason = t.message ?: "Unknown error",
                    isLocal = false,
                )
                SourceStatus.TEMPORARY_ERROR
            }
        }
    }

    /**
     * 队列或歌单进入时，后台静默滑动窗口探测音源（限制当前及后续 2~3 首，杜绝轰炸全队列）。
     */
    fun probeQueue(songs: List<Song>, startIndex: Int = 0) {
        batchProbeJob?.cancel()
        batchProbeJob = managerScope.launch {
            val safeStart = startIndex.coerceIn(0, songs.size)
            val window = songs.drop(safeStart).take(3).filter { song ->
                song.sourcePath.startsWith("online://") && !isDefinitelyAvailable(song.id)
            }
            if (window.isEmpty()) return@launch

            Log.d(TAG, "[WINDOW_PROBE] Start probing ${window.size} songs in window around index $startIndex")
            for (song in window) {
                probeSong(song, force = false)
            }
        }
    }

    /**
     * 标记指定歌曲为不可用（仅在明确确认全网下架、无版权时进入 30 分钟冷却）。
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

    fun markConfirmedNoSource(songId: Long, reason: String) {
        markUnavailable(songId, reason)
    }

    /**
     * 标记指定歌曲为权限/鉴权限制（如 104003，进入短期记录，绝不永久拉黑）。
     */
    fun markPermissionDenied(songId: Long, reason: String) {
        updateInfo(
            songId = songId,
            status = SourceStatus.PERMISSION_DENIED,
            failReason = reason,
            isLocal = false,
        )
        Log.w(TAG, "[MARK_PERMISSION_DENIED] songId=$songId, reason=$reason")
    }

    /**
     * 标记指定歌曲为临时异常（如超时、5xx、DNS 等，不进入 30 分钟长期冷却）。
     */
    fun markTemporaryError(songId: Long, reason: String) {
        updateInfo(
            songId = songId,
            status = SourceStatus.TEMPORARY_ERROR,
            failReason = reason,
            isLocal = false,
        )
        Log.w(TAG, "[MARK_TEMPORARY_ERROR] songId=$songId, reason=$reason")
    }

    /**
     * 标记指定歌曲为需要认证（如 104009 invalidq 或 Cookie 失效，不进入 30 分钟无源冷却）。
     */
    fun markAuthRequired(songId: Long, reason: String) {
        updateInfo(
            songId = songId,
            status = SourceStatus.AUTH_REQUIRED,
            failReason = reason,
            isLocal = false,
        )
        Log.w(TAG, "[MARK_AUTH_REQUIRED] songId=$songId, reason=$reason")
    }

    private val platformCooldowns = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /**
     * 针对音源平台设置短期冷却（如触发 104009 时 30 秒冷却，避免密集盲目重试加重风控）。
     */
    fun setPlatformCooldown(platformKey: String, durationMs: Long = 30_000L) {
        platformCooldowns[platformKey.lowercase()] = System.currentTimeMillis() + durationMs
        Log.w(TAG, "[PLATFORM_COOLDOWN] platform=$platformKey, durationMs=$durationMs")
    }

    fun isPlatformInCooldown(platformKey: String): Boolean {
        val until = platformCooldowns[platformKey.lowercase()] ?: return false
        return System.currentTimeMillis() < until
    }

    /**
     * 用户主动点播时强制突破负缓存并刷新音源健康状态。
     * 彻底清除历史 UNAVAILABLE 记录并驱逐可能过期的 URL 缓存。
     */
    fun forceRefreshSource(songId: Long) {
        managerScope.launch {
            playableResolver.invalidateCache(songId)
            _sourceStatuses.update { current ->
                current - songId
            }
            Log.i(TAG, "[FORCE_REFRESH] Cleared health status and cache for songId=$songId")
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
