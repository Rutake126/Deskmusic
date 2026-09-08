package com.deckmusic.app.data.model

import java.util.UUID

data class SourceChannel(
    val key: String,
    val name: String,
    val qualitys: List<String> = listOf("128k", "320k", "flac"),
    val actions: List<String> = listOf("musicUrl"),
    val isEnabled: Boolean = true,
    val statusText: String = "待解析",
    val latencyMs: Long = 0L,
    val isAvailable: Boolean = false,
) {
    val displayQuality: String
        get() = if (qualitys.isEmpty()) "128k / 320k" else qualitys.joinToString(" / ") { it.uppercase() }
}

data class CustomSource(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val url: String,
    val version: String = "1.0.0",
    val author: String = "未知作者",
    val description: String = "",
    val isActive: Boolean = false,
    val channels: List<SourceChannel> = emptyList(),
) {
    companion object {
        fun createDefault(): CustomSource = CustomSource(
            id = "default_source",
            name = "裤佬SVIP音源",
            url = "https://raw.githubusercontent.com/pdone/lx-music-source/main/lx/latest.js",
            version = "1.0.0",
            author = "裤佬",
            description = "内置默认在线音源解析引擎",
            isActive = true,
            channels = listOf(
                SourceChannel(key = "kw", name = "酷我音乐 (KW)", qualitys = listOf("128k", "320k", "flac")),
                SourceChannel(key = "wy", name = "网易云音乐 (WY)", qualitys = listOf("128k", "320k")),
                SourceChannel(key = "tx", name = "QQ 音乐 (TX)", qualitys = listOf("128k", "320k")),
                SourceChannel(key = "kg", name = "酷狗音乐 (KG)", qualitys = listOf("128k", "320k")),
                SourceChannel(key = "mg", name = "咪咕音乐 (MG)", qualitys = listOf("128k", "320k")),
            ),
        )
    }
}
