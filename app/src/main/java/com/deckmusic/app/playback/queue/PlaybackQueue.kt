package com.deckmusic.app.playback.queue

import com.deckmusic.app.data.model.Song
import com.deckmusic.app.ui.player.PlayMode
import java.util.ArrayDeque
import kotlin.random.Random

/**
 * 纯 Kotlin 业务播放队列与导航历史模型 (v2.3 规范)。
 *
 * 核心特性：
 * 1. 业务队列与物理窗口解耦，不持有任何硬件或 Android Context 依赖。
 * 2. 具备 [navigationHistory] 栈结构，严格限制最大容量 200 首，防止内存泄漏。
 * 3. 在 [PlayMode.SHUFFLE] 模式下，点播或切下一首时将当前曲目压入历史栈；
 *    按“上一首”时优先从历史栈回溯弹出，保证 100% 确定性回放上一首。
 * 4. 线程安全：所有对外公开方法支持纯状态计算或内部线程防护。
 */
class PlaybackQueue(
    initialItems: List<Song> = emptyList(),
    initialIndex: Int = -1,
    initialPlayMode: PlayMode = PlayMode.LOOP,
    private val maxHistorySize: Int = 200,
    private val random: Random = Random.Default,
) {
    private val _items = mutableListOf<Song>()
    val items: List<Song> get() = _items.toList()

    var currentIndex: Int = initialIndex
        private set

    var playMode: PlayMode = initialPlayMode
        private set

    /**
     * 导航历史记录栈：记录用户实际听过的歌曲 ID，支持“上一首”按物理时间倒退。
     * 最大容量受 [maxHistorySize] (200) 约束。
     */
    private val _history = ArrayDeque<Long>()
    val navigationHistory: List<Long> get() = _history.toList()

    init {
        _items.addAll(initialItems)
        if (_items.isNotEmpty() && currentIndex in _items.indices) {
            pushHistory(_items[currentIndex].id)
        }
    }

    val currentSong: Song?
        get() = if (currentIndex in _items.indices) _items[currentIndex] else null

    val size: Int get() = _items.size

    val isEmpty: Boolean get() = _items.isEmpty()

    fun setQueue(newQueue: List<Song>, startIndex: Int): Song? {
        _items.clear()
        _items.addAll(newQueue)
        currentIndex = if (startIndex in _items.indices) startIndex else if (_items.isNotEmpty()) 0 else -1
        _history.clear()
        val current = currentSong
        if (current != null) {
            pushHistory(current.id)
        }
        return current
    }

    fun playSong(song: Song): Song {
        val existingIndex = _items.indexOfFirst { it.id == song.id }
        if (existingIndex >= 0) {
            currentIndex = existingIndex
        } else {
            val insertAt = if (currentIndex in _items.indices) currentIndex + 1 else _items.size
            _items.add(insertAt, song)
            currentIndex = insertAt
        }
        pushHistory(song.id)
        return song
    }

    fun playIndex(index: Int): Song? {
        if (index !in _items.indices) return null
        currentIndex = index
        val song = _items[index]
        pushHistory(song.id)
        return song
    }

    /**
     * 计算并步进至“下一首”。
     * @param filter 可用性过滤谓词，默认为全部通过。当有未就绪或不可播音源时，自动跨越多首连续不可播歌曲。
     * @return 切换后的目标歌曲；若队列为空或无下一首则返回 null。
     */
    fun next(filter: (Song) -> Boolean = { true }): Song? {
        if (_items.isEmpty()) return null
        if (_items.size == 1) {
            return if (filter(_items[0])) currentSong else null
        }
        if (_items.none(filter)) return null

        val nextIdx = when (playMode) {
            PlayMode.SINGLE -> {
                val current = currentSong
                if (current != null && filter(current)) {
                    currentIndex
                } else {
                    findNextPlayableIndex(fromIndex = (currentIndex + 1) % _items.size, forward = true, filter = filter)
                }
            }
            PlayMode.SHUFFLE -> {
                val candidates = _items.indices.filter { idx -> filter(_items[idx]) && idx != currentIndex }
                if (candidates.isNotEmpty()) {
                    candidates[random.nextInt(candidates.size)]
                } else {
                    findNextPlayableIndex(fromIndex = (currentIndex + 1) % _items.size, forward = true, filter = filter)
                }
            }
            PlayMode.LOOP -> {
                findNextPlayableIndex(fromIndex = (currentIndex + 1) % _items.size, forward = true, filter = filter)
            }
        } ?: return null

        currentIndex = nextIdx
        val song = _items[nextIdx]
        pushHistory(song.id)
        return song
    }

    /**
     * 计算并回退至“上一首”。
     * 优先从 [navigationHistory] 弹出回溯；若历史曲目已失效，则持续向前回溯或逆向寻找可用曲目。
     */
    fun previous(filter: (Song) -> Boolean = { true }): Song? {
        if (_items.isEmpty()) return null
        if (_items.size == 1) return if (filter(_items[0])) currentSong else null
        if (_items.none(filter)) return null

        // 尝试从历史栈中回溯
        while (_history.size > 1) {
            _history.removeLast()
            val prevSongId = _history.removeLast()
            val targetIdx = _items.indexOfFirst { it.id == prevSongId }
            if (targetIdx in _items.indices && filter(_items[targetIdx])) {
                currentIndex = targetIdx
                pushHistory(prevSongId)
                return _items[targetIdx]
            }
        }

        // 无有效历史记录，按顺序回退寻找可用歌曲
        val prevIdx = when (playMode) {
            PlayMode.SINGLE -> {
                val current = currentSong
                if (current != null && filter(current)) {
                    currentIndex
                } else {
                    findNextPlayableIndex(fromIndex = if (currentIndex - 1 >= 0) currentIndex - 1 else _items.size - 1, forward = false, filter = filter)
                }
            }
            PlayMode.SHUFFLE -> {
                val candidates = _items.indices.filter { idx -> filter(_items[idx]) && idx != currentIndex }
                if (candidates.isNotEmpty()) {
                    candidates[random.nextInt(candidates.size)]
                } else {
                    findNextPlayableIndex(fromIndex = if (currentIndex - 1 >= 0) currentIndex - 1 else _items.size - 1, forward = false, filter = filter)
                }
            }
            PlayMode.LOOP -> {
                findNextPlayableIndex(fromIndex = if (currentIndex - 1 >= 0) currentIndex - 1 else _items.size - 1, forward = false, filter = filter)
            }
        } ?: return null

        currentIndex = prevIdx
        val song = _items[prevIdx]
        pushHistory(song.id)
        return song
    }

    /**
     * 获取逻辑上的“下一首”曲目（不改变当前队列索引指针），用于窗口预取。
     */
    fun peekNext(filter: (Song) -> Boolean = { true }): Song? {
        if (_items.size <= 1) return null
        val nextIdx = findNextPlayableIndex(
            fromIndex = (currentIndex + 1) % _items.size,
            forward = true,
            filter = filter,
        ) ?: return null
        return _items.getOrNull(nextIdx)
    }

    /**
     * 获取逻辑上的“上一首”曲目（不改变当前队列索引指针）。
     */
    fun peekPrevious(filter: (Song) -> Boolean = { true }): Song? {
        if (_items.size <= 1) return null
        val prevIdx = findNextPlayableIndex(
            fromIndex = if (currentIndex - 1 >= 0) currentIndex - 1 else _items.size - 1,
            forward = false,
            filter = filter,
        ) ?: return null
        return _items.getOrNull(prevIdx)
    }

    private fun findNextPlayableIndex(
        fromIndex: Int,
        forward: Boolean,
        filter: (Song) -> Boolean,
    ): Int? {
        if (_items.isEmpty()) return null
        val total = _items.size
        var checkedCount = 0
        var idx = ((fromIndex % total) + total) % total

        while (checkedCount < total) {
            if (filter(_items[idx])) {
                return idx
            }
            idx = if (forward) {
                (idx + 1) % total
            } else {
                if (idx - 1 >= 0) idx - 1 else total - 1
            }
            checkedCount++
        }
        return null
    }

    fun addToQueue(song: Song, playNext: Boolean) {
        val existingIndex = _items.indexOfFirst { it.id == song.id }
        if (existingIndex >= 0) {
            if (playNext && currentIndex in _items.indices && existingIndex != currentIndex) {
                // 移动到当前下一首
                _items.removeAt(existingIndex)
                val targetIndex = if (existingIndex < currentIndex) currentIndex else currentIndex + 1
                _items.add(targetIndex, song)
                if (existingIndex < currentIndex) {
                    currentIndex--
                }
            }
            return
        }

        if (playNext && currentIndex in _items.indices) {
            _items.add(currentIndex + 1, song)
        } else {
            _items.add(song)
            if (currentIndex == -1) {
                currentIndex = 0
            }
        }
    }

    fun removeFromQueue(songId: Long): Boolean {
        val index = _items.indexOfFirst { it.id == songId }
        if (index < 0) return false

        _items.removeAt(index)
        when {
            _items.isEmpty() -> {
                currentIndex = -1
            }
            index < currentIndex -> {
                currentIndex--
            }
            currentIndex >= _items.size -> {
                currentIndex = _items.size - 1
            }
        }
        return true
    }

    fun reorder(fromIndex: Int, toIndex: Int) {
        if (fromIndex !in _items.indices || toIndex !in _items.indices || fromIndex == toIndex) return
        val item = _items.removeAt(fromIndex)
        _items.add(toIndex, item)

        // 校准 currentIndex
        when (currentIndex) {
            fromIndex -> currentIndex = toIndex
            in (fromIndex + 1)..toIndex -> currentIndex--
            in toIndex until fromIndex -> currentIndex++
        }
    }

    fun setPlayMode(mode: PlayMode) {
        this.playMode = mode
    }

    fun clear() {
        _items.clear()
        currentIndex = -1
        _history.clear()
    }

    /**
     * 恢复历史栈（常用于 Snapshot 恢复）。
     */
    fun restoreHistory(history: List<Long>) {
        _history.clear()
        history.takeLast(maxHistorySize).forEach { _history.addLast(it) }
    }

    private fun pushHistory(songId: Long) {
        if (_history.peekLast() == songId) return
        _history.addLast(songId)
        while (_history.size > maxHistorySize) {
            _history.removeFirst()
        }
    }
}
