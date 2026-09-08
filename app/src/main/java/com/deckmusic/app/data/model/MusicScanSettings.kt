package com.deckmusic.app.data.model

enum class MusicScanMode {
    DEFAULT,
    CUSTOM,
    MANUAL,
}

enum class AudioFileFormat(
    val extension: String,
    val mimeTypes: Set<String>,
) {
    MP3("mp3", setOf("audio/mpeg")),
    FLAC("flac", setOf("audio/flac", "audio/x-flac")),
    WAV("wav", setOf("audio/wav", "audio/x-wav")),
    M4A("m4a", setOf("audio/m4a", "audio/mp4", "audio/x-m4a")),
    AAC("aac", setOf("audio/aac")),
    OGG("ogg", setOf("audio/ogg")),
}

data class MusicScanSettings(
    val mode: MusicScanMode = MusicScanMode.DEFAULT,
    val customFormats: Set<AudioFileFormat> = DEFAULT_CUSTOM_FORMATS,
    val autoScanEnabled: Boolean = true,
    val durationFilterEnabled: Boolean = true,
    val sizeFilterEnabled: Boolean = true,
    val scanDirectory: String? = null,
) {
    companion object {
        val DEFAULT_CUSTOM_FORMATS: Set<AudioFileFormat> = setOf(
            AudioFileFormat.MP3,
            AudioFileFormat.FLAC,
            AudioFileFormat.WAV,
            AudioFileFormat.M4A,
        )
    }
}
