package com.deckmusic.app.data.lyrics.sync

import com.deckmusic.app.data.model.LyricLine
import com.deckmusic.app.data.model.LyricWord
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test

class LyricsSyncEngineTest {

    @Test
    fun `binary search line index returns correct line`() {
        val lines = listOf(
            LyricLine(timeMs = 1000L, text = "First"),
            LyricLine(timeMs = 5000L, text = "Second"),
            LyricLine(timeMs = 10000L, text = "Third"),
            LyricLine(timeMs = 15000L, text = "Fourth"),
        )

        // Before first line
        assertEquals(0, LyricsSyncEngine.findCurrentLineIndex(lines, 500L))
        // Exactly on first line
        assertEquals(0, LyricsSyncEngine.findCurrentLineIndex(lines, 1000L))
        // Between first and second
        assertEquals(0, LyricsSyncEngine.findCurrentLineIndex(lines, 3000L))
        // Exactly on second
        assertEquals(1, LyricsSyncEngine.findCurrentLineIndex(lines, 5000L))
        // Between second and third
        assertEquals(1, LyricsSyncEngine.findCurrentLineIndex(lines, 8000L))
        // Between third and fourth
        assertEquals(2, LyricsSyncEngine.findCurrentLineIndex(lines, 12000L))
        // Exactly fourth
        assertEquals(3, LyricsSyncEngine.findCurrentLineIndex(lines, 15000L))
        // Past fourth
        assertEquals(3, LyricsSyncEngine.findCurrentLineIndex(lines, 20000L))
    }

    @Test
    fun `word progress calculation calculates correct word and ratio`() {
        val words = listOf(
            LyricWord(text = "I", startTimeMs = 1000L, durationMs = 500L),       // 1000..1500
            LyricWord(text = "love", startTimeMs = 1500L, durationMs = 1000L),   // 1500..2500
            LyricWord(text = "you", startTimeMs = 2500L, durationMs = 500L),     // 2500..3000
        )

        // Halfway through "love" (2000ms is 500ms into 1000ms duration = 0.5f)
        val result = LyricsSyncEngine.findCurrentWordProgress(words, 2000L)
        assertNotNull(result)
        assertEquals(1, result!!.first)
        assertEquals(0.5f, result.second, 0.01f)

        // Start of "you"
        val result2 = LyricsSyncEngine.findCurrentWordProgress(words, 2500L)
        assertNotNull(result2)
        assertEquals(2, result2!!.first)
        assertEquals(0f, result2.second, 0.01f)
    }
}
