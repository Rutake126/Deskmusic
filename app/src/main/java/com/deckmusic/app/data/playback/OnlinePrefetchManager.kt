package com.deckmusic.app.data.playback

import android.util.Log
import com.deckmusic.app.data.model.Song
import com.deckmusic.app.di.IoDispatcher
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 独立的在线歌曲滑动窗口预解析调度器。
 *
 * 核心职责：
 * 在当前歌曲播放就绪后，静默预解析业务队列中的下一首在线曲目，
 * 将其真实物理流注入 [PlayableStreamCache]，保证 ExoPlayer 滑动播放时零阻塞、零报错。
 */
@Singleton
class OnlinePrefetchManager @Inject constructor(
    private val resolver: PlayableMediaItemResolver,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    companion object {
        private const val TAG = "PrefetchManager"
    }

    private val prefetchScope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private var prefetchJob: Job? = null
    private var currentPrefetchSongId: Long? = null

    /**
     * 为给定的播放队列与当前索引，触发下一首歌曲的静默预解析。
     *
     * @param queue 当前业务队列
     * @param currentIndex 当前正在播放的歌曲索引
     * @param generation 当前切歌世代锁令牌
     * @param onPrefetchCompleted 预解析成功回调（可选）
     */
    fun prefetchNext(
        queue: List<Song>,
        currentIndex: Int,
        generation: Long,
        onPrefetchCompleted: ((song: Song, stream: PlayableStream) -> Unit)? = null,
    ) {
        cancel()
        if (queue.isEmpty() || currentIndex !in queue.indices) return

        val nextIndex = (currentIndex + 1) % queue.size
        if (queue.size > 1 && nextIndex == currentIndex) return

        val nextSong = queue[nextIndex]
        // 如果下一首是本地歌曲，天然已可播，无需发起网络预取
        if (!nextSong.sourcePath.startsWith("online://")) {
            return
        }

        currentPrefetchSongId = nextSong.id
        prefetchJob = prefetchScope.launch {
            Log.d(TAG, "[PLAYBACK_PREFETCH] start generation=$generation, nextIndex=$nextIndex, song=${nextSong.title} (id=${nextSong.id})")
            val stream = resolver.resolveStream(nextSong, caller = "PRELOAD")
            ensureActive()

            if (stream != null && PlayableMediaItemResolver.isPlayableUri(stream.playableUri)) {
                Log.i(TAG, "[PLAYBACK_PREFETCH][SUCCESS] generation=$generation, nextIndex=$nextIndex, song=${nextSong.title}, uri=${stream.playableUri}")
                onPrefetchCompleted?.invoke(nextSong, stream)
            } else {
                Log.w(TAG, "[PLAYBACK_PREFETCH][FAILED] generation=$generation, nextIndex=$nextIndex, song=${nextSong.title}")
            }
        }
    }

    /**
     * 取消当前所有活跃的预解析任务。
     */
    fun cancel() {
        prefetchJob?.cancel()
        prefetchJob = null
        currentPrefetchSongId = null
    }
}
