package com.deckmusic.app.util

import com.deckmusic.app.data.model.Song

object FileNameUtils {
    private const val UNKNOWN_ARTIST = "未知艺术家"

    /**
     * 过滤 Android / Linux / FAT 文件系统中的非法字符，并去除首尾空格与多余点号。
     */
    fun sanitizeFileName(name: String): String {
        return name
            .replace(Regex("[\\\\/:*?\"<>|]+"), "_")
            .trim()
            .trimEnd('.', '_')
    }

    /**
     * 从本地路径或 URI 字符串中提取文件名与后缀。
     *
     * @return Pair(文件名含后缀, 纯后缀不含点)
     */
    fun extractFileNameAndExtension(sourcePath: String): Pair<String, String> {
        val cleanPath = sourcePath.substringBefore('?')
        val fullName = if (cleanPath.contains('/')) {
            cleanPath.substringAfterLast('/')
        } else {
            cleanPath
        }
        val ext = if (fullName.contains('.')) {
            fullName.substringAfterLast('.').lowercase()
        } else {
            ""
        }
        return fullName to ext
    }

    /**
     * 根据原文件名命名风格、新歌名、新歌手与扩展名，智能生成目标源文件名。
     */
    fun computeTargetFileName(
        originalFileName: String,
        title: String,
        artist: String,
        extension: String,
    ): String {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim().let { if (it == UNKNOWN_ARTIST || SongMetadataParser.isUnknownArtist(it)) "" else it }
        val ext = extension.trim().removePrefix(".").lowercase()

        val baseName = if (originalFileName.contains('.')) {
            originalFileName.substringBeforeLast('.')
        } else {
            originalFileName
        }.trim()

        val newBaseName = if (baseName.contains(" - ") || baseName.contains(" – ")) {
            val delimiter = if (baseName.contains(" - ")) " - " else " – "
            val parts = baseName.split(delimiter, limit = 2)
            val first = parts[0].trim()
            val second = parts[1].trim()

            if (cleanArtist.isNotBlank() && first.equals(cleanArtist, ignoreCase = true)) {
                // 原格式为 "歌手 - 歌名"
                "$cleanArtist - $cleanTitle"
            } else if (cleanArtist.isNotBlank() && second.equals(cleanArtist, ignoreCase = true)) {
                // 原格式为 "歌名 - 歌手"
                "$cleanTitle - $cleanArtist"
            } else if (cleanArtist.isNotBlank()) {
                // 原格式有连接符且提供了歌手，保持 "歌手 - 歌名" 风格
                "$cleanArtist - $cleanTitle"
            } else {
                cleanTitle
            }
        } else {
            // 原格式没有 " - "，检测是否是类似 "-歌手- 歌名" 或 "[歌手] 歌名" 格式
            val parsed = SongMetadataParser.parse(rawTitle = baseName, rawArtist = null, displayName = originalFileName)
            if (cleanArtist.isNotBlank() && !SongMetadataParser.isUnknownArtist(parsed.artist)) {
                "$cleanArtist - $cleanTitle"
            } else {
                cleanTitle
            }
        }

        val sanitizedBase = sanitizeFileName(newBaseName).ifEmpty { "audio" }
        return if (ext.isNotBlank()) "$sanitizedBase.$ext" else sanitizedBase
    }

    /**
     * 便捷方法：针对 [Song] 实例计算建议的源文件名。
     */
    fun computeDefaultFileName(
        song: Song,
        newTitle: String,
        newArtist: String,
    ): String {
        val (fullName, ext) = extractFileNameAndExtension(song.sourcePath)
        return computeTargetFileName(
            originalFileName = fullName,
            title = newTitle,
            artist = newArtist,
            extension = ext,
        )
    }
}
