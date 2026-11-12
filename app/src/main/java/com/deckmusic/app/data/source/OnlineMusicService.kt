package com.deckmusic.app.data.source

import android.net.Uri
import android.util.Log
import com.deckmusic.app.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Collections
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 在线音乐搜索与多源解析服务。
 *
 * 核心设计原则：
 * 1. 搜索与直链解耦：搜索阶段负责全量查找歌曲元数据，不因临时没有直链丢弃搜索结果。
 * 2. 多源容灾并行：聚合 网易云 (wy)、QQ 音乐 (tx)、酷狗音乐 (kg)、酷我音乐 (kw) 四大平台。
 * 3. 智能防脏与多版本保留：清洗掉无关脏数据，同时保留 Live/现场版/翻唱等不同版本。
 */
@Singleton
class OnlineMusicService @Inject constructor(
    private val providerManager: com.deckmusic.app.data.source.provider.OnlineProviderManager,
) {

    init {
        SourceResolver.onlineProviderManager = { providerManager }
    }

    companion object {
        const val TAG = "OnlineMusicService"
        var DEBUG_LOG: Boolean = true

        val TRIAL_KEYWORDS = listOf(
            "试听", "试听版", "片段", "副歌", "高潮片段", "伴奏片段", "截取", "截取版",
            "5s", "10s", "15s", "20s", "30s", "45s", "60s", "短版", "抢先听", "铃声", "抖音短视频", "测试"
        )

        val GENRE_KEYWORDS = listOf(
            "古风", "民谣", "轻音乐", "纯音乐", "流行", "摇滚", "电音", "欧美", "粤语",
            "日韩", "二次元", "经典", "伤感", "治愈", "说唱", "中国风", "国风", "爵士", "乡村"
        )
    }

    private fun isTrialOrSnippet(song: Song): Boolean {
        // 1. 时长处于 1s 到 49s 之间（明确为 5s, 15s, 30s 试听片段）直接剔除
        if (song.durationMs in 1..49_999L) {
            return true
        }
        // 2. 标题或专辑中包含试听、片段等关键词直接剔除
        val titleLower = song.title.lowercase()
        val albumLower = song.album.lowercase()
        if (TRIAL_KEYWORDS.any { kw -> titleLower.contains(kw) || albumLower.contains(kw) }) {
            return true
        }
        return false
    }

    private fun calculatePlayabilityPriority(song: Song, keywordLower: String): Int {
        var score = 0
        val isFreeFull = song.sourcePath.contains("free=1")
        if (isFreeFull) {
            score += 100 // 官方原生完整免费版，享有最高优先级
        } else {
            score += 40  // VIP 或备用链路解析版
        }

        val titleLower = song.title.trim().lowercase()
        if (titleLower == keywordLower) {
            score += 60 // 歌名完全精准匹配
        } else if (titleLower.startsWith(keywordLower)) {
            score += 40 // 歌名前缀匹配
        } else if (titleLower.contains(keywordLower)) {
            score += 20 // 歌名包含匹配
        }

        // 标准曲目时长（1.5 分钟到 8 分钟之间），加分保证完整度
        if (song.durationMs in 90_000L..480_000L) {
            score += 30
        } else if (song.durationMs > 480_000L) {
            score += 10
        }

        // 降权电音/现场混音版（若用户未主动搜索现场/DJ）
        if (!keywordLower.contains("live") && titleLower.contains("live")) {
            score -= 15
        }
        if (!keywordLower.contains("dj") && (titleLower.contains("dj") || titleLower.contains("电音"))) {
            score -= 20
        }

        return score
    }

    suspend fun searchOnlineMusic(
        keyword: String,
        onProgressUpdate: ((List<Song>) -> Unit)? = null,
    ): List<Song> = withContext(Dispatchers.IO) {
        val cleanKeyword = keyword.trim()
        if (cleanKeyword.isEmpty()) return@withContext emptyList()
        val startTime = System.currentTimeMillis()

        if (DEBUG_LOG) {
            Log.d(TAG, "[OnlineSearch] keyword=$cleanKeyword, timestamp=$startTime")
        }

        val allResults = Collections.synchronizedList(mutableListOf<Song>())

        val notifyProgress = {
            if (onProgressUpdate != null) {
                val currentSnapshot = synchronized(allResults) { allResults.toList() }
                if (currentSnapshot.isNotEmpty()) {
                    val filtered = processAndSortSongs(currentSnapshot, cleanKeyword)
                    onProgressUpdate(filtered)
                }
            }
        }

        coroutineScope {
            // 1. 网易云音乐 (WY) - 极速主力音源（双重兜底：HTTP Web 搜索 + NeteaseSource 客户端）
            launch {
                val list = withTimeoutOrNull(3500L) {
                    val r = runCatching { searchNetEase(cleanKeyword) }.getOrDefault(emptyList())
                    if (r.isNotEmpty()) r else runCatching { providerManager.netease.search(cleanKeyword) }.getOrDefault(emptyList())
                }.orEmpty()
                if (list.isNotEmpty()) {
                    allResults.addAll(list)
                    notifyProgress()
                }
            }

            // 2. QQ 音乐 (TX) - 极速主力音源
            launch {
                val list = withTimeoutOrNull(3500L) {
                    runCatching { providerManager.qqMusic.search(cleanKeyword) }.getOrDefault(emptyList())
                }.orEmpty()
                if (list.isNotEmpty()) {
                    allResults.addAll(list)
                    notifyProgress()
                }
            }

            // 3. 哔哩哔哩 (Bilibili)
            launch {
                val list = withTimeoutOrNull(3500L) {
                    runCatching { providerManager.bilibili.search(cleanKeyword) }.getOrDefault(emptyList())
                }.orEmpty()
                if (list.isNotEmpty()) {
                    allResults.addAll(list)
                    notifyProgress()
                }
            }

            // 4. YouTube (YTMusic) - 境外音源加设 2.5s 极短保护超时，防止国内无翻墙环境时 TCP SYN 静默挂起 20 秒
            launch {
                val list = withTimeoutOrNull(2500L) {
                    runCatching { providerManager.youtube.search(cleanKeyword) }.getOrDefault(emptyList())
                }.orEmpty()
                if (list.isNotEmpty()) {
                    allResults.addAll(list)
                    notifyProgress()
                }
            }
        }

        val finalSnapshot = synchronized(allResults) { allResults.toList() }
        val sortedSongs = processAndSortSongs(finalSnapshot, cleanKeyword)

        if (DEBUG_LOG) {
            Log.d(TAG, "[Merge] beforeDeduplicate=${finalSnapshot.size}, afterFilterAndSort=${sortedSongs.size}")
            sortedSongs.take(5).forEachIndexed { index, song ->
                Log.d(TAG, "[Result #$index] title=${song.title}, artist=${song.artist}, album=${song.album}, duration=${song.durationMs}ms, sourcePath=${song.sourcePath}")
            }
        }

        sortedSongs
    }

    private fun processAndSortSongs(songs: List<Song>, cleanKeyword: String): List<Song> {
        val deduplicated = deduplicatePreservingVersions(songs)
        val fullSongs = deduplicated.filterNot { isTrialOrSnippet(it) }
        val cleanKw = cleanKeyword.lowercase()
        return fullSongs.sortedWith(
            compareByDescending<Song> { song ->
                calculatePlayabilityPriority(song, cleanKw)
            }.thenByDescending { song ->
                if (song.title.trim().equals(cleanKeyword, ignoreCase = true)) 20 else 0
            }.thenByDescending { song ->
                if (song.durationMs >= 90_000L) 10 else 0
            }
        )
    }

    private fun searchNetEase(keyword: String): List<Song> = runCatching {
        val encoded = URLEncoder.encode(keyword, "UTF-8")
        val urlString = "https://music.163.com/api/search/get/web?csrf_token=&hlpretag=&hlposttag=&s=$encoded&type=1&offset=0&total=true&limit=20"
        val resp = httpGet(urlString, referer = "https://music.163.com")
        val root = JSONObject(resp.body)
        val songs = root.optJSONObject("result")?.optJSONArray("songs")
        val list = mutableListOf<Song>()
        if (songs != null) {
            for (i in 0 until songs.length()) {
                val item = songs.getJSONObject(i)
                val id = item.optLong("id", 0L)
                if (id <= 0L) continue
                val name = item.optString("name").trim()
                val durationMs = item.optLong("duration", 0L)

                // 剔除试听片段
                if (durationMs in 1..49_999L) continue
                if (TRIAL_KEYWORDS.any { name.contains(it, ignoreCase = true) }) continue

                val fee = item.optInt("fee", 0)
                val isFree = (fee == 0)

                val artists = item.optJSONArray("artists")
                val artistName = buildString {
                    if (artists != null) {
                        for (s in 0 until artists.length()) {
                            if (s > 0) append(" / ")
                            append(artists.getJSONObject(s).optString("name"))
                        }
                    }
                }.ifBlank { "未知歌手" }
                val albumObj = item.optJSONObject("album")
                val albumName = albumObj?.optString("name").orEmpty().ifBlank { "网易云单曲" }
                val picUrl = albumObj?.optString("picUrl").takeIf { !it.isNullOrBlank() }
                    ?: albumObj?.optJSONObject("artist")?.optString("img1v1Url")

                val streamUrl = SourceResolver.resolveUrl("wy", id.toString())
                val fakeId = -Math.abs(("wy_$id").hashCode().toLong()).coerceAtLeast(1L)
                val sourcePath = if (isFree) "online://netease/$id?free=1" else "online://netease/$id?vip=1"

                list.add(
                    Song(
                        id = fakeId,
                        title = name,
                        artist = artistName,
                        album = "$albumName · [网易云]",
                        durationMs = durationMs,
                        uri = Uri.parse(streamUrl),
                        albumArtUri = picUrl?.let { Uri.parse(it) },
                        sourcePath = sourcePath,
                    )
                )
            }
        }
        if (DEBUG_LOG) {
            Log.d(TAG, "[NetEase] request=$urlString, httpCode=${resp.statusCode}, rawResultCount=${songs?.length() ?: 0}, parsedResultCount=${list.size}, filteredResultCount=${list.size}")
        }
        list
    }.getOrElse { e ->
        if (DEBUG_LOG) Log.e(TAG, "[NetEase] Failed: ${e.message}")
        emptyList()
    }

    /**
     * 智能去重策略：
     * 1. 保留不同音源平台（网易云、QQ、酷狗、酷我）的同名歌曲，供用户自由选择与切换。
     * 2. 在同一平台内部，对完全相同的歌名+歌手进行去重，同时保留 Live/现场版/Remix 等独立版本。
     */
    private fun deduplicatePreservingVersions(songs: List<Song>): List<Song> {
        return songs.distinctBy { song ->
            val normTitle = song.title.lowercase().trim()
                .replace(" ", "")
                .replace("（", "(")
                .replace("）", ")")
            val normArtist = song.artist.lowercase().trim()
            val platform = song.sourcePath.removePrefix("online://").substringBefore("/")
            "$normTitle@$normArtist@$platform"
        }
    }

    private data class HttpResponse(val statusCode: Int, val body: String, val isSuccess: Boolean)

    private fun httpGet(url: String, referer: String? = null): HttpResponse {
        var connection: HttpURLConnection? = null
        return try {
            val u = URL(url)
            connection = (u.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4000
                readTimeout = 4000
                setRequestProperty("Accept", "application/json, text/plain, */*")
                setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                if (referer != null) setRequestProperty("Referer", referer)
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            HttpResponse(code, text, code in 200..299)
        } catch (e: Exception) {
            HttpResponse(-1, "", false)
        } finally {
            connection?.disconnect()
        }
    }
}

/**
 * 独立的音源直链解析器（SourceResolver）。
 * 集中管理不同平台的音频直链与多链路容灾回退模板。
 */
object SourceResolver {
    private const val TAG = "SourceResolver"
    var onlineProviderManager: (() -> com.deckmusic.app.data.source.provider.OnlineProviderManager?)? = null

    fun resolveUrl(source: String, id: String, quality: String = "128k"): String {
        return when (source.lowercase()) {
            "wy", "netease" -> "https://music.163.com/song/media/outer/url?id=$id.mp3"
            "kw", "kuwo" -> "http://antiserver.kuwo.cn/anti.s?type=convert_url&rid=$id&format=mp3&response=url"
            "kg", "kugou" -> "https://api.injahow.cn/meting/?type=url&id=$id&server=kugou"
            "tx", "qq" -> "https://api.injahow.cn/meting/?type=url&id=$id&server=tencent"
            "mg", "migu" -> "https://api.injahow.cn/meting/?type=url&id=$id&server=migu"
            "bilibili", "bili" -> "https://www.bilibili.com/video/$id"
            "ytmusic", "youtube", "yt" -> "https://music.youtube.com/watch?v=$id"
            else -> "https://api.injahow.cn/meting/?type=url&id=$id"
        }
    }

    /**
     * 异步解析可播放的真实流媒体直链（MP3/M4A/FLAC）。
     * 具备 JSON 实体剥离、302 跳转跟随、多镜像自动容灾以及跨平台自动找寻完整版能力。
     */
    suspend fun resolvePlayableStreamUrl(
        sourcePath: String,
        fallbackTitle: String = "",
        fallbackArtist: String = "",
        expectedDurationMs: Long = 0L,
    ): String? = withContext(Dispatchers.IO) {
        // 0. 优先使用原生增强的 OnlineProviderManager（支持 Bilibili DASH 音频、YouTube 自适应音频、网易云 WeAPI、QQ音乐 Vkey）
        val provider = onlineProviderManager?.invoke()
        if (provider != null) {
            val resolved = runCatching { provider.resolveStream(sourcePath) }.getOrNull()
            if (resolved != null && resolved.url.isNotBlank()) {
                val direct = if (isPlayableAudioUrl(resolved.url)) {
                    resolved.url
                } else {
                    tryExtractStreamUrl(resolved.url)
                }
                if (!direct.isNullOrBlank() && isPlayableAudioUrl(direct)) {
                    Log.i(TAG, "[ProviderManager-Hit] Successfully resolved stream for $sourcePath -> $direct")
                    return@withContext direct
                }
            }
        }

        val platformAndId = parseSourcePath(sourcePath)
        val platform = platformAndId?.first.orEmpty()
        val id = platformAndId?.second.orEmpty()

        val normalizedPlatform = when (platform.lowercase()) {
            "wy", "netease" -> "wy"
            "tx", "qq" -> "tx"
            "kg", "kugou" -> "kg"
            "kw", "kuwo" -> "kw"
            "mg", "migu" -> "mg"
            "bilibili", "bili" -> "bilibili"
            "ytmusic", "youtube", "yt" -> "ytmusic"
            else -> platform.lowercase()
        }

        val isQQMusic = normalizedPlatform == "tx" || sourcePath.startsWith("online://qq/")

        // 2. JS 引擎未命中或未就绪，使用内置官方多链路容灾回退
        if (platform.isNotBlank() && id.isNotBlank()) {
            val candidates = buildCandidateEndpoints(platform, id)
            for (url in candidates) {
                val resolved = tryExtractStreamUrl(url)
                if (!resolved.isNullOrBlank() && isPlayableAudioUrl(resolved)) {
                    return@withContext resolved
                }
            }
        }

        // 3. 若直接解析失败，尝试跨平台公平搜索完整版 (按酷狗/网易云/酷我顺序轮询并匹配原曲时长)
        // 注意：发现中的 QQ 音乐音源只能用 QQ 音乐音源，严禁通过跨平台搜索混入其它平台
        if (!isQQMusic && fallbackTitle.isNotBlank()) {
            val crossMatchedUrl = crossSearchFallback(fallbackTitle, fallbackArtist, platform, expectedDurationMs)
            if (!crossMatchedUrl.isNullOrBlank() && isPlayableAudioUrl(crossMatchedUrl)) {
                return@withContext crossMatchedUrl
            }
        }

        null
    }

    fun isPlayableAudioUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        if (url.startsWith("online://")) return false
        if (url.contains("api.injahow.cn")) return false
        return url.startsWith("http://") || url.startsWith("https://")
    }

    private fun parseSourcePath(sourcePath: String): Pair<String, String>? {
        if (!sourcePath.startsWith("online://")) return null
        val clean = sourcePath.removePrefix("online://")
        val parts = clean.split("/")
        if (parts.size < 2) return null
        val platform = parts[0]
        val id = parts[1].substringBefore("?")
        return platform to id
    }

    private fun buildCandidateEndpoints(platform: String, id: String): List<String> {
        val list = mutableListOf<String>()
        when (platform.lowercase()) {
            "wy", "netease" -> {
                list.add("https://music.163.com/song/media/outer/url?id=$id.mp3")
                list.add("https://api.injahow.cn/meting/?type=url&id=$id&server=netease")
                list.add("https://oiapi.net/api/Music_163?id=$id")
            }
            "tx", "qq" -> {
                list.add("https://api.injahow.cn/meting/?type=url&id=$id&server=tencent")
            }
            "kw", "kuwo" -> {
                list.add("http://antiserver.kuwo.cn/anti.s?type=convert_url&rid=$id&format=mp3&response=url")
                list.add("https://api.injahow.cn/meting/?type=url&id=$id&server=kuwo")
                list.add("https://mcp.nianxinxz.com/share/ceshi/kw.php?id=$id&level=128k&type=mp3")
            }
            "kg", "kugou" -> {
                list.add("http://m.kugou.com/app/i/getSongInfo.php?cmd=playInfo&hash=$id")
                list.add("https://api.injahow.cn/meting/?type=url&id=$id&server=kugou")
            }
            "mg", "migu" -> {
                list.add("https://api.injahow.cn/meting/?type=url&id=$id&server=migu")
            }
            else -> {
                list.add("https://api.injahow.cn/meting/?type=url&id=$id")
            }
        }
        return list
    }

    internal fun tryExtractStreamUrl(targetUrl: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            val u = URL(targetUrl)
            conn = (u.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 3500
                readTimeout = 3500
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
            }
            val code = conn.responseCode
            val location = conn.getHeaderField("Location").orEmpty().trim()
            val contentType = conn.contentType.orEmpty().lowercase()

            // 1. 302 重定向
            if (code in 300..399 && location.startsWith("http")) {
                if (location.contains("404") || location.contains("null") || location.endsWith("/404")) {
                    return null
                }
                return location
            }

            // 2. 200 响应
            if (code in 200..299) {
                if (contentType.contains("audio") || contentType.contains("mpeg") || contentType.contains("octet-stream")) {
                    return targetUrl
                }
                val text = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }.trim()
                if (text.startsWith("{") && text.endsWith("}")) {
                    val json = JSONObject(text)
                    val directUrl = json.optString("url").takeIf { it.isNotBlank() && it.startsWith("http") }
                        ?: json.optJSONObject("data")?.optString("url")?.takeIf { it.isNotBlank() && it.startsWith("http") }
                        ?: json.optJSONObject("data")?.optString("play_url")?.takeIf { it.isNotBlank() && it.startsWith("http") }
                        ?: json.optString("location").takeIf { it.isNotBlank() && it.startsWith("http") }
                    if (directUrl != null) return directUrl
                }
                if (text.startsWith("http://") || text.startsWith("https://")) {
                    return text.lines().firstOrNull { it.startsWith("http") }?.trim()
                }
            }
            null
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * 多源轮询容灾跨搜（避免单一锁定酷我）：
     * 依次尝试酷狗、网易云、酷我，谁先成功返回与原曲时长最接近且可用的音频流就使用谁。
     */
    internal fun crossSearchFallback(
        title: String,
        artist: String,
        originalPlatform: String = "",
        expectedDurationMs: Long = 0L,
    ): String? {
        val cleanArtist = if (artist.contains("未知歌手")) "" else artist
        val query = "$title $cleanArtist".trim()
        if (query.isBlank()) return null
        val normPlatform = originalPlatform.lowercase()

        // 尝试网易云容灾替补
        if (normPlatform != "wy" && normPlatform != "netease") {
            val wyStream = fallbackSearchNetEase(query, expectedDurationMs)
            if (!wyStream.isNullOrBlank()) {
                Log.i(TAG, "[CrossFallback-WY] Matched playable stream for $query")
                return wyStream
            }
        }
        return null
    }

    private fun fetchText(urlStr: String, referer: String? = null): String? {
        var conn: HttpURLConnection? = null
        return try {
            val u = URL(urlStr)
            conn = (u.openConnection() as HttpURLConnection).apply {
                connectTimeout = 3500
                readTimeout = 3500
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                if (referer != null) setRequestProperty("Referer", referer)
            }
            if (conn.responseCode in 200..299) {
                BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
            } else null
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun fallbackSearchNetEase(query: String, expectedDurationMs: Long = 0L): String? = runCatching {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val searchUrl = "https://music.163.com/api/search/get/web?csrf_token=&hlpretag=&hlposttag=&s=$encoded&type=1&offset=0&total=true&limit=6"
        val respText = fetchText(searchUrl, referer = "https://music.163.com") ?: return@runCatching null
        val root = JSONObject(respText)
        val songs = root.optJSONObject("result")?.optJSONArray("songs") ?: return@runCatching null
        val candidates = mutableListOf<JSONObject>()
        for (i in 0 until songs.length()) {
            val item = songs.getJSONObject(i)
            val durMs = item.optLong("duration", 0L)
            val name = item.optString("name").orEmpty()
            if (expectedDurationMs > 50_000L && durMs in 1..49_999L) continue
            if (name.contains("[片段]") || name.contains("[试听]") || name.contains("铃声")) continue
            candidates.add(item)
        }
        if (expectedDurationMs > 0L && candidates.size > 1) {
            candidates.sortBy { item ->
                val durMs = item.optLong("duration", 0L)
                if (durMs > 0L) kotlin.math.abs(durMs - expectedDurationMs) else Long.MAX_VALUE
            }
        }
        for (item in candidates) {
            val id = item.optLong("id", 0L)
            if (id > 0L) {
                val resolved = tryExtractStreamUrl("https://music.163.com/song/media/outer/url?id=$id.mp3")
                if (!resolved.isNullOrBlank()) return@runCatching resolved
            }
        }
        null
    }.getOrNull()

}
