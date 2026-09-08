package com.deckmusic.app.data.source

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

enum class SourceHealthStatus(val displayName: String) {
    API_UNAVAILABLE("API 不可用"),
    API_AVAILABLE("API 正常"),
    SEARCH_AVAILABLE("可搜索"),
    RESOLVE_AVAILABLE("可解析直链"),
    PLAYABLE("可播放 (音频流已验证)"),
    PARTIAL("部分可用 (搜索正常/直链受限)"),
}

data class ChannelTestResult(
    val channelKey: String,
    val name: String,
    val statusText: String,
    val latencyMs: Long,
    val isAvailable: Boolean,
    val healthStatus: SourceHealthStatus = if (isAvailable) SourceHealthStatus.PLAYABLE else SourceHealthStatus.API_UNAVAILABLE,
    val contentType: String = "",
)

object OnlineSourceTester {

    private val DEFAULT_ENDPOINTS = mapOf(
        "kw" to "http://antiserver.kuwo.cn/anti.s?type=convert_url&rid=28488582&format=mp3&response=url",
        "wy" to "https://music.163.com/song/media/outer/url?id=186016.mp3",
        "tx" to "https://api.injahow.cn/meting/?type=url&id=0039MnYb0qxYAc&server=tencent",
        "kg" to "https://api.injahow.cn/meting/?type=url&id=4F3CEB6BFB9B8EC5965A84F8DC410972&server=kugou",
        "mg" to "https://api.injahow.cn/meting/?type=url&id=60054701923&server=migu",
        "bili" to "https://api.bilibili.com/x/web-interface/nav",
        "xm" to "https://www.ximalaya.com/revision/time",
    )

    suspend fun testChannels(channels: List<com.deckmusic.app.data.model.SourceChannel>): Map<String, ChannelTestResult> = withContext(Dispatchers.IO) {
        coroutineScope {
            channels.map { channel ->
                val endpoint = DEFAULT_ENDPOINTS[channel.key.lowercase()] ?: "https://api.injahow.cn/meting/?type=url&id=123456&server=${channel.key}"
                async {
                    channel.key to testSingleChannel(channel.key, channel.name, endpoint)
                }
            }.map { it.await() }.toMap()
        }
    }

    suspend fun testAllChannels(): Map<String, ChannelTestResult> = withContext(Dispatchers.IO) {
        coroutineScope {
            DEFAULT_ENDPOINTS.entries.take(5).map { (key, url) ->
                val name = when (key) {
                    "kw" -> "酷我音乐 (KW)"
                    "wy" -> "网易云音乐 (WY)"
                    "tx" -> "QQ 音乐 (TX)"
                    "kg" -> "酷狗音乐 (KG)"
                    "mg" -> "咪咕音乐 (MG)"
                    else -> key.uppercase()
                }
                async {
                    key to testSingleChannel(key, name, url)
                }
            }.map { it.await() }.toMap()
        }
    }

    private fun testSingleChannel(key: String, name: String, targetUrl: String): ChannelTestResult {
        val start = System.currentTimeMillis()
        var connection: HttpURLConnection? = null
        return try {
            val url = URL(targetUrl)
            connection = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 4000
                readTimeout = 4000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Deckmusic/0.1.0 (Android)")
            }
            val responseCode = connection.responseCode
            val latency = (System.currentTimeMillis() - start).coerceAtLeast(1)
            val location = connection.getHeaderField("Location").orEmpty().trim()
            val contentType = connection.contentType.orEmpty().lowercase()

            when {
                // 1. 302 重定向到直链 -> 进一步跟随验证最终音频流
                responseCode in 300..399 && location.startsWith("http") -> {
                    val finalCheck = verifyAudioStream(location)
                    if (finalCheck.isAudioStream) {
                        ChannelTestResult(
                            channelKey = key,
                            name = name,
                            statusText = "可播放 · ${latency}ms",
                            latencyMs = latency,
                            isAvailable = true,
                            healthStatus = SourceHealthStatus.PLAYABLE,
                            contentType = finalCheck.contentType,
                        )
                    } else {
                        ChannelTestResult(
                            channelKey = key,
                            name = name,
                            statusText = "直链已解析 (待播放验证) · ${latency}ms",
                            latencyMs = latency,
                            isAvailable = true,
                            healthStatus = SourceHealthStatus.RESOLVE_AVAILABLE,
                            contentType = finalCheck.contentType,
                        )
                    }
                }
                // 2. 302 但 Location 为 None 或空 -> 解析失败
                responseCode in 300..399 && (location == "None" || location.isBlank()) -> {
                    ChannelTestResult(
                        channelKey = key,
                        name = name,
                        statusText = "部分受限 (直链未返回)",
                        latencyMs = latency,
                        isAvailable = false,
                        healthStatus = SourceHealthStatus.PARTIAL,
                        contentType = contentType,
                    )
                }
                // 3. 200 响应
                responseCode in 200..299 -> {
                    val isAudio = contentType.contains("audio") || contentType.contains("mpeg") || contentType.contains("octet-stream")
                    val isJsonApi = contentType.contains("json")

                    if (isAudio) {
                        ChannelTestResult(
                            channelKey = key,
                            name = name,
                            statusText = "可播放 (音频流已验证) · ${latency}ms",
                            latencyMs = latency,
                            isAvailable = true,
                            healthStatus = SourceHealthStatus.PLAYABLE,
                            contentType = contentType,
                        )
                    } else if (isJsonApi) {
                        // 尝试从 JSON 中穿透解析直链
                        val body = connection.inputStream.bufferedReader().use { it.readText() }
                        var nestedAudioFound = false
                        try {
                            val json = org.json.JSONObject(body)
                            val directUrl = json.optString("url").takeIf { it.startsWith("http") }
                                ?: json.optJSONObject("data")?.optString("url")?.takeIf { it.startsWith("http") }
                            if (!directUrl.isNullOrBlank()) {
                                val nestedCheck = verifyAudioStream(directUrl)
                                if (nestedCheck.isAudioStream) {
                                    nestedAudioFound = true
                                }
                            }
                        } catch (_: Exception) {}

                        if (nestedAudioFound) {
                            ChannelTestResult(
                                channelKey = key,
                                name = name,
                                statusText = "可播放 (JSON直链已验证) · ${latency}ms",
                                latencyMs = latency,
                                isAvailable = true,
                                healthStatus = SourceHealthStatus.PLAYABLE,
                                contentType = contentType,
                            )
                        } else {
                            ChannelTestResult(
                                channelKey = key,
                                name = name,
                                statusText = "API在线 · ${latency}ms",
                                latencyMs = latency,
                                isAvailable = true,
                                healthStatus = SourceHealthStatus.API_AVAILABLE,
                                contentType = contentType,
                            )
                        }
                    } else {
                        ChannelTestResult(
                            channelKey = key,
                            name = name,
                            statusText = "在线 · ${latency}ms",
                            latencyMs = latency,
                            isAvailable = true,
                            healthStatus = SourceHealthStatus.SEARCH_AVAILABLE,
                            contentType = contentType,
                        )
                    }
                }
                else -> {
                    ChannelTestResult(
                        channelKey = key,
                        name = name,
                        statusText = "API 异常 (HTTP $responseCode)",
                        latencyMs = latency,
                        isAvailable = false,
                        healthStatus = SourceHealthStatus.API_UNAVAILABLE,
                        contentType = contentType,
                    )
                }
            }
        } catch (e: Exception) {
            val latency = (System.currentTimeMillis() - start).coerceAtLeast(1)
            ChannelTestResult(
                channelKey = key,
                name = name,
                statusText = "连接超时 / 离线",
                latencyMs = latency,
                isAvailable = false,
                healthStatus = SourceHealthStatus.API_UNAVAILABLE,
            )
        } finally {
            connection?.disconnect()
        }
    }

    private data class StreamVerification(val isAudioStream: Boolean, val contentType: String)

    private fun verifyAudioStream(targetUrl: String): StreamVerification {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(targetUrl)
            conn = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 3000
                readTimeout = 3000
                requestMethod = "HEAD"
                setRequestProperty("User-Agent", "Deckmusic/0.1.0 (Android)")
            }
            val code = conn.responseCode
            val type = conn.contentType.orEmpty().lowercase()
            val isAudio = (code in 200..299) && (type.contains("audio") || type.contains("mpeg") || type.contains("octet-stream") || type.contains("mp4") || type.contains("flac"))
            StreamVerification(isAudio, type)
        } catch (_: Exception) {
            StreamVerification(false, "")
        } finally {
            conn?.disconnect()
        }
    }
}
