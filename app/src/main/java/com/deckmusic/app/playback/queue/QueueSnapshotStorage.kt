package com.deckmusic.app.playback.queue

import android.content.Context
import android.net.Uri
import android.util.Log
import com.deckmusic.app.data.model.Song
import com.deckmusic.app.di.IoDispatcher
import com.deckmusic.app.playback.model.QueueData
import com.deckmusic.app.playback.model.QueueItemSnapshot
import com.deckmusic.app.playback.model.QueueSnapshot
import com.deckmusic.app.playback.model.toSnapshotItem
import com.deckmusic.app.ui.player.PlayMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class QueueSnapshotStorage @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    companion object {
        private const val TAG = "QueueSnapshotStorage"
        private const val FILE_NAME = "queue_snapshot_v1.json"

        /**
         * 校验并自愈在线曲目的 sourcePath，杜绝负数哈希 fakeId（如 -1407733559）污染音源直链解析链路。
         */
        fun resolveOrHealSourcePath(
            rawSourcePath: String?,
            sourceType: String,
            songId: Long,
            uriStr: String,
            parsedUri: Uri,
            title: String = "",
        ): String {
            // 1. 若原始 sourcePath 存在且非脏数据（未被篡改为形如 online://xxx/-123456 的负数哈希）
            if (!rawSourcePath.isNullOrBlank()) {
                val isCorruptNegativeId = Regex("""online://[^/]+/-[0-9]+""").containsMatchIn(rawSourcePath)
                if (!isCorruptNegativeId) {
                    return rawSourcePath
                }
                Log.w(TAG, "[SNAPSHOT_SELF_HEAL] Detected corrupted negative sourcePath '$rawSourcePath' for songId=$songId title=$title, initiating self-healing...")
            }

            // 2. 尝试从 uriStr 中提取真实资源标识以执行自愈修复
            val healedFromUri = when {
                sourceType == "ONLINE_QQ" || uriStr.contains("ryqq/songDetail/") -> {
                    val qqMid = Regex("""ryqq/songDetail/([a-zA-Z0-9]+)""").find(uriStr)?.groupValues?.get(1)
                        ?: uriStr.substringAfterLast("/").takeIf { !it.startsWith("-") && it.length >= 8 && !it.contains(":") && !it.contains("?") }
                    if (!qqMid.isNullOrBlank()) {
                        // 若原脏路径有参数（如 query params），尝试保留
                        val queryParams = rawSourcePath?.substringAfter("?", "")?.takeIf { it.isNotBlank() }
                        if (queryParams != null) "online://qq/$qqMid?$queryParams" else "online://qq/$qqMid"
                    } else null
                }
                sourceType == "ONLINE_BILIBILI" || uriStr.contains("bilibili.com/video/") -> {
                    val bvid = Regex("""bilibili\.com/video/([a-zA-Z0-9]+)""").find(uriStr)?.groupValues?.get(1)
                    if (!bvid.isNullOrBlank()) "online://bilibili/$bvid" else null
                }
                sourceType == "ONLINE_YTMUSIC" || uriStr.contains("watch?v=") || uriStr.contains("youtu.be/") -> {
                    val videoId = Regex("""(?:watch\?v=|youtu\.be/)([a-zA-Z0-9_-]+)""").find(uriStr)?.groupValues?.get(1)
                    if (!videoId.isNullOrBlank()) "online://ytmusic/$videoId" else null
                }
                sourceType == "ONLINE_NETEASE" || uriStr.contains("music.163.com") -> {
                    val neteaseId = Regex("""id=([0-9]+)""").find(uriStr)?.groupValues?.get(1)
                        ?: uriStr.substringAfterLast("/").substringBefore(".").takeIf { it.all(Char::isDigit) }
                    if (!neteaseId.isNullOrBlank()) "online://netease/$neteaseId" else null
                }
                else -> null
            }

            if (!healedFromUri.isNullOrBlank()) {
                Log.i(TAG, "[SNAPSHOT_SELF_HEAL] Successfully healed sourcePath for songId=$songId title=$title: $rawSourcePath -> $healedFromUri")
                return healedFromUri
            }

            // 3. 最终兜底
            return if (sourceType.startsWith("ONLINE_")) {
                "online://${sourceType.removePrefix("ONLINE_").lowercase()}/$songId"
            } else {
                parsedUri.path ?: ""
            }
        }
    }

    private val snapshotFile: File
        get() = File(context.filesDir, FILE_NAME)

    suspend fun save(
        queue: List<Song>,
        currentIndex: Int,
        playMode: PlayMode,
        shuffleHistory: List<Long>,
        lastPositionMs: Long,
    ) = withContext(ioDispatcher) {
        try {
            val items = queue.map { it.toSnapshotItem() }
            val currentSongId = if (currentIndex in queue.indices) queue[currentIndex].id else null

            val rootJson = JSONObject().apply {
                put("schemaVersion", 1)
                put("snapshotTimestamp", System.currentTimeMillis())

                val queueJson = JSONObject().apply {
                    put("queueId", "active_default_queue")
                    put("currentIndex", currentIndex)
                    put("currentSongId", currentSongId ?: JSONObject.NULL)
                    put("playMode", playMode.name)
                    put("lastPositionMs", lastPositionMs)

                    val histArray = JSONArray()
                    shuffleHistory.takeLast(200).forEach { histArray.put(it) }
                    put("shuffleHistory", histArray)

                    val itemsArray = JSONArray()
                    items.forEach { item ->
                        val itemObj = JSONObject().apply {
                            put("songId", item.songId)
                            put("sourceType", item.sourceType)
                            put("uri", item.uri)
                            put("title", item.title)
                            put("artist", item.artist)
                            put("album", item.album)
                            put("durationMs", item.durationMs)
                            put("albumArtUri", item.albumArtUri ?: JSONObject.NULL)
                            put("sourcePath", item.sourcePath ?: JSONObject.NULL)
                        }
                        itemsArray.put(itemObj)
                    }
                    put("items", itemsArray)
                }
                put("queue", queueJson)
            }

            snapshotFile.writeText(rootJson.toString())
            Log.d(TAG, "[SNAPSHOT_SAVE] Saved ${queue.size} items to snapshot.")
        } catch (t: Throwable) {
            Log.e(TAG, "[SNAPSHOT_SAVE_ERROR] Failed to save queue snapshot", t)
        }
    }

    /**
     * 加载并执行冷启动有效性校验与自愈。
     */
    suspend fun loadAndValidate(): RestoredQueueData? = withContext(ioDispatcher) {
        try {
            val file = snapshotFile
            if (!file.exists()) return@withContext null
            val content = file.readText()
            if (content.isBlank()) return@withContext null

            val root = JSONObject(content)
            val queueObj = root.optJSONObject("queue") ?: return@withContext null

            val rawCurrentIndex = queueObj.optInt("currentIndex", -1)
            val playModeStr = queueObj.optString("playMode", "LOOP")
            val playMode = runCatching { PlayMode.valueOf(playModeStr) }.getOrDefault(PlayMode.LOOP)
            val lastPositionMs = queueObj.optLong("lastPositionMs", 0L)

            val histArray = queueObj.optJSONArray("shuffleHistory")
            val history = mutableListOf<Long>()
            if (histArray != null) {
                for (i in 0 until histArray.length()) {
                    history.add(histArray.getLong(i))
                }
            }

            val itemsArray = queueObj.optJSONArray("items") ?: return@withContext null
            val validatedSongs = mutableListOf<Song>()
            val rawTargetSongId = queueObj.optLong("currentSongId", -1L)

            for (i in 0 until itemsArray.length()) {
                val item = itemsArray.getJSONObject(i)
                val songId = item.getLong("songId")
                val sourceType = item.getString("sourceType")
                val uriStr = item.getString("uri")
                val title = item.optString("title", "未知曲目")
                val artist = item.optString("artist", "未知歌手")
                val album = item.optString("album", "")
                val durationMs = item.optLong("durationMs", 0L)
                val artUriStr = if (item.isNull("albumArtUri")) null else item.optString("albumArtUri")
                val rawSourcePath = if (item.has("sourcePath") && !item.isNull("sourcePath")) {
                    item.optString("sourcePath").trim().takeIf { it.isNotBlank() }
                } else null

                val parsedUri = Uri.parse(uriStr)

                // 有效性自愈校验：本地歌曲检查文件是否存在（若为 file://），网络曲目验证 URI 格式
                var isValid = true
                if (sourceType == "LOCAL" && uriStr.startsWith("file://")) {
                    val filePath = parsedUri.path
                    if (filePath != null && !File(filePath).exists()) {
                        Log.w(TAG, "[SNAPSHOT_SELF_HEAL] Pruning missing local file: $filePath")
                        isValid = false
                    }
                }

                if (isValid) {
                    val resolvedSourcePath = resolveOrHealSourcePath(
                        rawSourcePath = rawSourcePath,
                        sourceType = sourceType,
                        songId = songId,
                        uriStr = uriStr,
                        parsedUri = parsedUri,
                        title = title
                    )

                    val song = Song(
                        id = songId,
                        title = title,
                        artist = artist,
                        album = album,
                        durationMs = durationMs,
                        uri = parsedUri,
                        albumArtUri = artUriStr?.let { Uri.parse(it) },
                        sourcePath = resolvedSourcePath,
                    )
                    validatedSongs.add(song)
                }
            }

            if (validatedSongs.isEmpty()) {
                return@withContext null
            }

            // 校准当前索引
            val targetIdx = validatedSongs.indexOfFirst { it.id == rawTargetSongId }
            val finalIndex = when {
                targetIdx >= 0 -> targetIdx
                rawCurrentIndex in validatedSongs.indices -> rawCurrentIndex
                else -> 0
            }

            RestoredQueueData(
                songs = validatedSongs,
                currentIndex = finalIndex,
                playMode = playMode,
                shuffleHistory = history.takeLast(200),
                lastPositionMs = lastPositionMs,
            )
        } catch (t: Throwable) {
            Log.e(TAG, "[SNAPSHOT_LOAD_ERROR] Failed to load snapshot", t)
            null
        }
    }
}

data class RestoredQueueData(
    val songs: List<Song>,
    val currentIndex: Int,
    val playMode: PlayMode,
    val shuffleHistory: List<Long>,
    val lastPositionMs: Long,
)
