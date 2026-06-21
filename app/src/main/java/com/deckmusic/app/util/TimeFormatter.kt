package com.deckmusic.app.util

/**
 * Formats a millisecond duration as `MM:SS`.
 *
 * Conversion is based on whole seconds (`ms / 1000`). Seconds are always rendered
 * as exactly two digits with zero padding. Minutes are rendered with at least two
 * digits and expand to additional digits when the duration reaches or exceeds
 * 100 minutes (e.g. `100:05`).
 *
 * Negative inputs are clamped to zero defensively so that the formatter never
 * produces a string containing a sign or an out-of-range component.
 *
 * Validates: Requirements 8.12, 8.14
 */
fun formatMmSs(ms: Long): String {
    val safeMs = if (ms < 0L) 0L else ms
    val totalSeconds = safeMs / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val mm = minutes.toString().padStart(2, '0')
    val ss = seconds.toString().padStart(2, '0')
    return "$mm:$ss"
}

/**
 * Parses an `MM:SS` string back to total seconds.
 *
 * This is the inverse of [formatMmSs] at the `seconds = ms / 1000` granularity, i.e.
 * `parseMmSsToSeconds(formatMmSs(ms)) == ms / 1000` for `ms >= 0`.
 *
 * The minutes component may contain more than two digits (matching [formatMmSs]'s
 * output for durations of 100 minutes or longer). The seconds component must be
 * a two-character zero-padded value in the range `[0, 59]`.
 */
fun parseMmSsToSeconds(s: String): Long {
    val parts = s.split(":")
    require(parts.size == 2) { "Invalid MM:SS string: '$s'" }
    val minutesPart = parts[0]
    val secondsPart = parts[1]
    require(minutesPart.isNotEmpty()) { "Missing minutes component in '$s'" }
    require(secondsPart.length == 2) {
        "Seconds component must be two digits in '$s'"
    }
    val minutes = minutesPart.toLong()
    val seconds = secondsPart.toLong()
    require(minutes >= 0L) { "Minutes must be non-negative in '$s'" }
    require(seconds in 0L..59L) { "Seconds out of range in '$s'" }
    return minutes * 60L + seconds
}
