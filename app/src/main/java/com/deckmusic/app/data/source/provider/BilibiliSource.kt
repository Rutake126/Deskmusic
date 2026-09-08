package com.deckmusic.app.data.source.provider

import android.net.Uri
import android.util.Log
import com.deckmusic.app.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 哔哩哔哩 (Bilibili) 音频源服务
 * 
 * 移植自 FuoEvolve BilibiliProvider：
 * 1. 视频/音频综合搜索与元数据清洗（自动过滤 HTML 标签、分 P 处理、时长规范化）
 * 2. DASH 音频流解析（提取最高音质 192k/132k/64k 音轨，支持备用节点容灾）
 * 3. 热门音乐榜单（Music Ranking rid=28）与推荐歌单提取
 * 4. 自动携带 B 站防盗链 Referer 与 User-Agent
 */
@Singleton
class BilibiliSource @Inject constructor() {

    companion object {
        private const val TAG = "BilibiliSource"
        const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        const val REFERER = "https://www.bilibili.com/"

        val DEFAULT_HEADERS = mapOf(
            "User-Agent" to USER_AGENT,
            "Referer" to REFERER,
        )
    }

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    /**
     * 搜索 B 站音乐视频并转换为 Song 实体
     */
    suspend fun search(keyword: String, page: Int = 1, pageSize: Int = 30): List<Song> = withContext(Dispatchers.IO) {
        val cleanKeyword = keyword.trim()
        if (cleanKeyword.isEmpty()) return@withContext emptyList()

        try {
            val encoded = URLEncoder.encode(cleanKeyword, "UTF-8")
            val url = "https://api.bilibili.com/x/web-interface/search/type?search_type=video&keyword=$encoded&page=$page&pagesize=$pageSize"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Referer", REFERER)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                val bodyStr = response.body?.string().orEmpty()
                val root = JSONObject(bodyStr)
                if (root.optInt("code", -1) != 0) return@withContext emptyList()

                val results = root.optJSONObject("data")?.optJSONArray("result") ?: return@withContext emptyList()
                val songList = mutableListOf<Song>()

                for (i in 0 until results.length()) {
                    val item = results.getJSONObject(i)
                    val bvid = item.optString("bvid").ifBlank { item.optString("bv_id") }
                    if (bvid.isBlank()) continue

                    val rawTitle = item.optString("title")
                    val cleanTitle = stripHtml(rawTitle)
                    val author = item.optString("author").ifBlank { "Bilibili UP主" }
                    val pic = normalizeCover(item.optString("pic"))
                    val durationMs = parseDuration(item.optString("duration"))

                    val fakeId = -Math.abs(("bili_$bvid").hashCode().toLong()).coerceAtLeast(1L)
                    val placeholderUri = Uri.parse("https://www.bilibili.com/video/$bvid")

                    songList.add(
                        Song(
                            id = fakeId,
                            title = cleanTitle,
                            artist = author,
                            album = "哔哩哔哩单曲 · [B站]",
                            durationMs = durationMs,
                            uri = placeholderUri,
                            albumArtUri = pic?.let { Uri.parse(it) },
                            sourcePath = "online://bilibili/$bvid",
                        )
                    )
                }
                songList
            }
        } catch (e: Exception) {
            Log.e(TAG, "Search Bilibili failed: ${e.message}")
            emptyList()
        }
    }

    /**
     * 根据 BVID 解析真实可播放的音频直链
     */
    suspend fun resolveStream(bvid: String): ResolvedStream? = withContext(Dispatchers.IO) {
        val cleanBvid = bvid.trim().removePrefix("online://bilibili/").substringBefore("?").substringBefore("/")
        if (cleanBvid.isBlank()) return@withContext null

        try {
            // 1. 获取视频 CID
            val cid = fetchCid(cleanBvid) ?: return@withContext null

            // 2. 请求播放直链 (fnval=16 请求 DASH 格式音频音轨)
            val playUrl = "https://api.bilibili.com/x/player/playurl?bvid=$cleanBvid&cid=$cid&fnval=16"
            val request = Request.Builder()
                .url(playUrl)
                .header("User-Agent", USER_AGENT)
                .header("Referer", REFERER)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val bodyStr = response.body?.string().orEmpty()
                val root = JSONObject(bodyStr)
                val data = root.optJSONObject("data") ?: return@withContext null

                // 优先从 DASH 结构中提取音频
                val dash = data.optJSONObject("dash")
                val audioArr = dash?.optJSONArray("audio")
                var bestAudioUrl: String? = null
                var bestQuality: String? = null

                if (audioArr != null && audioArr.length() > 0) {
                    var maxBandwidth = 0L
                    for (i in 0 until audioArr.length()) {
                        val audioItem = audioArr.getJSONObject(i)
                        val bandwidth = audioItem.optLong("bandwidth", 0L)
                        val id = audioItem.optInt("id", 0)
                        val streamUrl = audioItem.optString("baseUrl")
                            .ifBlank { audioItem.optJSONArray("backupUrl")?.optString(0).orEmpty() }
                            .ifBlank { audioItem.optString("base_url") }

                        if (streamUrl.isNotBlank() && (bestAudioUrl == null || bandwidth > maxBandwidth)) {
                            maxBandwidth = bandwidth
                            bestAudioUrl = streamUrl
                            bestQuality = when (id) {
                                30280 -> "192k"
                                30232 -> "132k"
                                30216 -> "64k"
                                30251 -> "FLAC"
                                else -> "${bandwidth / 1000}k"
                            }
                        }
                    }
                }

                // 若无 DASH，降级尝试传统 durl
                if (bestAudioUrl.isNullOrBlank()) {
                    val durl = data.optJSONArray("durl")?.optJSONObject(0)
                    bestAudioUrl = durl?.optString("url")
                }

                if (!bestAudioUrl.isNullOrBlank()) {
                    return@withContext ResolvedStream(
                        url = bestAudioUrl,
                        headers = DEFAULT_HEADERS,
                        quality = bestQuality ?: "128k",
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Resolve Bilibili stream failed: ${e.message}")
        }
        null
    }

    /**
     * 获取 B 站音乐区排行榜 (rid=28 音乐分区)
     */
    suspend fun fetchMusicRanking(): List<Song> = withContext(Dispatchers.IO) {
        try {
            val url = "https://api.bilibili.com/x/web-interface/ranking/v2?rid=28&type=all"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Referer", REFERER)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                val bodyStr = response.body?.string().orEmpty()
                val root = JSONObject(bodyStr)
                val list = root.optJSONObject("data")?.optJSONArray("list") ?: return@withContext emptyList()

                val songs = mutableListOf<Song>()
                for (i in 0 until list.length()) {
                    val item = list.getJSONObject(i)
                    val bvid = item.optString("bvid")
                    if (bvid.isBlank()) continue

                    val title = stripHtml(item.optString("title"))
                    val author = item.optJSONObject("owner")?.optString("name") ?: "B站音乐人"
                    val pic = normalizeCover(item.optString("pic"))
                    val durationSec = item.optLong("duration", 0L)

                    val fakeId = -Math.abs(("bili_rank_$bvid").hashCode().toLong()).coerceAtLeast(1L)
                    songs.add(
                        Song(
                            id = fakeId,
                            title = title,
                            artist = author,
                            album = "B站音乐热榜 · [Bilibili]",
                            durationMs = durationSec * 1000L,
                            uri = Uri.parse("https://www.bilibili.com/video/$bvid"),
                            albumArtUri = pic?.let { Uri.parse(it) },
                            sourcePath = "online://bilibili/$bvid",
                        )
                    )
                }
                songs
            }
        } catch (e: Exception) {
            Log.e(TAG, "Fetch Bilibili music ranking failed: ${e.message}")
            emptyList()
        }
    }

    private fun fetchCid(bvid: String): Long? {
        val viewUrl = "https://api.bilibili.com/x/web-interface/view?bvid=$bvid"
        val request = Request.Builder()
            .url(viewUrl)
            .header("User-Agent", USER_AGENT)
            .header("Referer", REFERER)
            .build()

        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val text = response.body?.string().orEmpty()
            val root = JSONObject(text)
            val data = root.optJSONObject("data") ?: return null
            data.optLong("cid", 0L).takeIf { it > 0L }
                ?: data.optJSONArray("pages")?.optJSONObject(0)?.optLong("cid", 0L)?.takeIf { it > 0L }
        }
    }

    private fun stripHtml(html: String): String = html
        .replace(Regex("<em[^>]*>"), "")
        .replace("</em>", "")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .trim()

    private fun normalizeCover(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return if (raw.startsWith("//")) "https:$raw" else raw
    }

    private fun parseDuration(durationStr: String): Long {
        if (durationStr.isBlank()) return 0L
        val parts = durationStr.split(":")
        return when (parts.size) {
            2 -> {
                val m = parts[0].toLongOrNull() ?: 0L
                val s = parts[1].toLongOrNull() ?: 0L
                (m * 60 + s) * 1000L
            }
            3 -> {
                val h = parts[0].toLongOrNull() ?: 0L
                val m = parts[1].toLongOrNull() ?: 0L
                val s = parts[2].toLongOrNull() ?: 0L
                (h * 3600 + m * 60 + s) * 1000L
            }
            else -> durationStr.toLongOrNull()?.let { it * 1000L } ?: 0L
        }
    }
}
