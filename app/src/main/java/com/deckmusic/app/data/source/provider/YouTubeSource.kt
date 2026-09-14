package com.deckmusic.app.data.source.provider

import android.net.Uri
import android.util.Log
import com.deckmusic.app.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * YouTube Music 音源服务
 *
 * 严格对齐 FuoEvolve YtMusicProvider 规范：
 * 1. InnerTube 树形多层级曲目解析（提取真实曲名、歌手名、专辑名、真实时长与高清封面）
 * 2. 多梯队自适应音频直链提取：
 *    - 第一梯队：ANDROID_VR (Oculus Quest 3, client 28) 携带 X-Goog-Visitor-Id，免签名直接获取高码率音频直链
 *    - 第二梯队：移动端官方 ANDROID (Client 3, 20.10.38)
 *    - 第三梯队：Web 端 (WEB_REMIX) + SignatureDecipher 逆向解密 signatureCipher
 * 3. 热门流行趋势与排行榜动态拉取 (FEmusic_charts / FEmusic_home)
 */
@Singleton
class YouTubeSource @Inject constructor() {

    companion object {
        private const val TAG = "YouTubeSource"
        const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private const val YTM_ORIGIN = "https://music.youtube.com"
        private const val YOUTUBE_API_BASE = "https://www.youtube.com/youtubei/v1"
        private const val ANDROID_VR_CLIENT_NAME = "28"
        private const val ANDROID_VR_CLIENT_VERSION = "1.65.10"
        private const val ANDROID_VR_USER_AGENT =
            "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
        private const val ANDROID_CLIENT_NAME = "3"
        private const val ANDROID_CLIENT_VERSION = "20.10.38"
        private const val ANDROID_USER_AGENT =
            "com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip"

        fun dynamicClientVersion(nowMillis: Long = System.currentTimeMillis()): String {
            val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
            cal.timeInMillis = nowMillis
            val year = cal.get(Calendar.YEAR)
            val month = cal.get(Calendar.MONTH) + 1
            val day = cal.get(Calendar.DAY_OF_MONTH)
            return "1.${year.toString().padStart(4, '0')}${month.toString().padStart(2, '0')}${day.toString().padStart(2, '0')}.01.00"
        }
    }

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    @Volatile
    private var visitorId: String? = null

    @Volatile
    private var playerJsUrl: String? = null

    @Volatile
    private var signatureDecipher: SignatureDecipher? = null

    /**
     * 搜索 YouTube Music 音乐并解析真实曲目元数据
     */
    suspend fun search(keyword: String, limit: Int = 30): List<Song> = withContext(Dispatchers.IO) {
        val cleanKeyword = keyword.trim()
        if (cleanKeyword.isEmpty()) return@withContext emptyList()

        try {
            // 1. 优先使用 YouTube Music WebRemix 接口搜索
            val payload = JSONObject().apply {
                put("query", cleanKeyword)
                put(
                    "context",
                    JSONObject().apply {
                        put(
                            "client",
                            JSONObject().apply {
                                put("clientName", "WEB_REMIX")
                                put("clientVersion", dynamicClientVersion())
                                put("hl", "zh-CN")
                                put("gl", "US")
                            },
                        )
                    },
                )
            }

            val request = Request.Builder()
                .url("$YTM_ORIGIN/youtubei/v1/search")
                .header("User-Agent", USER_AGENT)
                .header("Referer", "$YTM_ORIGIN/")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val bodyStr = response.body?.string().orEmpty()
                    val root = JSONObject(bodyStr)
                    val songs = mutableListOf<Song>()
                    collectSearchItems(root, songs)
                    if (songs.isNotEmpty()) {
                        return@withContext songs.distinctBy { it.id }.take(limit)
                    }
                }
            }

            // 2. Fallback: 使用 YouTube Web 接口通用搜索
            val fallbackPayload = JSONObject().apply {
                put("query", "$cleanKeyword 音乐")
                put(
                    "context",
                    JSONObject().apply {
                        put(
                            "client",
                            JSONObject().apply {
                                put("clientName", "ANDROID")
                                put("clientVersion", ANDROID_CLIENT_VERSION)
                                put("hl", "zh-CN")
                                put("gl", "US")
                            },
                        )
                    },
                )
            }
            val fbRequest = Request.Builder()
                .url("$YOUTUBE_API_BASE/search")
                .header("User-Agent", USER_AGENT)
                .post(fallbackPayload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            client.newCall(fbRequest).execute().use { fbResponse ->
                if (!fbResponse.isSuccessful) return@withContext emptyList()
                val root = JSONObject(fbResponse.body?.string().orEmpty())
                val songs = mutableListOf<Song>()
                collectSearchItems(root, songs)
                songs.distinctBy { it.id }.take(limit)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Search YouTube Music failed: ${e.message}")
            emptyList()
        }
    }

    /**
     * 多梯队解析真实可播放的音频直链
     */
    suspend fun resolveStream(videoId: String): ResolvedStream? = withContext(Dispatchers.IO) {
        val cleanId = videoId.trim().removePrefix("online://ytmusic/").substringBefore("?").substringBefore("/")
        if (cleanId.isBlank()) return@withContext null

        try {
            // 第一梯队：ANDROID_VR (Quest 3) 携带 Visitor ID，无需解密直出音频
            val vrStream = resolveViaAndroidVr(cleanId)
            if (vrStream != null) {
                Log.d(TAG, "[YouTube-Hit] ANDROID_VR stream resolved for $cleanId")
                return@withContext vrStream
            }

            // 第二梯队：官方 ANDROID Client
            val androidStream = resolveViaAndroid(cleanId)
            if (androidStream != null) {
                Log.d(TAG, "[YouTube-Hit] ANDROID stream resolved for $cleanId")
                return@withContext androidStream
            }

            // 第三梯队：Web 端 + SignatureDecipher
            val webStream = resolveViaWeb(cleanId)
            if (webStream != null) {
                Log.d(TAG, "[YouTube-Hit] Web stream with decipher resolved for $cleanId")
                return@withContext webStream
            }
        } catch (e: Exception) {
            Log.e(TAG, "Resolve YouTube stream failed for $cleanId: ${e.message}")
        }
        null
    }

    /**
     * 获取 YouTube 热门流行单曲
     */
    suspend fun fetchTrendingMusic(): List<Song> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("browseId", "FEmusic_charts")
                put(
                    "formData",
                    JSONObject().apply {
                        put("selectedValues", JSONArray().apply { put("ZZ") })
                    },
                )
                put(
                    "context",
                    JSONObject().apply {
                        put(
                            "client",
                            JSONObject().apply {
                                put("clientName", "WEB_REMIX")
                                put("clientVersion", dynamicClientVersion())
                                put("hl", "zh-CN")
                                put("gl", "US")
                            },
                        )
                    },
                )
            }
            val request = Request.Builder()
                .url("$YTM_ORIGIN/youtubei/v1/browse")
                .header("User-Agent", USER_AGENT)
                .header("Referer", "$YTM_ORIGIN/")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val root = JSONObject(response.body?.string().orEmpty())
                    val songs = mutableListOf<Song>()
                    collectSearchItems(root, songs)
                    if (songs.isNotEmpty()) {
                        return@withContext songs.distinctBy { it.id }.take(30)
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Fetch trending music charts failed: ${e.message}")
        }
        search("Global Top Hits 2026", limit = 25)
    }

    // ==========================================
    // 多梯队 Player 直链解析核心实现
    // ==========================================

    private fun resolveViaAndroidVr(videoId: String): ResolvedStream? {
        ensureVisitorId()
        val visitor = visitorId
        val sts = fallbackSignatureTimestamp()

        val payload = JSONObject().apply {
            put(
                "context",
                JSONObject().apply {
                    put(
                        "client",
                        JSONObject().apply {
                            put("clientName", "ANDROID_VR")
                            put("clientVersion", ANDROID_VR_CLIENT_VERSION)
                            put("deviceMake", "Oculus")
                            put("deviceModel", "Quest 3")
                            put("androidSdkVersion", 32)
                            put("userAgent", ANDROID_VR_USER_AGENT)
                            put("osName", "Android")
                            put("osVersion", "12L")
                            put("hl", "en")
                            put("timeZone", "UTC")
                            put("utcOffsetMinutes", 0)
                        },
                    )
                    put("user", JSONObject())
                },
            )
            put("videoId", videoId)
            put(
                "playbackContext",
                JSONObject().apply {
                    put(
                        "contentPlaybackContext",
                        JSONObject().apply {
                            put("html5Preference", "HTML5_PREF_WANTS")
                            put("signatureTimestamp", sts)
                        },
                    )
                },
            )
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }

        val reqBuilder = Request.Builder()
            .url("$YOUTUBE_API_BASE/player?prettyPrint=false")
            .header("Content-Type", "application/json")
            .header("User-Agent", ANDROID_VR_USER_AGENT)
            .header("Origin", "https://www.youtube.com")
            .header("X-Youtube-Client-Name", ANDROID_VR_CLIENT_NAME)
            .header("X-Youtube-Client-Version", ANDROID_VR_CLIENT_VERSION)

        if (!visitor.isNullOrBlank()) {
            reqBuilder.header("X-Goog-Visitor-Id", visitor)
        }

        return client.newCall(reqBuilder.post(payload.toString().toRequestBody(JSON_MEDIA_TYPE)).build()).execute().use { response ->
            if (!response.isSuccessful) return null
            val root = JSONObject(response.body?.string().orEmpty())
            val status = root.optJSONObject("playabilityStatus")?.optString("status")
            if (status != null && status != "OK") return null
            val streamingData = root.optJSONObject("streamingData") ?: return null
            val adaptiveFormats = streamingData.optJSONArray("adaptiveFormats") ?: return null
            extractBestAudioFormat(adaptiveFormats, requireDirectUrl = true)
        }
    }

    private fun resolveViaAndroid(videoId: String): ResolvedStream? {
        val payload = JSONObject().apply {
            put(
                "context",
                JSONObject().apply {
                    put(
                        "client",
                        JSONObject().apply {
                            put("clientName", "ANDROID")
                            put("clientVersion", ANDROID_CLIENT_VERSION)
                            put("androidSdkVersion", 30)
                            put("hl", "zh_CN")
                        },
                    )
                    put("user", JSONObject())
                },
            )
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }

        val request = Request.Builder()
            .url("$YOUTUBE_API_BASE/player?prettyPrint=false")
            .header("Content-Type", "application/json")
            .header("User-Agent", ANDROID_USER_AGENT)
            .header("Origin", "https://www.youtube.com")
            .header("X-Youtube-Client-Name", ANDROID_CLIENT_NAME)
            .header("X-Youtube-Client-Version", ANDROID_CLIENT_VERSION)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val root = JSONObject(response.body?.string().orEmpty())
            val status = root.optJSONObject("playabilityStatus")?.optString("status")
            if (status != null && status != "OK") return null
            val streamingData = root.optJSONObject("streamingData") ?: return null
            val adaptiveFormats = streamingData.optJSONArray("adaptiveFormats") ?: return null
            extractBestAudioFormat(adaptiveFormats, requireDirectUrl = true)
        }
    }

    private fun resolveViaWeb(videoId: String): ResolvedStream? {
        val sts = fallbackSignatureTimestamp()
        val payload = JSONObject().apply {
            put(
                "context",
                JSONObject().apply {
                    put(
                        "client",
                        JSONObject().apply {
                            put("clientName", "WEB_REMIX")
                            put("clientVersion", dynamicClientVersion())
                            put("hl", "zh-CN")
                            put("gl", "US")
                        },
                    )
                },
            )
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
            put(
                "playbackContext",
                JSONObject().apply {
                    put("contentPlaybackContext", JSONObject().apply { put("signatureTimestamp", sts) })
                },
            )
        }

        val request = Request.Builder()
            .url("$YTM_ORIGIN/youtubei/v1/player")
            .header("User-Agent", USER_AGENT)
            .header("Origin", YTM_ORIGIN)
            .header("Referer", "$YTM_ORIGIN/")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val root = JSONObject(response.body?.string().orEmpty())
            val streamingData = root.optJSONObject("streamingData") ?: return null
            val adaptiveFormats = streamingData.optJSONArray("adaptiveFormats") ?: return null
            extractBestAudioFormat(adaptiveFormats, requireDirectUrl = false)
        }
    }

    private fun extractBestAudioFormat(formats: JSONArray, requireDirectUrl: Boolean): ResolvedStream? {
        var bestAudioUrl: String? = null
        var bestBitrate = 0
        var bestQuality = "128k"
        var bestDurationMs: Long? = null

        for (i in 0 until formats.length()) {
            val format = formats.optJSONObject(i) ?: continue
            val mimeType = format.optString("mimeType")
            if (!mimeType.startsWith("audio/")) continue

            val bitrate = format.optInt("bitrate", 0)
            var url = format.optString("url")
            if (url.isBlank() && !requireDirectUrl) {
                val cipher = format.optString("signatureCipher").ifBlank { format.optString("cipher") }
                if (cipher.isNotBlank()) {
                    url = decodeSignatureCipher(cipher).orEmpty()
                }
            }

            if (url.isNotBlank() && bitrate > bestBitrate) {
                bestBitrate = bitrate
                bestAudioUrl = url
                bestQuality = format.optString("audioQuality").ifBlank { "${bitrate / 1000}k" }
                val approxMs = format.optLong("approxDurationMs", 0L)
                if (approxMs > 0L) bestDurationMs = approxMs
            }
        }

        return bestAudioUrl?.let {
            ResolvedStream(
                url = it,
                headers = mapOf(
                    "User-Agent" to USER_AGENT,
                    "Referer" to "$YTM_ORIGIN/",
                ),
                quality = bestQuality,
                durationMs = bestDurationMs,
            )
        }
    }

    private fun decodeSignatureCipher(cipherText: String): String? {
        if (cipherText.isBlank()) return null
        val params = cipherText.split('&').mapNotNull { part ->
            val idx = part.indexOf('=')
            if (idx <= 0) null else Uri.decode(part.substring(0, idx)) to Uri.decode(part.substring(idx + 1))
        }.toMap()

        val rawUrl = params["url"] ?: return null
        val sig = params["s"] ?: return rawUrl
        val decipher = signatureDecipher ?: loadSignatureDecipher() ?: return null
        val decodedSig = decipher.decode(sig)
        val paramName = params["sp"].takeIf { !it.isNullOrBlank() } ?: "sig"
        val sep = if (rawUrl.contains('?')) '&' else '?'
        return "$rawUrl$sep$paramName=${Uri.encode(decodedSig)}"
    }

    private fun loadSignatureDecipher(): SignatureDecipher? {
        val jsUrl = playerJsUrl.takeIf { !it.isNullOrBlank() } ?: ensurePlayerJsUrl() ?: return null
        val fullUrl = if (jsUrl.startsWith("http")) jsUrl else "https://www.youtube.com$jsUrl"
        return try {
            val req = Request.Builder().url(fullUrl).header("User-Agent", USER_AGENT).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val js = resp.body?.string().orEmpty()
                SignatureDecipher.parse(js)?.also { signatureDecipher = it }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Load player js decipher failed: ${e.message}")
            null
        }
    }

    private fun ensureVisitorId() {
        if (!visitorId.isNullOrBlank()) return
        try {
            val req = Request.Builder()
                .url("https://www.youtube.com/watch?v=jNQXAC9IVRw")
                .header("User-Agent", USER_AGENT)
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Cookie", "SOCS=CAI")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return
                val html = resp.body?.string().orEmpty()
                val vMatch = Regex(""""VISITOR_DATA"\s*:\s*"([^"]+)"""").find(html)
                    ?: Regex("""["']VISITOR_DATA["']\s*[:=]\s*["']([^"']+)["']""").find(html)
                visitorId = vMatch?.groupValues?.getOrNull(1)

                val jsMatch = Regex("""["'](?:playerUrl|PLAYER_JS_URL)["']\s*:\s*["']([^"']+)["']""").find(html)
                    ?: Regex("""/s/player/[^"']+/base\.js""").find(html)
                if (playerJsUrl.isNullOrBlank()) {
                    playerJsUrl = jsMatch?.groupValues?.getOrNull(1) ?: jsMatch?.value
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Fetch visitorId failed: ${e.message}")
        }
    }

    private fun ensurePlayerJsUrl(): String? {
        ensureVisitorId()
        return playerJsUrl
    }

    private fun fallbackSignatureTimestamp(nowMillis: Long = System.currentTimeMillis()): Int {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.timeInMillis = nowMillis
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val stamp = year * 10_000 + month * 100 + day
        return stamp - 1
    }

    // ==========================================
    // InnerTube 真实曲目树形响应解析核心实现
    // ==========================================

    internal fun collectSearchItems(json: Any?, output: MutableList<Song>) {
        when (json) {
            is JSONObject -> {
                val musicItem = json.optJSONObject("musicResponsiveListItemRenderer")
                if (musicItem != null) {
                    parseMusicResponsiveListItem(musicItem)?.let { output.add(it) }
                }
                val videoItem = json.optJSONObject("videoRenderer")
                if (videoItem != null) {
                    parseVideoRenderer(videoItem)?.let { output.add(it) }
                }
                val it = json.keys()
                if (it != null) {
                    while (it.hasNext()) {
                        val key = it.next()
                        collectSearchItems(json.opt(key), output)
                    }
                }
            }
            is JSONArray -> {
                for (i in 0 until json.length()) {
                    collectSearchItems(json.opt(i), output)
                }
            }
        }
    }

    private fun parseMusicResponsiveListItem(item: JSONObject): Song? {
        val videoId = item.optJSONObject("playlistItemData")?.optString("videoId")?.takeIf { it.isNotBlank() }
            ?: item.optString("videoId").takeIf { it.isNotBlank() }
            ?: item.optJSONObject("navigationEndpoint")?.optJSONObject("watchEndpoint")?.optString("videoId")?.takeIf { it.isNotBlank() }
            ?: return null

        val flexColumns = item.optJSONArray("flexColumns") ?: return null
        var title = ""
        var artist = ""
        var album = ""
        var durationMs = 0L

        if (flexColumns.length() > 0) {
            val col0 = flexColumns.optJSONObject(0)?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            val runs0 = col0?.optJSONObject("text")?.optJSONArray("runs")
            title = runs0?.optJSONObject(0)?.optString("text").orEmpty().trim()
        }

        if (flexColumns.length() > 1) {
            val col1 = flexColumns.optJSONObject(1)?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            val runs1 = col1?.optJSONObject("text")?.optJSONArray("runs")
            if (runs1 != null) {
                val textParts = mutableListOf<String>()
                for (i in 0 until runs1.length()) {
                    val t = runs1.optJSONObject(i)?.optString("text").orEmpty().trim()
                    if (t.isNotBlank() && t != "•" && t != "/" && t != "\\") {
                        textParts.add(t)
                    }
                }
                if (textParts.isNotEmpty()) {
                    artist = textParts[0]
                }
                if (textParts.size > 1) {
                    val last = textParts.last()
                    val parsedDur = parseDurationMs(last)
                    if (parsedDur > 0L) {
                        durationMs = parsedDur
                        if (textParts.size > 2) {
                            album = textParts[1]
                        }
                    } else {
                        album = textParts[1]
                    }
                }
            }
        }

        val thumbRenderer = item.optJSONObject("thumbnailRenderer")?.optJSONObject("musicThumbnailRenderer")
        val thumbnails = thumbRenderer?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        val coverUrl = if (thumbnails != null && thumbnails.length() > 0) {
            thumbnails.optJSONObject(thumbnails.length() - 1)?.optString("url")
        } else {
            "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        }

        val fakeId = -Math.abs(("yt_$videoId").hashCode().toLong()).coerceAtLeast(1L)
        val finalTitle = title.ifBlank { "YouTube 单曲 $videoId" }
        val finalArtist = artist.ifBlank { "YouTube 音乐人" }
        val finalAlbum = if (album.isNotBlank()) "$album · [YTMusic]" else "YouTube 单曲 · [YTMusic]"

        return Song(
            id = fakeId,
            title = finalTitle,
            artist = finalArtist,
            album = finalAlbum,
            durationMs = if (durationMs > 0L) durationMs else 210_000L,
            uri = Uri.parse("https://music.youtube.com/watch?v=$videoId"),
            albumArtUri = Uri.parse(coverUrl),
            sourcePath = "online://ytmusic/$videoId",
        )
    }

    private fun parseVideoRenderer(videoItem: JSONObject): Song? {
        val videoId = videoItem.optString("videoId").takeIf { it.isNotBlank() } ?: return null
        val title = videoItem.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
            ?: videoItem.optJSONObject("title")?.optString("simpleText").orEmpty()
        val artist = videoItem.optJSONObject("ownerText")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
            ?: videoItem.optJSONObject("shortBylineText")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text").orEmpty()
        val lengthText = videoItem.optJSONObject("lengthText")?.optString("simpleText").orEmpty()
        val durationMs = parseDurationMs(lengthText)

        val thumbObj = videoItem.optJSONObject("thumbnail")
        val thumbnails = thumbObj?.optJSONArray("thumbnails")
        val coverUrl = if (thumbnails != null && thumbnails.length() > 0) {
            thumbnails.optJSONObject(thumbnails.length() - 1)?.optString("url")
        } else {
            "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        }

        val fakeId = -Math.abs(("yt_$videoId").hashCode().toLong()).coerceAtLeast(1L)
        val finalTitle = title.trim().ifBlank { "YouTube 视频 $videoId" }
        val finalArtist = artist.trim().ifBlank { "YouTube 创作者" }

        return Song(
            id = fakeId,
            title = finalTitle,
            artist = finalArtist,
            album = "YouTube 单曲 · [YTMusic]",
            durationMs = if (durationMs > 0L) durationMs else 210_000L,
            uri = Uri.parse("https://music.youtube.com/watch?v=$videoId"),
            albumArtUri = Uri.parse(coverUrl),
            sourcePath = "online://ytmusic/$videoId",
        )
    }

    private fun parseDurationMs(text: String): Long {
        if (text.isBlank()) return 0L
        val parts = text.split(":").mapNotNull { it.trim().toLongOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60 + parts[1]) * 1000L
            3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]) * 1000L
            else -> 0L
        }
    }

    /**
     * YouTube SignatureDecipher 算法解析器
     */
    internal class SignatureDecipher(
        private val operations: List<Operation>,
    ) {
        fun decode(value: String): String {
            val chars = value.toMutableList()
            operations.forEach { operation ->
                when (operation) {
                    Operation.Reverse -> chars.reverse()
                    is Operation.Splice -> repeat(operation.count.coerceAtMost(chars.size)) { chars.removeAt(0) }
                    is Operation.Swap -> if (chars.isNotEmpty()) {
                        val index = operation.index % chars.size
                        val first = chars[0]
                        chars[0] = chars[index]
                        chars[index] = first
                    }
                }
            }
            return chars.joinToString("")
        }

        companion object {
            fun parse(javascript: String): SignatureDecipher? {
                val function = Regex(
                    "(?s)(?:function(?:\\s+[\\w$]+)?\\s*\\(a\\)|[\\w$]+\\s*=\\s*function\\s*\\(a\\))\\s*\\{\\s*a\\s*=\\s*a\\.split\\([\"']{2}\\);?(.*?);?\\s*return\\s+a\\.join\\([\"']{2}\\);?\\s*\\}",
                ).find(javascript)?.groupValues?.getOrNull(1) ?: return null

                val helperOperations = Regex(
                    "(?s)([\\w$]+)\\s*:\\s*function\\s*\\(a(?:,\\s*b)?\\)\\s*\\{([^{}]*)}",
                ).findAll(javascript).associate { match ->
                    val body = match.groupValues[2]
                    val operation = when {
                        ".reverse()" in body -> Operation.Reverse
                        ".splice(0,b)" in body || ".splice(0, b)" in body -> Operation.Splice(0)
                        "b%a.length" in body || "b % a.length" in body -> Operation.Swap(0)
                        else -> null
                    }
                    match.groupValues[1] to operation
                }

                val operations = buildList {
                    Regex("a\\.reverse\\(\\)").findAll(function).forEach { add(Operation.Reverse) }
                    Regex("a\\.splice\\(0,\\s*(\\d+)\\)").findAll(function).forEach { add(Operation.Splice(it.groupValues[1].toInt())) }
                    Regex("([\\w$]+)\\.([\\w$]+)\\(a(?:,\\s*(\\d+))?\\)").findAll(function).forEach { match ->
                        when (helperOperations[match.groupValues[2]]) {
                            Operation.Reverse -> add(Operation.Reverse)
                            is Operation.Splice -> add(Operation.Splice(match.groupValues[3].toIntOrNull() ?: 0))
                            is Operation.Swap -> add(Operation.Swap(match.groupValues[3].toIntOrNull() ?: 0))
                            null -> Unit
                        }
                    }
                }
                return operations.takeIf { it.isNotEmpty() }?.let(::SignatureDecipher)
            }
        }

        sealed interface Operation {
            data object Reverse : Operation
            data class Splice(val count: Int) : Operation
            data class Swap(val index: Int) : Operation
        }
    }
}
