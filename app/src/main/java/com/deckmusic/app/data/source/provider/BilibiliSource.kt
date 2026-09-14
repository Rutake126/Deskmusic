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
 * 严格对齐 FuoEvolve BilibiliProvider 规范：
 * 1. WBI 动态密钥签名（从 nav 接口获取 img_key 与 sub_key 并根据 mixinKeyTable 混淆生成 MD5 签名）
 * 2. DASH 音频流抽取（优先调用 x/player/wbi/playurl 提取最高音质 192k/132k/64k/FLAC 音轨，支持备用节点与普通 durl 容灾）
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

        val mixinKeyTable = intArrayOf(
            46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35,
            27, 43, 5, 49, 33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13,
            37, 48, 7, 16, 24, 55, 40, 61, 26, 17, 0, 1, 60, 51, 30, 4,
            22, 25, 54, 21, 56, 59, 6, 63, 57, 62, 11, 36, 20, 34, 44, 52,
        )

        fun mixinKey(raw: String): String = mixinKeyTable.indices
            .mapNotNull { index -> raw.getOrNull(mixinKeyTable[index]) }
            .joinToString("")
            .take(32)
    }

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    @Volatile
    private var cachedMixinKey: String? = null

    @Volatile
    private var lastWbiKeyFetchTime: Long = 0L

    /**
     * 获取或刷新 WBI 混淆密钥
     */
    internal fun getMixinKey(): String? {
        val now = System.currentTimeMillis()
        val cached = cachedMixinKey
        if (!cached.isNullOrBlank() && (now - lastWbiKeyFetchTime < 12 * 3600 * 1000L)) {
            return cached
        }

        return try {
            val req = Request.Builder()
                .url("https://api.bilibili.com/x/web-interface/nav")
                .header("User-Agent", USER_AGENT)
                .header("Referer", REFERER)
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return cached
                val root = JSONObject(resp.body?.string().orEmpty())
                val data = root.optJSONObject("data")
                val wbiImg = data?.optJSONObject("wbi_img")
                val imgUrl = wbiImg?.optString("img_url").orEmpty()
                val subUrl = wbiImg?.optString("sub_url").orEmpty()
                val imgKey = imgUrl.substringAfterLast('/').substringBeforeLast('.')
                val subKey = subUrl.substringAfterLast('/').substringBeforeLast('.')
                if (imgKey.isNotBlank() && subKey.isNotBlank()) {
                    val key = mixinKey(imgKey + subKey)
                    cachedMixinKey = key
                    lastWbiKeyFetchTime = now
                    key
                } else cached
            }
        } catch (e: Exception) {
            Log.w(TAG, "Fetch wbi keys failed: ${e.message}")
            cached
        }
    }

    /**
     * 对请求参数执行 WBI 签名并返回完整 URL
     */
    internal fun signedQueryUrl(base: String, params: Map<String, String>, overrideKey: String? = null): String {
        val key = overrideKey ?: getMixinKey()
        val wts = (System.currentTimeMillis() / 1000L).toString()
        val allParams = (params + ("wts" to wts))
            .entries
            .sortedBy { it.key }
            .map { entry -> entry.key to entry.value.filterNot { it in "!'()*" } }

        val query = allParams.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }

        if (key.isNullOrBlank()) {
            return "$base?$query"
        }

        val md5Digest = MessageDigest.getInstance("MD5")
        val hash = md5Digest.digest((query + key).toByteArray(Charsets.UTF_8))
        val wRid = hash.joinToString("") { "%02x".format(it) }
        return "$base?$query&w_rid=$wRid"
    }

    /**
     * 搜索 B 站音乐视频并转换为 Song 实体
     */
    suspend fun search(keyword: String, page: Int = 1, pageSize: Int = 30): List<Song> = withContext(Dispatchers.IO) {
        val cleanKeyword = keyword.trim()
        if (cleanKeyword.isEmpty()) return@withContext emptyList()

        try {
            // 1. 优先使用 WBI 签名搜索接口
            val searchParams = mapOf(
                "search_type" to "video",
                "keyword" to cleanKeyword,
                "page" to page.toString(),
                "pagesize" to pageSize.toString(),
            )
            val signedUrl = signedQueryUrl("https://api.bilibili.com/x/web-interface/wbi/search/type", searchParams)
            val request = Request.Builder()
                .url(signedUrl)
                .header("User-Agent", USER_AGENT)
                .header("Referer", REFERER)
                .build()

            var songs = executeSearchRequest(request)
            if (songs.isNotEmpty()) return@withContext songs

            // 2. Fallback: 尝试未签名的普通搜索接口
            val encoded = URLEncoder.encode(cleanKeyword, "UTF-8")
            val fallbackUrl = "https://api.bilibili.com/x/web-interface/search/type?search_type=video&keyword=$encoded&page=$page&pagesize=$pageSize"
            val fallbackRequest = Request.Builder()
                .url(fallbackUrl)
                .header("User-Agent", USER_AGENT)
                .header("Referer", REFERER)
                .build()

            executeSearchRequest(fallbackRequest)
        } catch (e: Exception) {
            Log.e(TAG, "Search Bilibili failed: ${e.message}")
            emptyList()
        }
    }

    private fun executeSearchRequest(request: Request): List<Song> {
        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val bodyStr = response.body?.string().orEmpty()
            val root = JSONObject(bodyStr)
            if (root.optInt("code", -1) != 0) return emptyList()

            val results = root.optJSONObject("data")?.optJSONArray("result") ?: return emptyList()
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
    }

    /**
     * 根据 BVID 解析真实可播放的音频直链（优先调用 WBI 签名的 playurl 获取 DASH 音轨）
     */
    suspend fun resolveStream(bvid: String): ResolvedStream? = withContext(Dispatchers.IO) {
        val cleanBvid = bvid.trim().removePrefix("online://bilibili/").substringBefore("?").substringBefore("/")
        if (cleanBvid.isBlank()) return@withContext null

        try {
            // 1. 获取视频 CID
            val cid = fetchCid(cleanBvid) ?: return@withContext null

            // 2. 优先请求 WBI 签名的播放直链 (fnval=16 请求 DASH 格式音频音轨)
            val wbiPlayUrl = signedQueryUrl(
                "https://api.bilibili.com/x/player/wbi/playurl",
                mapOf(
                    "bvid" to cleanBvid,
                    "cid" to cid.toString(),
                    "fnval" to "16",
                    "fnver" to "0",
                    "fourk" to "1",
                ),
            )
            val wbiStream = requestPlayUrl(wbiPlayUrl)
            if (wbiStream != null) return@withContext wbiStream

            // 3. Fallback: 传统未签名接口
            val fallbackPlayUrl = "https://api.bilibili.com/x/player/playurl?bvid=$cleanBvid&cid=$cid&fnval=16"
            return@withContext requestPlayUrl(fallbackPlayUrl)
        } catch (e: Exception) {
            Log.e(TAG, "Resolve Bilibili stream failed: ${e.message}")
        }
        null
    }

    private fun requestPlayUrl(url: String): ResolvedStream? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Referer", REFERER)
            .build()

        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val bodyStr = response.body?.string().orEmpty()
            val root = JSONObject(bodyStr)
            val data = root.optJSONObject("data") ?: return null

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
                ResolvedStream(
                    url = bestAudioUrl,
                    headers = DEFAULT_HEADERS,
                    quality = bestQuality ?: "128k",
                )
            } else null
        }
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
