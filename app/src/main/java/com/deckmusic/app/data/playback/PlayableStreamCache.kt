package com.deckmusic.app.data.playback

import android.util.LruCache
import com.deckmusic.app.data.model.Song
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

interface PlayableStreamCache {
    suspend fun get(song: Song): PlayableStream?
    suspend fun put(song: Song, stream: PlayableStream)
    suspend fun invalidate(song: Song)
    suspend fun invalidate(songId: Long)
    suspend fun clear()
}

@Singleton
class MemoryPlayableStreamCache @Inject constructor() : PlayableStreamCache {
    private val mutex = Mutex()
    // 保留最近 100 首解析直链，纯 Kotlin 实现无 SDK 耦合
    private val cache = object : LinkedHashMap<Long, PlayableStream>(100, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, PlayableStream>?): Boolean {
            return size > 100
        }
    }

    override suspend fun get(song: Song): PlayableStream? = mutex.withLock {
        val cached = cache[song.id] ?: return@withLock null
        if (cached.isExpired) {
            cache.remove(song.id)
            null
        } else {
            cached
        }
    }

    override suspend fun put(song: Song, stream: PlayableStream): Unit = mutex.withLock {
        cache[song.id] = stream
    }

    override suspend fun invalidate(song: Song): Unit = invalidate(song.id)

    override suspend fun invalidate(songId: Long): Unit = mutex.withLock {
        cache.remove(songId)
    }

    override suspend fun clear(): Unit = mutex.withLock {
        cache.clear()
    }
}
