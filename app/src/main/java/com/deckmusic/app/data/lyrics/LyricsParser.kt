package com.deckmusic.app.data.lyrics

import com.deckmusic.app.data.model.LyricLine

object LyricsParser {
    private const val PLAIN_LINE_INTERVAL_MS = 4_000L
    private val LRC_TIME_REGEX = Regex("\\[(\\d{2}):(\\d{2})\\.(\\d{2,3})]")

    fun parseLyrics(content: String): List<LyricLine> {
        val timedLines = content.lineSequence()
            .flatMap { line -> parseTimedLine(line).asSequence() }
            .sortedBy { it.timeMs }
            .toList()
        if (timedLines.isNotEmpty()) return timedLines

        return content.lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .mapIndexed { index, text -> LyricLine(timeMs = index * PLAIN_LINE_INTERVAL_MS, text = text) }
            .toList()
    }

    fun hasTimedLyrics(content: String): Boolean = LRC_TIME_REGEX.containsMatchIn(content)

    private fun parseTimedLine(line: String): List<LyricLine> {
        val matches = LRC_TIME_REGEX.findAll(line).toList()
        if (matches.isEmpty()) return emptyList()
        val text = line.substringAfterLast(']').trim().ifBlank { "..." }
        return matches.mapNotNull { match ->
            val minute = match.groupValues[1].toLongOrNull() ?: return@mapNotNull null
            val second = match.groupValues[2].toLongOrNull() ?: return@mapNotNull null
            val fraction = match.groupValues[3]
            val millis = when (fraction.length) {
                2 -> fraction.toLongOrNull()?.times(10L)
                3 -> fraction.toLongOrNull()
                else -> null
            } ?: return@mapNotNull null
            LyricLine((minute * 60_000L) + (second * 1_000L) + millis, text)
        }
    }
}
