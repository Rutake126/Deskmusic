package com.deckmusic.app.data.repository

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.app.RecoverableSecurityException
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.provider.MediaStore
import android.os.Build
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.deckmusic.app.data.model.AudioFileFormat
import com.deckmusic.app.data.model.MusicScanMode
import com.deckmusic.app.data.model.MusicScanSettings
import com.deckmusic.app.data.model.Song
import com.deckmusic.app.data.local.ManualAudioDao
import com.deckmusic.app.data.local.ManualAudioEntity
import com.deckmusic.app.data.local.PlaybackHistoryDao
import com.deckmusic.app.data.local.PlaybackHistoryEntity
import com.deckmusic.app.data.local.SongOverrideDao
import com.deckmusic.app.data.local.SongOverrideEntity
import com.deckmusic.app.di.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * [MusicRepository] 的 MediaStore 实现。
 *
 * 通过 [android.content.ContentResolver] 查询设备上的本地音频，并把每一行
 * 映射为不可变的 [Song]。所有 IO 都在注入的 [IoDispatcher] 上执行，避免阻塞
 * 调用方（一般是 ViewModel 的 `viewModelScope`，运行在 `Dispatchers.Main`）。
 *
 * 实现要求（参见 requirements.md / design.md §5）：
 * - 3.1 使用 `MediaStore.Audio.Media.EXTERNAL_CONTENT_URI`
 * - 3.2 selection 过滤 `IS_MUSIC != 0`
 * - 3.3 投影 `_ID, TITLE, ARTIST, ALBUM, DURATION, ALBUM_ID`
 * - 3.4 `Song.uri` 由 `ContentUris.withAppendedId(EXTERNAL_CONTENT_URI, id)` 派生
 * - 3.5 `Song.albumArtUri` 由 `ContentUris.withAppendedId("content://media/external/audio/albumart", albumId)` 派生
 * - 3.6 在 IO 调度器上执行查询
 * - 3.9 任何 [Throwable]（如 `SecurityException`、`SQLiteException`）都被吞掉并返回空列表，仅记录日志
 */
class MusicRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val dispatcher: CoroutineDispatcher,
    private val songOverrideDao: SongOverrideDao,
    private val manualAudioDao: ManualAudioDao,
    private val playbackHistoryDao: PlaybackHistoryDao,
    private val preferences: DataStore<Preferences>,
) : MusicRepository {

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val _scanSettings = MutableStateFlow(MusicScanSettings())
    override val scanSettings: StateFlow<MusicScanSettings> = _scanSettings.asStateFlow()

    init {
        scope.launch {
            _scanSettings.value = readScanSettings()
        }
    }

    override suspend fun scanLocalMusic(): List<Song> = withContext(dispatcher) {
        runCatching {
            val settings = _scanSettings.value
            val manualSongs = queryManualSongs()
            when (settings.mode) {
                MusicScanMode.DEFAULT -> queryMediaStore(settings) + manualSongs
                MusicScanMode.CUSTOM -> queryMediaStore(settings) + manualSongs
                MusicScanMode.MANUAL -> manualSongs
            }.distinctBy { it.uri.toString() }
        }.getOrElse { e ->
            // Req 3.9：日志至少包含异常类名与消息，便于线上诊断；返回空列表使上层退化为"未找到歌曲"。
            Log.e(
                TAG,
                "MediaStore query failed: ${e::class.simpleName} ${e.message}",
                e,
            )
            emptyList()
        }
    }

    override suspend fun setScanMode(mode: MusicScanMode) {
        withContext(dispatcher) {
            preferences.edit { prefs ->
                prefs[KEY_SCAN_MODE] = mode.name
            }
            _scanSettings.value = _scanSettings.value.copy(mode = mode)
        }
    }

    override suspend fun setCustomFormatEnabled(format: AudioFileFormat, enabled: Boolean) {
        withContext(dispatcher) {
            val current = _scanSettings.value.customFormats
            val next = if (enabled) current + format else current - format
            preferences.edit { prefs ->
                prefs[KEY_CUSTOM_FORMATS] = next.map { it.name }.toSet()
            }
            _scanSettings.value = _scanSettings.value.copy(customFormats = next)
        }
    }

    override suspend fun setAutoScanEnabled(enabled: Boolean) {
        updateScanFlag(KEY_AUTO_SCAN_ENABLED, enabled) { copy(autoScanEnabled = enabled) }
    }

    override suspend fun setDurationFilterEnabled(enabled: Boolean) {
        updateScanFlag(KEY_DURATION_FILTER_ENABLED, enabled) { copy(durationFilterEnabled = enabled) }
    }

    override suspend fun setSizeFilterEnabled(enabled: Boolean) {
        updateScanFlag(KEY_SIZE_FILTER_ENABLED, enabled) { copy(sizeFilterEnabled = enabled) }
    }

    override suspend fun getFavoriteSongIds(): Set<Long> = withContext(dispatcher) {
        songOverrideDao.getFavoriteSongIds().toSet()
    }

    override suspend fun setFavorite(songId: Long, favorite: Boolean) {
        withContext(dispatcher) {
            val current = songOverrideDao.get(songId)
            songOverrideDao.upsert(
                (current ?: SongOverrideEntity(songId = songId)).copy(favorite = favorite),
            )
        }
    }

    override suspend fun getRecentSongIds(limit: Int): List<Long> = withContext(dispatcher) {
        playbackHistoryDao.getRecentSongIds(limit)
    }

    override suspend fun recordPlayback(songId: Long) {
        withContext(dispatcher) {
            playbackHistoryDao.upsert(
                PlaybackHistoryEntity(
                    songId = songId,
                    playedAt = System.currentTimeMillis(),
                ),
            )
        }
    }

    private suspend fun updateScanFlag(
        key: Preferences.Key<Boolean>,
        enabled: Boolean,
        transform: MusicScanSettings.() -> MusicScanSettings,
    ) {
        withContext(dispatcher) {
            preferences.edit { prefs -> prefs[key] = enabled }
            _scanSettings.value = _scanSettings.value.transform()
        }
    }

    override suspend fun addManualAudioUris(uris: List<Uri>): MusicLibraryOperationResult =
        withContext(dispatcher) {
            var failedPersistCount = 0
            uris.forEach { uri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }.onFailure { e ->
                    failedPersistCount += 1
                    Log.w(TAG, "Persist URI permission failed: ${e::class.simpleName} ${e.message}")
                }
            }
            val now = System.currentTimeMillis()
            manualAudioDao.upsertAll(
                uris.mapIndexed { index, uri ->
                    ManualAudioEntity(uri = uri.toString(), addedAt = now + index)
                },
            )
            if (failedPersistCount > 0) {
                MusicLibraryOperationResult(
                    success = false,
                    message = "已导入 ${uris.size - failedPersistCount} 个文件，$failedPersistCount 个文件未能持久授权，稍后可能需要重新选择。",
                )
            } else {
                MusicLibraryOperationResult.Success
            }
        }

    override suspend fun removeSong(
        song: Song,
        deleteSourceFile: Boolean,
    ): MusicLibraryOperationResult = withContext(dispatcher) {
            persistHiddenSongId(song.id)
            if (deleteSourceFile) {
                try {
                    val deleted = context.contentResolver.delete(song.uri, null, null)
                    if (deleted <= 0) {
                        return@withContext MusicLibraryOperationResult(
                            success = false,
                            message = "已从 Deckmusic 隐藏，但系统未删除源文件。",
                        )
                    }
                } catch (e: RecoverableSecurityException) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        return@withContext MusicLibraryOperationResult(
                            success = false,
                            message = "需要系统确认后才能删除这个媒体文件。",
                            recoverableAction = e.userAction.actionIntent,
                        )
                    }
                    return@withContext MusicLibraryOperationResult(
                        success = false,
                        message = "已从 Deckmusic 隐藏，但删除源文件需要系统授权。",
                    )
                } catch (e: Exception) {
                    Log.e(
                        TAG,
                        "MediaStore delete failed: ${e::class.simpleName} ${e.message}",
                        e,
                    )
                    return@withContext MusicLibraryOperationResult(
                        success = false,
                        message = "已从 Deckmusic 隐藏，但删除源文件失败：${e.message ?: e::class.simpleName}",
                    )
                }
            }
            MusicLibraryOperationResult.Success
        }

    override suspend fun updateSongMetadata(songId: Long, title: String, artist: String) {
        withContext(dispatcher) {
            val current = songOverrideDao.get(songId)
            songOverrideDao.upsert(
                (current ?: SongOverrideEntity(songId = songId)).copy(
                    titleOverride = title,
                    artistOverride = artist,
                ),
            )
        }
    }

    /**
     * 真正执行 MediaStore 查询并把游标行映射为 [Song]。
     *
     * 任何抛出的异常都会被 [scanLocalMusic] 的 `runCatching` 捕获。
     */
    private suspend fun queryMediaStore(settings: MusicScanSettings): List<Song> {
        val overrides = songOverrideDao.getAll().associateBy { it.songId }
        val hiddenSongIds = overrides.values
            .filter { it.hidden }
            .map { it.songId }
            .toSet()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI                  // Req 3.1
        val projection = arrayOf(                                                     // Req 3.3
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.DATA,
        )
        val selectionParts = buildList {
            add("${MediaStore.Audio.Media.IS_MUSIC} != 0")
            if (settings.durationFilterEnabled) {
                add("${MediaStore.Audio.Media.DURATION} >= ?")
            }
            if (settings.sizeFilterEnabled) {
                add("${MediaStore.Audio.Media.SIZE} > 0")
            }
        }
        val selection = selectionParts.joinToString(separator = " AND ")
        val selectionArgs = buildList {
            if (settings.durationFilterEnabled) add(MIN_DURATION_MS.toString())
        }.toTypedArray()
        val sortOrder = "${MediaStore.Audio.Media.TITLE} ASC"

        val results = mutableListOf<Song>()
        context.contentResolver.query(
            collection,
            projection,
            selection,
            selectionArgs,
            sortOrder,
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            val displayNameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val mimeTypeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
            val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                if (id in hiddenSongIds) continue
                val albumId = cursor.getLong(albumIdCol)
                val rawTitle = cursor.getString(titleCol).orEmpty()
                val rawArtist = cursor.getString(artistCol).orEmpty()
                val override = overrides[id]
                val title = override?.titleOverride?.takeIf { it.isNotBlank() } ?: rawTitle
                val artist = override?.artistOverride?.takeIf { it.isNotBlank() } ?: normalizeArtist(rawArtist)
                val album = cursor.getString(albumCol).orEmpty()
                val durationMs = cursor.getLong(durationCol)
                val sizeBytes = cursor.getLong(sizeCol)
                val displayName = cursor.getString(displayNameCol).orEmpty()
                val mimeType = cursor.getString(mimeTypeCol).orEmpty()
                val dataPath = cursor.getString(dataCol).orEmpty()
                val uri = ContentUris.withAppendedId(collection, id)
                if (!isUsableMusicRow(
                        title = title,
                        artist = artist,
                        album = album,
                        displayName = displayName,
                        dataPath = dataPath,
                        mimeType = mimeType,
                        durationMs = durationMs,
                        sizeBytes = sizeBytes,
                        uri = uri,
                        settings = settings,
                    )
                ) {
                    continue
                }
                if (!matchesScanSettings(settings, displayName, dataPath, mimeType)) continue
                results += Song(
                    id = id,
                    title = title,
                    artist = artist,
                    album = album,
                    durationMs = durationMs,
                    uri = uri,                                                        // Req 3.4
                    albumArtUri = resolveAlbumArtUri(albumId),
                    sourcePath = dataPath,
                )
            }
        }
        return results
    }

    private suspend fun queryManualSongs(): List<Song> {
        val hiddenSongIds = songOverrideDao.getHiddenSongIds().toSet()
        return readManualAudioUris()
            .map(Uri::parse)
            .mapNotNull { uri ->
                val id = manualSongId(uri)
                if (id in hiddenSongIds) return@mapNotNull null
                queryManualSong(uri, id).also { song ->
                    if (song == null) {
                        manualAudioDao.deleteUri(uri.toString())
                    }
                }
            }
    }

    private fun queryManualSong(uri: Uri, id: Long): Song? {
        val displayName = queryDisplayName(uri).orEmpty()
        val mimeType = context.contentResolver.getType(uri).orEmpty()
        if (mimeType.isNotBlank() && !mimeType.startsWith("audio/")) return null

        val metadata = MediaMetadataRetriever()
        return runCatching {
            metadata.setDataSource(context, uri)
            val title = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() }
                ?: displayName.substringBeforeLast('.', displayName).ifBlank { "本地音频" }
            val artist = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.let(::normalizeArtist)
                ?: UNKNOWN_ARTIST_LABEL
            val album = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty()
            val durationMs = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?: 0L
            Song(
                id = id,
                title = title,
                artist = artist,
                album = album,
                durationMs = durationMs,
                uri = uri,
                albumArtUri = null,
                sourcePath = uri.toString(),
            )
        }.onFailure { e ->
            Log.w(TAG, "Manual audio read failed: ${e::class.simpleName} ${e.message}")
        }.getOrNull().also {
            metadata.release()
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.useDisplayName()
    }

    private fun resolveAlbumArtUri(albumId: Long): Uri? {
        if (albumId <= 0L) return null
        val albumArtUri = ContentUris.withAppendedId(
            Uri.parse("content://media/external/audio/albumart"),
            albumId,
        )
        return albumArtUri.takeIf { hasReadableAlbumArt(it) }
    }

    private fun hasReadableAlbumArt(uri: Uri): Boolean {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.read() != -1
            } == true
        }.getOrDefault(false)
    }

    private suspend fun readManualAudioUris(): Set<String> =
        manualAudioDao.getUris().toSet()

    private suspend fun readScanSettings(): MusicScanSettings {
        val prefs = preferences.data.first()
        val mode = prefs[KEY_SCAN_MODE]
            ?.let { runCatching { MusicScanMode.valueOf(it) }.getOrNull() }
            ?: MusicScanMode.DEFAULT
        val formats = prefs[KEY_CUSTOM_FORMATS]
            ?.mapNotNull { runCatching { AudioFileFormat.valueOf(it) }.getOrNull() }
            ?.toSet()
            ?: MusicScanSettings.DEFAULT_CUSTOM_FORMATS
        return MusicScanSettings(
            mode = mode,
            customFormats = formats,
            autoScanEnabled = prefs[KEY_AUTO_SCAN_ENABLED] ?: true,
            durationFilterEnabled = prefs[KEY_DURATION_FILTER_ENABLED] ?: true,
            sizeFilterEnabled = prefs[KEY_SIZE_FILTER_ENABLED] ?: true,
        )
    }

    private suspend fun persistHiddenSongId(songId: Long) {
        val current = songOverrideDao.get(songId)
        songOverrideDao.upsert(
            (current ?: SongOverrideEntity(songId = songId)).copy(hidden = true),
        )
    }

    private fun normalizeArtist(artist: String): String {
        val clean = artist.trim()
        return if (clean.isBlank() || clean.equals("unknown", ignoreCase = true) || clean == "<unknown>") {
            UNKNOWN_ARTIST_LABEL
        } else {
            clean
        }
    }

    private fun isUsableMusicRow(
        title: String,
        artist: String,
        album: String,
        displayName: String,
        dataPath: String,
        mimeType: String,
        durationMs: Long,
        sizeBytes: Long,
        uri: Uri,
        settings: MusicScanSettings,
    ): Boolean {
        if (settings.durationFilterEnabled && durationMs < MIN_DURATION_MS) return false
        if (settings.sizeFilterEnabled && sizeBytes <= 0L) return false
        if (mimeType.isNotBlank() && mimeType !in PLAYABLE_AUDIO_MIME_TYPES) return false
        if (settings.mode != MusicScanMode.CUSTOM &&
            looksLikePhoneRecording(title, artist, album, displayName, dataPath)
        ) {
            return false
        }
        return hasReadableAudioPayload(uri)
    }

    private fun matchesScanSettings(
        settings: MusicScanSettings,
        displayName: String,
        dataPath: String,
        mimeType: String,
    ): Boolean {
        if (settings.mode == MusicScanMode.DEFAULT || settings.mode == MusicScanMode.MANUAL) return true
        val allowed = settings.customFormats
        if (allowed.isEmpty()) return false
        val extension = listOf(displayName, dataPath)
            .firstNotNullOfOrNull { name ->
                name.substringAfterLast('.', missingDelimiterValue = "")
                    .lowercase()
                    .takeIf { it.isNotBlank() }
            }
        return allowed.any { format ->
            extension == format.extension || mimeType in format.mimeTypes
        }
    }

    private fun looksLikePhoneRecording(
        title: String,
        artist: String,
        album: String,
        displayName: String,
        dataPath: String,
    ): Boolean {
        val fileHaystack = listOf(displayName, dataPath)
            .joinToString(separator = " ")
            .lowercase()
        val metadataHaystack = listOf(title, artist, album, displayName)
            .joinToString(separator = " ")
            .lowercase()
        return FILE_RECORDING_MARKERS.any { marker -> marker in fileHaystack } ||
            METADATA_RECORDING_MARKERS.any { marker -> marker in metadataHaystack }
    }

    private fun hasReadableAudioPayload(uri: Uri): Boolean =
        runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                afd.length != 0L
            } ?: false
        }.getOrDefault(false)

    private fun manualSongId(uri: Uri): Long =
        -kotlin.math.abs(uri.toString().hashCode().toLong()).coerceAtLeast(1L)

    private fun Cursor.useDisplayName(): String? = use { cursor ->
        if (!cursor.moveToFirst()) return@use null
        val col = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (col < 0) null else cursor.getString(col)
    }

    private companion object {
        const val TAG = "MusicRepositoryImpl"
        val KEY_SCAN_MODE = stringPreferencesKey("music_scan_mode")
        val KEY_CUSTOM_FORMATS = stringSetPreferencesKey("music_custom_formats")
        val KEY_AUTO_SCAN_ENABLED = booleanPreferencesKey("music_auto_scan_enabled")
        val KEY_DURATION_FILTER_ENABLED = booleanPreferencesKey("music_duration_filter_enabled")
        val KEY_SIZE_FILTER_ENABLED = booleanPreferencesKey("music_size_filter_enabled")
        const val MIN_DURATION_MS = 60_000L
        const val UNKNOWN_ARTIST_LABEL = "未知艺术家"

        val PLAYABLE_AUDIO_MIME_TYPES = setOf(
            "audio/aac",
            "audio/flac",
            "audio/m4a",
            "audio/mp4",
            "audio/mpeg",
            "audio/ogg",
            "audio/wav",
            "audio/x-flac",
            "audio/x-m4a",
            "audio/x-wav",
        )

        val FILE_RECORDING_MARKERS = listOf(
            "/recordings/",
            "/recorder/",
            "/soundrecorder/",
            "/callrecord/",
            "/call_record/",
            "/voice/",
            "/voicerecorder/",
            "sound recorder",
            "call recording",
            "callrecord",
            "phone record",
            "recording",
            "rec_",
            "voice_",
            "录音",
            "录音机",
            "通话录音",
            "手机录音",
        )

        val METADATA_RECORDING_MARKERS = listOf(
            "call recording",
            "phone record",
            "录音",
            "录音机",
            "通话录音",
            "手机录音",
        )
    }
}
