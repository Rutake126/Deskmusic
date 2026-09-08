package com.deckmusic.app.data.source

import com.deckmusic.app.data.model.CustomSource
import com.deckmusic.app.data.model.SourceChannel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.regex.Pattern

sealed class ParseResult {
    data class Success(val source: CustomSource, val message: String) : ParseResult()
    data class Error(val errorMessage: String) : ParseResult()
}

object CustomSourceParser {

    private val KNOWN_PLATFORMS = mapOf(
        "kw" to ("酷我音乐 (KW)" to listOf("128k", "320k", "flac")),
        "wy" to ("网易云音乐 (WY)" to listOf("128k", "320k")),
        "tx" to ("QQ 音乐 (TX)" to listOf("128k", "320k")),
        "kg" to ("酷狗音乐 (KG)" to listOf("128k", "320k")),
        "mg" to ("咪咕音乐 (MG)" to listOf("128k", "320k")),
        "bili" to ("哔哩哔哩 (BILI)" to listOf("128k", "320k")),
        "xm" to ("喜马拉雅 (XM)" to listOf("128k")),
    )

    suspend fun parseFromUrl(urlStr: String): ParseResult = withContext(Dispatchers.IO) {
        val trimmed = urlStr.trim()
        if (trimmed.isBlank()) {
            return@withContext ParseResult.Error("音源链接不能为空")
        }
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            return@withContext ParseResult.Error("无效的音源链接地址（必须以 http:// 或 https:// 开头）")
        }

        try {
            val content = fetchUrlWithFallback(trimmed)
            if (content.isBlank()) {
                return@withContext ParseResult.Error("未能获取到音源脚本内容，响应为空")
            }
            parseScript(content, trimmed)
        } catch (e: Exception) {
            ParseResult.Error("网络连接失败：${e.localizedMessage ?: e.message ?: "未知网络错误"}")
        }
    }

    fun parseScript(scriptContent: String, sourceUrl: String = ""): ParseResult {
        try {
            var name = extractRegex(scriptContent, Pattern.compile("""@name\s+([^\r\n]+)"""))
            var version = extractRegex(scriptContent, Pattern.compile("""@version\s+([^\r\n]+)"""))
            var author = extractRegex(scriptContent, Pattern.compile("""@author\s+([^\r\n]+)"""))
            var description = extractRegex(scriptContent, Pattern.compile("""@description\s+([^\r\n]+)"""))

            if (name.isBlank()) {
                name = extractRegex(scriptContent, Pattern.compile("""name\s*:\s*['"]([^'"]+)['"]"""))
            }
            if (name.isBlank()) {
                name = if (sourceUrl.isNotBlank()) {
                    sourceUrl.substringAfterLast("/").substringBefore("?").ifBlank { "自定义在线音源" }
                } else {
                    "自定义在线音源"
                }
            }
            if (version.isBlank()) version = "1.0.0"
            if (author.isBlank()) author = "社区开发者"
            if (description.isBlank()) description = "解析自 $name"

            val channels = mutableListOf<SourceChannel>()

            // 1. 尝试匹配 sources: { ... } 对象
            val sourcesBlockMatch = Pattern.compile("""sources\s*[:=]\s*\{([^{}]+(?:\{[^{}]*\}[^{}]*)*)\}""", Pattern.DOTALL)
                .matcher(scriptContent)
            
            if (sourcesBlockMatch.find()) {
                val block = sourcesBlockMatch.group(1) ?: ""
                for ((key, defaultInfo) in KNOWN_PLATFORMS) {
                    val keyPattern = Pattern.compile("""['"]?$key['"]?\s*:\s*\{([^}]+)\}""")
                    val m = keyPattern.matcher(block)
                    if (m.find()) {
                        val inner = m.group(1) ?: ""
                        val cName = extractRegex(inner, Pattern.compile("""name\s*:\s*['"]([^'"]+)['"]""")).ifBlank { defaultInfo.first }
                        val qualityList = extractQualities(inner).ifEmpty { defaultInfo.second }
                        channels.add(
                            SourceChannel(
                                key = key,
                                name = if (cName.contains("(")) cName else "$cName (${key.uppercase()})",
                                qualitys = qualityList,
                            )
                        )
                    }
                }
            }

            // 2. 如果未解析到渠道，检测脚本中的关键词或回退默认支持的渠道
            if (channels.isEmpty()) {
                for ((key, defaultInfo) in KNOWN_PLATFORMS) {
                    if (scriptContent.contains("'$key'") || scriptContent.contains("\"$key\"") || scriptContent.contains("$key:")) {
                        channels.add(
                            SourceChannel(
                                key = key,
                                name = defaultInfo.first,
                                qualitys = defaultInfo.second,
                            )
                        )
                    }
                }
            }

            // 3. 若仍为空，默认填入经典 5 大渠道
            if (channels.isEmpty()) {
                listOf("kw", "wy", "tx", "kg", "mg").forEach { key ->
                    val defaultInfo = KNOWN_PLATFORMS[key] ?: ("音源渠道 (${key.uppercase()})" to listOf("128k", "320k"))
                    channels.add(
                        SourceChannel(
                            key = key,
                            name = defaultInfo.first,
                            qualitys = defaultInfo.second,
                        )
                    )
                }
            }

            val customSource = CustomSource(
                id = UUID.randomUUID().toString(),
                name = name.trim(),
                url = sourceUrl,
                version = version.trim(),
                author = author.trim(),
                description = description.trim(),
                isActive = true,
                channels = channels,
            )

            return ParseResult.Success(
                source = customSource,
                message = "解析成功：已成功加载【${customSource.name}】(含 ${channels.size} 个音源渠道)",
            )
        } catch (e: Exception) {
            return ParseResult.Error("音源解析失败：${e.localizedMessage ?: e.message}")
        }
    }

    private fun extractRegex(content: String, pattern: Pattern): String {
        val matcher = pattern.matcher(content)
        return if (matcher.find()) {
            matcher.group(1)?.trim().orEmpty()
        } else {
            ""
        }
    }

    private fun extractQualities(innerBlock: String): List<String> {
        val qPattern = Pattern.compile("""qualitys\s*:\s*\[([^\]]+)\]""")
        val m = qPattern.matcher(innerBlock)
        if (m.find()) {
            val raw = m.group(1) ?: ""
            return raw.split(",")
                .map { it.trim().replace("'", "").replace("\"", "") }
                .filter { it.isNotBlank() }
        }
        return emptyList()
    }

    fun fetchUrlWithFallback(urlStr: String): String {
        return try {
            fetchHttp(urlStr)
        } catch (e: Exception) {
            if (urlStr.contains("raw.githubusercontent.com")) {
                val mirrorUrl = "https://ghproxy.net/$urlStr"
                fetchHttp(mirrorUrl)
            } else {
                throw e
            }
        }
    }

    private fun fetchHttp(urlStr: String): String {
        var currentUrl = urlStr
        var redirects = 0
        while (redirects < 5) {
            val connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android; Mobile; rv:109.0) Gecko/109.0 Deckmusic/0.1.0")
                setRequestProperty("Accept", "*/*")
            }

            val responseCode = connection.responseCode
            if (responseCode in 300..399) {
                val newUrl = connection.getHeaderField("Location")
                if (!newUrl.isNullOrBlank()) {
                    currentUrl = newUrl
                    redirects++
                    connection.disconnect()
                    continue
                }
            }

            val stream = if (responseCode in 200..299) connection.inputStream else connection.errorStream
            return try {
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            } finally {
                connection.disconnect()
            }
        }
        throw IllegalStateException("重定向次数过多")
    }
}
