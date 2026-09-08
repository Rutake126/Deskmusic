package com.deckmusic.app.data.repository

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MusicScanExclusionTest {

    private val timestampRegex = MusicRepositoryImpl.TIMESTAMP_RECORDING_REGEX
    private val thesisKeyword = MusicRepositoryImpl.EXCLUDED_KEYWORD_THESIS

    private fun isExcludedAudio(
        rawTitle: String,
        title: String,
        displayName: String,
        dataPath: String,
    ): Boolean {
        val fileBaseName = displayName.substringBeforeLast('.').trim()
        val pathFileName = dataPath.substringAfterLast('/').trim()
        val pathBaseName = pathFileName.substringBeforeLast('.').trim()
        val rawTitleTrimmed = rawTitle.trim()
        val titleTrimmed = title.trim()

        if (timestampRegex.matches(fileBaseName) ||
            timestampRegex.matches(displayName.trim()) ||
            timestampRegex.matches(pathBaseName) ||
            timestampRegex.matches(pathFileName) ||
            timestampRegex.matches(rawTitleTrimmed) ||
            timestampRegex.matches(titleTrimmed)
        ) {
            return true
        }

        if (displayName.contains(thesisKeyword, ignoreCase = true) ||
            pathFileName.contains(thesisKeyword, ignoreCase = true)
        ) {
            return true
        }

        if (rawTitle.contains(thesisKeyword, ignoreCase = true) ||
            title.contains(thesisKeyword, ignoreCase = true)
        ) {
            return true
        }

        return false
    }

    @Test
    fun `timestamp recording filenames matching 8digits_6digits are excluded`() {
        // Standard timestamp recording filename
        assertTrue(
            isExcludedAudio(
                rawTitle = "20230831_105005",
                title = "20230831_105005",
                displayName = "20230831_105005.mp3",
                dataPath = "/storage/emulated/0/Music/20230831_105005.mp3",
            ),
        )

        // Without extension in displayName
        assertTrue(
            isExcludedAudio(
                rawTitle = "20230831_105005",
                title = "20230831_105005",
                displayName = "20230831_105005",
                dataPath = "/storage/emulated/0/Music/20230831_105005",
            ),
        )

        // Other extensions (m4a, wav, aac)
        assertTrue(
            isExcludedAudio(
                rawTitle = "",
                title = "",
                displayName = "20241225_235959.m4a",
                dataPath = "/storage/emulated/0/Recordings/20241225_235959.m4a",
            ),
        )
    }

    @Test
    fun `filenames containing thesis keyword are excluded`() {
        assertTrue(
            isExcludedAudio(
                rawTitle = "录音1",
                title = "录音1",
                displayName = "毕业论文开题答辩.mp3",
                dataPath = "/storage/emulated/0/Music/毕业论文开题答辩.mp3",
            ),
        )

        assertTrue(
            isExcludedAudio(
                rawTitle = "",
                title = "",
                displayName = "我的论文.m4a",
                dataPath = "/storage/emulated/0/Music/我的论文.m4a",
            ),
        )
    }

    @Test
    fun `audio metadata title containing thesis keyword is excluded`() {
        assertTrue(
            isExcludedAudio(
                rawTitle = "博士论文讨论会录音",
                title = "博士论文讨论会录音",
                displayName = "Track01.mp3",
                dataPath = "/storage/emulated/0/Music/Track01.mp3",
            ),
        )

        assertTrue(
            isExcludedAudio(
                rawTitle = "Track01",
                title = "论文开题报告",
                displayName = "Track01.mp3",
                dataPath = "/storage/emulated/0/Music/Track01.mp3",
            ),
        )
    }

    @Test
    fun `normal songs are not excluded`() {
        assertFalse(
            isExcludedAudio(
                rawTitle = "夜曲",
                title = "夜曲",
                displayName = "周杰伦 - 夜曲.mp3",
                dataPath = "/storage/emulated/0/Music/周杰伦 - 夜曲.mp3",
            ),
        )

        assertFalse(
            isExcludedAudio(
                rawTitle = "Hotel California",
                title = "Hotel California",
                displayName = "Hotel California.flac",
                dataPath = "/storage/emulated/0/Music/Hotel California.flac",
            ),
        )
    }
}
