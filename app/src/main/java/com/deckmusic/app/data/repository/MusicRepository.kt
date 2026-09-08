package com.deckmusic.app.data.repository

import android.net.Uri
import com.deckmusic.app.data.model.AudioFileFormat
import com.deckmusic.app.data.model.MusicScanMode
import com.deckmusic.app.data.model.MusicScanSettings
import com.deckmusic.app.data.model.Song
import kotlinx.coroutines.flow.StateFlow

/**
 * 本地音乐数据仓库接口。
 *
 * 统一封装本地音频来源（当前为 MediaStore），将上层 ViewModel 与具体数据源解耦。
 *
 * Contract（参见 requirements.md 3.1, 3.9）：
 * - [scanLocalMusic] 扫描设备上的本地音频，返回 [Song] 列表。
 * - 实现应在 IO 调度器上执行查询，避免阻塞主线程。
 * - 任何底层异常（如 `SecurityException`、`SQLiteException`、IO 错误）都应被吞掉并返回空列表 `emptyList()`，由实现层负责日志记录。
 *
 * 具体实现见 Task 6.2 的 `MusicRepositoryImpl`。
 */
interface MusicRepository {
    val scanSettings: StateFlow<MusicScanSettings>

    /**
     * 扫描本地音乐。
     *
     * @return 扫描到的 [Song] 列表；当无结果或发生异常时返回空列表，不抛出异常。
     */
    suspend fun scanLocalMusic(): List<Song>

    suspend fun setScanMode(mode: MusicScanMode)

    suspend fun setCustomFormatEnabled(format: AudioFileFormat, enabled: Boolean)

    suspend fun setAutoScanEnabled(enabled: Boolean)

    suspend fun setDurationFilterEnabled(enabled: Boolean)

    suspend fun setSizeFilterEnabled(enabled: Boolean)

    suspend fun setScanDirectory(directoryPath: String?)

    suspend fun getFavoriteSongIds(): Set<Long>

    suspend fun setFavorite(songId: Long, favorite: Boolean)

    suspend fun getRecentSongIds(limit: Int = 50): List<Long>

    suspend fun recordPlayback(songId: Long)

    suspend fun recordPlayback(song: Song)

    suspend fun getOnlineSongs(): Map<Long, Song>

    suspend fun saveOnlineSong(song: Song)

    fun observeRecentPlayback(limit: Int = 100): kotlinx.coroutines.flow.Flow<Pair<List<Long>, Map<Long, Song>>>

    suspend fun addManualAudioUris(uris: List<Uri>): MusicLibraryOperationResult

    /**
     * 从应用音乐库中移除歌曲。
     *
     * 当 [deleteSourceFile] 为 false 时，仅持久化隐藏该 MediaStore 歌曲 ID，后续重新进入
     * 或重新扫描也不会显示；当为 true 时，还会尝试删除本地源文件。
     */
    suspend fun removeSong(song: Song, deleteSourceFile: Boolean): MusicLibraryOperationResult

    /**
     * 更新应用内展示的歌曲信息。
     *
     * 当前只覆盖 Deckmusic 内的显示数据，不改写本地音频文件标签。
     */
    suspend fun updateSongMetadata(songId: Long, title: String, artist: String)

    /**
     * 重命名歌曲。
     *
     * 支持更新歌曲标题、艺术家信息，并在 [renameSourceFile] 为 true 时同步修改本地源文件名称。
     */
    suspend fun renameSong(
        song: Song,
        title: String,
        artist: String,
        renameSourceFile: Boolean = true,
        customFileName: String? = null,
    ): MusicLibraryOperationResult
}
