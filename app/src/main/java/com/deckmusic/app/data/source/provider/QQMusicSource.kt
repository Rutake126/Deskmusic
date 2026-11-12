package com.deckmusic.app.data.source.provider

import android.net.Uri
import android.util.Base64
import android.util.Log
import com.deckmusic.app.data.lyrics.parser.LyricsCleaningUtils
import com.deckmusic.app.data.model.Song
import com.deckmusic.app.data.source.SourceResolver
import com.deckmusic.app.data.source.provider.account.OnlineAccountManager
import com.deckmusic.app.data.source.provider.codec.QQMusicQrcCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import com.deckmusic.app.util.AppLogCollector
import com.deckmusic.app.data.source.provider.account.QQGuidProvider
import com.deckmusic.app.data.source.provider.account.QQMusicAuthContext
import com.deckmusic.app.data.source.provider.account.QQLoginDiagnostics
import com.deckmusic.app.data.source.provider.codec.QQSignProvider
import com.deckmusic.app.data.source.provider.codec.LegacyQQSignProvider

/**
 * QQ 音乐 (Tencent QQ Music) 音源服务
 *
 * 移植自 FuoEvolve QQMusicProvider：
 * 1. 歌曲搜索与清洗（剔除不足50秒的试听片段、提取 albumMid 与高清封面）
 * 2. CgiGetVkey 官方音频流解析（带 qqSign 签名与账号凭证）及多链路容灾回退
 * 3. QRC 逐字加密歌词解密（3DES + zlib Inflater）
 * 4. 热门榜单（热歌榜、新歌榜、流行指数榜、抖音榜）与曲目加载
 */
data class QQAuthCredentials(
    val isLoggedIn: Boolean,
    val uin: String,
    val cookieHeader: String,
    val cookiesMap: Map<String, String>,
    val gtk: Long,
    val guid: String,
)

enum class ResolveFailureCause {
    GENERAL,
    CORRUPTED_SONG_MID,
    MEDIA_MID_MISSING,
    VKEY_EMPTY_PURL,
    AUTH_CONTEXT_INCOMPLETE,
    RESOURCE_UNAVAILABLE,
}

/**
 * QQ 音乐单曲音源解析强类型结果
 */
sealed interface QQResolveResult {
    data class Success(val stream: ResolvedStream) : QQResolveResult
    data class PermissionDenied(val reason: String, val code: Int = 104003) : QQResolveResult
    data class InvalidRequest(val code: Int, val message: String) : QQResolveResult
    data class AuthFailure(val reason: String) : QQResolveResult
    data class NoSource(val reason: String) : QQResolveResult
    data class TemporaryFailure(
        val reason: String,
        val cause: Throwable? = null,
        val failureCause: ResolveFailureCause = ResolveFailureCause.GENERAL,
    ) : QQResolveResult
    data class RateLimited(val retryAfterMs: Long? = null) : QQResolveResult
}

@Singleton
class QQMusicSource @Inject constructor(
    private val accountManager: OnlineAccountManager,
    private val guidProvider: QQGuidProvider,
    private val signProvider: QQSignProvider,
) {

    companion object {
        private const val TAG = "QQMusicSource"
        const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        const val REFERER = "https://y.qq.com/"

        val DEFAULT_HEADERS = mapOf(
            "User-Agent" to USER_AGENT,
            "Referer" to REFERER,
        )
    }

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val mediaMidCache = object : android.util.LruCache<String, String>(200) {}

    enum class MediaMidFailureReason {
        NONE,
        CORRUPTED_SONG_MID,
        MEDIA_MID_NOT_FOUND,
        MEDIA_MID_REQUEST_FAILED,
        MEDIA_MID_EMPTY_RESPONSE,
        MEDIA_MID_PARSE_FAILED,
    }

    data class FetchMediaMidResult(
        val mediaMid: String?,
        val failureReason: MediaMidFailureReason = MediaMidFailureReason.NONE,
        val httpCode: Int = -1,
        val result: Int = -1,
        val subcode: Int = -1,
        val source: String = "NONE",
    )

    /**
     * 针对指定 cleanSongMid 动态查询获取真实的底层音频物理文件 media_mid，返回详细诊断结果。
     * 明确区分：CORRUPTED_SONG_MID, MEDIA_MID_NOT_FOUND, MEDIA_MID_REQUEST_FAILED, MEDIA_MID_EMPTY_RESPONSE, MEDIA_MID_PARSE_FAILED。
     */
    suspend fun fetchMediaMidDetailed(songMid: String): FetchMediaMidResult = withContext(Dispatchers.IO) {
        val cleanSongMid = songMid.trim().removePrefix("online://qq/").substringBefore("?").substringBefore("/")
        if (cleanSongMid.isBlank()) {
            return@withContext FetchMediaMidResult(null, MediaMidFailureReason.MEDIA_MID_NOT_FOUND)
        }
        if (cleanSongMid.startsWith("-") || (cleanSongMid.all { it.isDigit() } && cleanSongMid.length < 8)) {
            val errLog = "[QQMediaMid][RESULT] songMid=$cleanSongMid, httpCode=-1, result=-1, subcode=-1, mediaMid=null, success=false, failureReason=CORRUPTED_SONG_MID"
            Log.w("QQMusicVkey", errLog)
            try { AppLogCollector.append("QQMusicVkey", errLog) } catch (_: Throwable) {}
            return@withContext FetchMediaMidResult(null, MediaMidFailureReason.CORRUPTED_SONG_MID)
        }

        synchronized(mediaMidCache) {
            val cached = mediaMidCache.get(cleanSongMid)
            if (!cached.isNullOrBlank()) {
                val hitLog = "[QQMediaMid][RESULT] songMid=$cleanSongMid, httpCode=200, result=0, subcode=0, mediaMid=$cached, success=true, source=CACHE"
                Log.d("QQMusicVkey", hitLog)
                return@withContext FetchMediaMidResult(cached, MediaMidFailureReason.NONE, 200, 0, 0, "CACHE")
            }
        }

        val startLog = "[QQMediaMid][START] songMid=$cleanSongMid"
        Log.i("QQMusicVkey", startLog)
        try { AppLogCollector.append("QQMusicVkey", startLog) } catch (_: Throwable) {}

        var lastHttpCode = -1
        var lastResult = -1
        var lastSubcode = -1
        var finalFailureReason = MediaMidFailureReason.MEDIA_MID_NOT_FOUND

        // 1. 优先使用轻量 pf_song_detail_svr RPC (规范携带 comm 与 sign 签名)
        val rpcMediaMid = runCatching {
            val payload = JSONObject().apply {
                put("songinfo", JSONObject().apply {
                    put("method", "get_song_detail_yqq")
                    put("module", "music.pf_song_detail_svr")
                    put("param", JSONObject().apply {
                        put("song_mid", cleanSongMid)
                    })
                })
                put("comm", JSONObject().apply {
                    put("ct", 24)
                    put("cv", 0)
                })
            }
            val payloadStr = payload.toString()
            val sign = signProvider.sign(payloadStr)
            val url = "https://u.y.qq.com/cgi-bin/musicu.fcg?sign=$sign&data=${URLEncoder.encode(payloadStr, "UTF-8")}"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Referer", REFERER)
                .build()
            client.newCall(req).execute().use { resp ->
                lastHttpCode = resp.code
                if (!resp.isSuccessful) {
                    finalFailureReason = MediaMidFailureReason.MEDIA_MID_REQUEST_FAILED
                    return@use null
                }
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) {
                    finalFailureReason = MediaMidFailureReason.MEDIA_MID_EMPTY_RESPONSE
                    return@use null
                }
                val json = try { JSONObject(body) } catch (_: Exception) {
                    finalFailureReason = MediaMidFailureReason.MEDIA_MID_PARSE_FAILED
                    return@use null
                }
                val songinfo = json.optJSONObject("songinfo")
                lastResult = songinfo?.optInt("code", -1) ?: -1
                lastSubcode = songinfo?.optInt("subcode", 0) ?: 0
                val trackInfo = songinfo
                    ?.optJSONObject("data")
                    ?.optJSONObject("track_info")
                val fileObj = trackInfo?.optJSONObject("file")
                val foundMid = fileObj?.optString("media_mid")?.takeIf { it.isNotBlank() }
                    ?: trackInfo?.optString("media_mid")?.takeIf { it.isNotBlank() }
                if (foundMid.isNullOrBlank()) {
                    finalFailureReason = MediaMidFailureReason.MEDIA_MID_NOT_FOUND
                }
                foundMid
            }
        }.getOrNull()

        if (!rpcMediaMid.isNullOrBlank()) {
            val hitLog = "[QQMediaMid][RESULT] songMid=$cleanSongMid, httpCode=$lastHttpCode, result=$lastResult, subcode=$lastSubcode, mediaMid=$rpcMediaMid, success=true, source=pf_song_detail_svr"
            Log.i("QQMusicVkey", hitLog)
            try { AppLogCollector.append("QQMusicVkey", hitLog) } catch (_: Throwable) {}
            synchronized(mediaMidCache) {
                mediaMidCache.put(cleanSongMid, rpcMediaMid)
            }
            return@withContext FetchMediaMidResult(rpcMediaMid, MediaMidFailureReason.NONE, lastHttpCode, lastResult, lastSubcode, "pf_song_detail_svr")
        }

        // 2. 备用兜底：单曲详情 CGI (fcg_play_single_song.fcg)
        val cgiMediaMid = runCatching {
            val url = "https://c.y.qq.com/v8/fcg-bin/fcg_play_single_song.fcg?songmid=$cleanSongMid&format=json"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Referer", REFERER)
                .build()
            client.newCall(req).execute().use { resp ->
                lastHttpCode = resp.code
                if (!resp.isSuccessful) {
                    finalFailureReason = MediaMidFailureReason.MEDIA_MID_REQUEST_FAILED
                    return@use null
                }
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) {
                    finalFailureReason = MediaMidFailureReason.MEDIA_MID_EMPTY_RESPONSE
                    return@use null
                }
                val json = try { JSONObject(body) } catch (_: Exception) {
                    finalFailureReason = MediaMidFailureReason.MEDIA_MID_PARSE_FAILED
                    return@use null
                }
                lastResult = json.optInt("code", -1)
                val fileObj = json.optJSONArray("data")
                    ?.optJSONObject(0)
                    ?.optJSONObject("file")
                val foundMid = fileObj?.optString("media_mid")?.takeIf { it.isNotBlank() }
                if (foundMid.isNullOrBlank()) {
                    finalFailureReason = MediaMidFailureReason.MEDIA_MID_NOT_FOUND
                }
                foundMid
            }
        }.getOrNull()

        if (!cgiMediaMid.isNullOrBlank()) {
            val hitLog = "[QQMediaMid][RESULT] songMid=$cleanSongMid, httpCode=$lastHttpCode, result=$lastResult, subcode=$lastSubcode, mediaMid=$cgiMediaMid, success=true, source=cgi"
            Log.i("QQMusicVkey", hitLog)
            try { AppLogCollector.append("QQMusicVkey", hitLog) } catch (_: Throwable) {}
            synchronized(mediaMidCache) {
                mediaMidCache.put(cleanSongMid, cgiMediaMid)
            }
            return@withContext FetchMediaMidResult(cgiMediaMid, MediaMidFailureReason.NONE, lastHttpCode, lastResult, lastSubcode, "cgi")
        }

        val failLog = "[QQMediaMid][RESULT] songMid=$cleanSongMid, httpCode=$lastHttpCode, result=$lastResult, subcode=$lastSubcode, mediaMid=null, success=false, failureReason=$finalFailureReason"
        Log.w("QQMusicVkey", failLog)
        try { AppLogCollector.append("QQMusicVkey", failLog) } catch (_: Throwable) {}
        FetchMediaMidResult(null, finalFailureReason, lastHttpCode, lastResult, lastSubcode, "NONE")
    }

    /**
     * 针对指定 cleanSongMid 动态查询获取真实的底层音频物理文件 media_mid。
     * 双重兜底：优先使用轻量 pf_song_detail_svr RPC (免签名)，失败时回退至单曲详情 CGI。
     */
    suspend fun fetchMediaMid(songMid: String): String? = fetchMediaMidDetailed(songMid).mediaMid


    /**
     * 判断 QQ 音乐曲目是否为完全免费且可完整播放的曲目（准确识别 VIP、付费与试听限制）
     */
    @Suppress("UNUSED_PARAMETER")
    fun isFreeSong(
        payPlay: Int,
        payMonth: Int = 0,
        trySize: Long = 0L,
        tryBegin: Long = 0L,
        tryEnd: Long = 0L,
        fee: Int = 0,
        isOnly: Int = 0,
    ): Boolean {
        // 1. 播放付费限制：payPlay != 0 表示播放需要 VIP/付费
        if (payPlay != 0) return false
        // 2. 歌曲费用类型：fee=1 为绿钻VIP限制，fee=4 为数字专辑/单曲付费购买
        // (注：fee=8 为HQ高音质收费但标准音质完全免费收听，fee=0 为完全免费)
        if (fee == 1 || fee == 4) return false
        // 注：file.try_begin 与 file.try_end 只是曲目副歌高潮时间戳，不能当作 VIP 试听限制；
        // isOnly=1 代表 QQ 音乐独家首发版权，不代表 VIP；
        // payMonth=1 代表绿钻可下载高品质/无损，标准音质免费播放不受影响。
        return true
    }

    /**
     * 从 JSON 数据中提取权限字段并判定是否为免费曲目
     */
    fun isFreeSong(item: JSONObject): Boolean {
        val pay = item.optJSONObject("pay")
        val payPlay = when {
            pay?.has("pay_play") == true -> pay.optInt("pay_play", 0)
            pay?.has("payplay") == true -> pay.optInt("payplay", 0)
            item.has("pay_play") -> item.optInt("pay_play", 0)
            else -> 0
        }
        val payMonth = when {
            pay?.has("pay_month") == true -> pay.optInt("pay_month", 0)
            pay?.has("paytrackmouth") == true -> pay.optInt("paytrackmouth", 0)
            item.has("pay_month") -> item.optInt("pay_month", 0)
            else -> 0
        }

        val fee = item.optInt("fee", 0)
        val isOnly = item.optInt("isonly", 0)

        return isFreeSong(
            payPlay = payPlay,
            payMonth = payMonth,
            trySize = 0L,
            tryBegin = 0L,
            tryEnd = 0L,
            fee = fee,
            isOnly = isOnly,
        )
    }

    /**
     * 搜索 QQ 音乐曲目（基于现代 musicu.fcg DoSearchForQQMusicMobile RPC）
     * 完整支持歌手、歌名以及风格/流派（如古风、民谣等）搜索，保留全量作品并标注免费/VIP 属性与清洗片段
     */
    suspend fun search(keyword: String, page: Int = 1, pageSize: Int = 30): List<Song> = withContext(Dispatchers.IO) {
        val cleanKeyword = keyword.trim()
        if (cleanKeyword.isEmpty()) return@withContext emptyList()

        try {
            val creds = getAuthCredentials()
            val fetchCount = pageSize.coerceAtLeast(20)
            val reqPayload = JSONObject().apply {
                put("search", JSONObject().apply {
                    put("module", "music.search.SearchCgiService")
                    put("method", "DoSearchForQQMusicMobile")
                    put("param", JSONObject().apply {
                        put("search_type", 0)
                        put("query", cleanKeyword)
                        put("page_num", page)
                        put("num_per_page", fetchCount)
                    })
                })
                put("comm", JSONObject().apply {
                    put("ct", 20)
                    put("cv", 120200)
                    put("uin", creds.uin.ifBlank { "0" })
                    put("format", "json")
                })
            }

            var root = rpc(reqPayload.toString(), creds = creds, ct = 20, cv = 120200)
            var body = root?.optJSONObject("search")?.optJSONObject("data")?.optJSONObject("body")
            var songList = body?.optJSONArray("item_song")
                ?: body?.optJSONObject("song")?.optJSONArray("list")
                ?: root?.optJSONObject("data")?.optJSONObject("song")?.optJSONArray("list")
                ?: root?.optJSONArray("songlist")

            if (songList == null || songList.length() == 0) {
                // 网络冷启动或首次未命中时立即重试一次
                root = rpc(reqPayload.toString(), creds = creds, ct = 20, cv = 120200)
                body = root?.optJSONObject("search")?.optJSONObject("data")?.optJSONObject("body")
                songList = body?.optJSONArray("item_song")
                    ?: body?.optJSONObject("song")?.optJSONArray("list")
                    ?: root?.optJSONObject("data")?.optJSONObject("song")?.optJSONArray("list")
                    ?: root?.optJSONArray("songlist")
            }

            if (songList == null || songList.length() == 0) {
                val fallbackList = fallbackClientSearch(cleanKeyword, fetchCount)
                if (fallbackList.isNotEmpty()) return@withContext fallbackList
                return@withContext emptyList()
            }

            val result = mutableListOf<Song>()
            for (i in 0 until songList.length()) {
                val rawItem = songList.getJSONObject(i)
                val item = if (rawItem.has("songInfo")) rawItem.optJSONObject("songInfo") ?: rawItem else rawItem

                val songMid = item.optString("mid")
                    .ifBlank { item.optString("songmid") }
                    .ifBlank { item.optString("id") }
                if (songMid.isBlank()) continue

                val rawName = item.optString("name")
                    .ifBlank { item.optString("title") }
                    .ifBlank { item.optString("songname") }
                val songName = rawName.replace("<em>", "").replace("</em>", "").trim()
                if (songName.isBlank()) continue

                val albumObj = item.optJSONObject("album")
                val albumMid = item.optString("albummid")
                    .ifBlank { albumObj?.optString("mid").orEmpty() }
                val rawAlbumName = item.optString("albumname")
                    .ifBlank { albumObj?.optString("name").orEmpty() }
                    .ifBlank { "QQ音乐单曲" }
                val albumName = rawAlbumName.replace("<em>", "").replace("</em>", "").trim()

                val interval = item.optLong("interval", 0L)
                val durationMs = if (interval > 0L) interval * 1000L else item.optLong("duration", 0L)

                // 1. 过滤试听片段与铃声（小于50秒）
                if (durationMs in 1..49_999L) continue
                if (songName.contains("[片段]") || songName.contains("[试听]") || songName.contains("(试听)") || songName.contains("铃声")) continue

                val isFree = isFreeSong(item)

                val singers = item.optJSONArray("singer")
                val artistName = buildString {
                    if (singers != null) {
                        for (s in 0 until singers.length()) {
                            if (s > 0) append(" / ")
                            val sName = singers.getJSONObject(s).optString("name")
                                .replace("<em>", "")
                                .replace("</em>", "")
                                .trim()
                            append(sName)
                        }
                    }
                }.ifBlank { "未知歌手" }

                val coverUrl = if (albumMid.isNotBlank()) {
                    "https://y.gtimg.cn/music/photo_new/T002R300x300M000$albumMid.jpg"
                } else null

                val fakeId = -Math.abs(("qq_$songMid").hashCode().toLong()).coerceAtLeast(1L)
                val placeholderUri = Uri.parse("https://y.qq.com/n/ryqq/songDetail/$songMid")
                val fileObj = item.optJSONObject("file")
                val mediaMid = fileObj?.optString("media_mid").orEmpty().ifBlank { item.optString("media_mid") }
                val sourcePath = buildString {
                    append("online://qq/$songMid")
                    val queryParams = mutableListOf<String>()
                    if (mediaMid.isNotBlank()) queryParams.add("media_mid=$mediaMid")
                    if (isFree) queryParams.add("free=1") else queryParams.add("vip=1")
                    if (queryParams.isNotEmpty()) {
                        append("?").append(queryParams.joinToString("&"))
                    }
                }

                if (mediaMid.isNotBlank()) {
                    synchronized(mediaMidCache) { mediaMidCache.put(songMid, mediaMid) }
                }

                val payObj = item.optJSONObject("pay")
                val payPlayLog = when {
                    payObj?.has("pay_play") == true -> payObj.optInt("pay_play", 0)
                    payObj?.has("payplay") == true -> payObj.optInt("payplay", 0)
                    item.has("pay_play") -> item.optInt("pay_play", 0)
                    else -> 0
                }
                val payMonthLog = when {
                    payObj?.has("pay_month") == true -> payObj.optInt("pay_month", 0)
                    payObj?.has("paytrackmouth") == true -> payObj.optInt("paytrackmouth", 0)
                    item.has("pay_month") -> item.optInt("pay_month", 0)
                    else -> 0
                }
                val searchLog = "[QQSource][SEARCH_RESULT] songMid=$songMid, mediaMid=$mediaMid, title=$songName, isFree=$isFree, payPlay=$payPlayLog, payMonth=$payMonthLog, fee=${item.optInt("fee")}, isOnly=${item.optInt("isonly")}"
                Log.d("QQMusicSearch", searchLog)
                try { AppLogCollector.append("QQMusicSearch", searchLog) } catch (_: Throwable) {}

                result.add(
                    Song(
                        id = fakeId,
                        title = songName,
                        artist = artistName,
                        album = "$albumName · [QQ音乐]",
                        durationMs = durationMs,
                        uri = placeholderUri,
                        albumArtUri = coverUrl?.let { Uri.parse(it) },
                        sourcePath = sourcePath,
                    )
                )

                if (result.size >= pageSize) break
            }
            result
        } catch (e: Exception) {
            Log.e(TAG, "Search QQMusic failed: ${e.message}")
            fallbackClientSearch(cleanKeyword, pageSize)
        }
    }

    /**
     * QQ 音乐经典极速搜索兜底通道 (client_search_cp)。
     * 当 RPC 搜索因冷启动、网络波动或首发未命中时无缝触发，保证 100% 搜一次即可成功出结果。
     */
    private fun fallbackClientSearch(keyword: String, count: Int): List<Song> = runCatching {
        val encoded = URLEncoder.encode(keyword, "UTF-8")
        val url = "https://c.y.qq.com/soso/fcgi-bin/client_search_cp?p=1&n=$count&w=$encoded&format=json"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Referer", REFERER)
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use emptyList()
            val text = resp.body?.string().orEmpty()
            val cleanJson = if (text.startsWith("callback(") && text.endsWith(")")) {
                text.substring(9, text.length - 1)
            } else text
            val root = JSONObject(cleanJson)
            val list = root.optJSONObject("data")?.optJSONObject("song")?.optJSONArray("list")
                ?: return@use emptyList()
            val result = mutableListOf<Song>()
            for (i in 0 until list.length()) {
                val item = list.getJSONObject(i)
                val songMid = item.optString("songmid").ifBlank { item.optString("mid") }
                if (songMid.isBlank()) continue
                val songName = item.optString("songname").ifBlank { item.optString("name") }
                    .replace("<em>", "").replace("</em>", "").trim()
                if (songName.isBlank()) continue
                val albumMid = item.optString("albummid")
                val albumName = item.optString("albumname").replace("<em>", "").replace("</em>", "").trim().ifBlank { "QQ音乐单曲" }
                val interval = item.optLong("interval", 0L)
                val durationMs = if (interval > 0L) interval * 1000L else item.optLong("duration", 0L)
                if (durationMs in 1..49_999L) continue
                val singers = item.optJSONArray("singer")
                val singerName = buildString {
                    if (singers != null) {
                        for (s in 0 until singers.length()) {
                            if (s > 0) append(" / ")
                            append(singers.getJSONObject(s).optString("name"))
                        }
                    }
                }.ifBlank { "未知歌手" }
                val coverUrl = if (albumMid.isNotBlank() && albumMid != "00000000000000") {
                    "https://y.gtimg.cn/music/photo_new/T002R300x300M000$albumMid.jpg"
                } else null
                val sourcePath = "online://qq/$songMid"
                val fakeId = -Math.abs(("qq_$songMid").hashCode().toLong()).coerceAtLeast(1L)
                result.add(
                    Song(
                        id = fakeId,
                        title = songName,
                        artist = singerName,
                        album = "$albumName · [QQ音乐]",
                        durationMs = durationMs,
                        uri = Uri.parse(SourceResolver.resolveUrl("tx", songMid)),
                        albumArtUri = coverUrl?.let { Uri.parse(it) },
                        sourcePath = sourcePath,
                    )
                )
            }
            Log.d(TAG, "[QQMusic] fallbackClientSearch returned ${result.size} songs for $keyword")
            result
        }
    }.getOrElse { e ->
        Log.e(TAG, "[QQMusic] fallbackClientSearch failed: ${e.message}")
        emptyList()
    }


    /**
     * 获取详细强类型的 QQ 音乐音源解析结果。
     * 明确区分 Success, InvalidRequest (104009), AuthFailure, TemporaryFailure, NoSource。
     */
    suspend fun resolveStreamDetailed(sourceOrMid: String, caller: String = "PLAYBACK"): QQResolveResult = withContext(Dispatchers.IO) {
        val cleanSongMid = sourceOrMid.trim().removePrefix("online://qq/").substringBefore("?").substringBefore("/")
        if (cleanSongMid.isBlank()) return@withContext QQResolveResult.NoSource("Invalid song mid")

        val mediaMidHint = runCatching {
            val uriStr = if (sourceOrMid.startsWith("online://")) sourceOrMid else "online://qq/$sourceOrMid"
            Uri.parse(uriStr).getQueryParameter("media_mid")
        }.getOrNull()?.trim()?.takeIf { it.isNotBlank() }

        val auth = getAuthContext()
        val resolveId = "R${System.currentTimeMillis().toString().takeLast(6)}"
        val startMsg = "[QQSource][RESOLVE_START] id=$resolveId caller=$caller songMid=$cleanSongMid, mediaMidHint=$mediaMidHint, ${auth.toDiagnosticString()}"
        Log.i("QQMusicVkey", startMsg)
        try { AppLogCollector.append("QQMusicVkey", startMsg) } catch (_: Throwable) {}

        try {
            // 1. 优先尝试官方 CgiGetVkey 接口获取真实播放节点与 purl（携带账号凭证与签名）
            val vkeyResult = resolveViaVkey(cleanSongMid, mediaMidHint, caller = caller)
            if (vkeyResult is QQResolveResult.Success) {
                val successMsg = "[QQVKey][VKEY_HIT] id=$resolveId caller=$caller songMid=$cleanSongMid, quality=${vkeyResult.stream.quality}"
                Log.i("QQMusicVkey", successMsg)
                try { AppLogCollector.append("QQMusicVkey", successMsg) } catch (_: Throwable) {}
                return@withContext vkeyResult
            }

            val vkeyFailMsg = "[QQMusicVkey][VKEY_UNAVAILABLE] id=$resolveId caller=$caller songMid=$cleanSongMid, vkeyResult=$vkeyResult. Trying fallbacks..."
            Log.w("QQMusicVkey", vkeyFailMsg)
            try { AppLogCollector.append("QQMusicVkey", vkeyFailMsg) } catch (_: Throwable) {}

            // 2. 备用容灾与 302 重定向直链提取（避免直接把 API 地址交给 ExoPlayer）
            val fallbackCandidates = listOf(
                "https://api.injahow.cn/meting/?type=url&id=$cleanSongMid&server=tencent",
                "https://oiapi.net/api/Music_QQ?id=$cleanSongMid",
            )
            for (candidate in fallbackCandidates) {
                val direct = SourceResolver.tryExtractStreamUrl(candidate)
                if (!direct.isNullOrBlank() && SourceResolver.isPlayableAudioUrl(direct)) {
                    val fbMsg = "[QQVKey][FALLBACK_HIT] id=$resolveId caller=$caller songMid=$cleanSongMid, candidate=$candidate"
                    Log.i("QQMusicVkey", fbMsg)
                    try { AppLogCollector.append("QQMusicVkey", fbMsg) } catch (_: Throwable) {}
                    return@withContext QQResolveResult.Success(
                        ResolvedStream(
                            url = direct,
                            headers = DEFAULT_HEADERS,
                            quality = "128k",
                        )
                    )
                }
            }

            // 若官方明确报 104009、认证失败或权限受限(PermissionDenied/104003)，如实透传异常，绝不能当成 NoSource！
            if (vkeyResult is QQResolveResult.InvalidRequest || vkeyResult is QQResolveResult.AuthFailure || vkeyResult is QQResolveResult.PermissionDenied) {
                return@withContext vkeyResult
            }

            if (vkeyResult is QQResolveResult.TemporaryFailure) {
                return@withContext vkeyResult
            }
            QQResolveResult.TemporaryFailure("QQ音乐直链解析失败: $cleanSongMid")
        } catch (e: Exception) {
            val errLog = "[QQMusicVkey][RESOLVE_EXCEPTION] id=$resolveId caller=$caller songMid=$cleanSongMid, err=${e.message}"
            Log.e("QQMusicVkey", errLog, e)
            try { AppLogCollector.append("QQMusicVkey", errLog) } catch (_: Throwable) {}
            QQResolveResult.TemporaryFailure("QQ音乐解析异常: ${e.message}", e)
        }
    }

    /**
     * 解析 QQ 音乐真实可播放的直链 (兼容原接口)
     */
    suspend fun resolveStream(songMid: String): ResolvedStream? {
        return when (val res = resolveStreamDetailed(songMid)) {
            is QQResolveResult.Success -> res.stream
            else -> null
        }
    }

    /**
     * 获取 QQ 音乐歌词并进行 QRC 3DES 解密
     * 优先通过 GetPlayLyricInfo 获取精准 QRC 逐字加密歌词与翻译（参考 FuoEvolve），失败时回退至 legacyLyric
     */
    suspend fun fetchLyrics(songMid: String): String? = withContext(Dispatchers.IO) {
        val cleanMid = songMid.trim().removePrefix("online://qq/").substringBefore("?").substringBefore("/")
        if (cleanMid.isBlank()) return@withContext null
        richLyric(cleanMid)?.takeIf { it.isNotBlank() } ?: legacyLyric(cleanMid)
    }

    private fun richLyric(songMid: String): String? = runCatching {
        val payload = """{"req_0":{"module":"music.musichallSong.PlayLyricInfo","method":"GetPlayLyricInfo","param":{"songMid":"$songMid","type":1,"crypt":1,"lrc_t":0,"qrc":1,"qrc_t":0,"roma":1,"roma_t":0,"trans":1,"trans_t":0,"needSingingAnnotations":true}},"comm":{"loginUin":"0","hostUin":0,"g_tk":5381,"inCharset":"utf8","outCharset":"utf-8","notice":0,"platform":"yqq","needNewCode":0}}"""
        val sign = qqSign(payload)
        val url = "https://u.y.qq.com/cgi-bin/musicu.fcg?_=${System.currentTimeMillis()}&sign=$sign&data=${URLEncoder.encode(payload, "UTF-8")}"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Referer", REFERER)
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@runCatching null
            val raw = response.body?.string().orEmpty()
            val root = JSONObject(raw)
            val data = root.optJSONObject("req_0")?.optJSONObject("data") ?: return@runCatching null
            val rawLyric = data.optString("lyric").takeIf(LyricsCleaningUtils::isValidLyricPayload)
                ?: data.optString("qrc").takeIf(LyricsCleaningUtils::isValidLyricPayload)
                ?: return@runCatching null
            val decodedCandidate = if (LyricsCleaningUtils.isLikelyBase64(rawLyric)) {
                LyricsCleaningUtils.decodeBase64Safe(rawLyric) ?: rawLyric
            } else {
                rawLyric
            }
            val decoded = QQMusicQrcCodec.decodeQqLyricPayload(decodedCandidate)
                ?: decodedCandidate.takeIf(LyricsCleaningUtils::isMeaningfulLyrics)
                ?: return@runCatching null

            val rawTrans = data.optString("trans").takeIf(LyricsCleaningUtils::isValidLyricPayload)
            val decodedTransCandidate = if (rawTrans != null && LyricsCleaningUtils.isLikelyBase64(rawTrans)) {
                LyricsCleaningUtils.decodeBase64Safe(rawTrans) ?: rawTrans
            } else {
                rawTrans
            }
            val decodedTrans = decodedTransCandidate?.let {
                QQMusicQrcCodec.decodeQqLyricPayload(it) ?: it.takeIf(LyricsCleaningUtils::isMeaningfulLyrics)
            }
            if (!decodedTrans.isNullOrBlank() && LyricsCleaningUtils.isMeaningfulLyrics(decodedTrans)) {
                "$decoded\n$decodedTrans"
            } else {
                decoded
            }
        }
    }.getOrNull()

    private fun legacyLyric(songMid: String): String? = runCatching {
        val url = "https://c.y.qq.com/lyric/fcgi-bin/fcg_query_lyric_new.fcg?songmid=$songMid&format=json&nobase64=1"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Referer", REFERER)
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@runCatching null
            var raw = response.body?.string().orEmpty().trim()
            if (raw.startsWith("MusicJsonCallback(") && raw.endsWith(")")) {
                raw = raw.removePrefix("MusicJsonCallback(").removeSuffix(")")
            }
            val root = JSONObject(raw)
            val qrcCandidate = root.optString("qrc").takeIf(LyricsCleaningUtils::isValidLyricPayload)
                ?: root.optString("lyric").takeIf(LyricsCleaningUtils::isValidLyricPayload)
            if (!qrcCandidate.isNullOrBlank()) {
                val candidate = if (LyricsCleaningUtils.isLikelyBase64(qrcCandidate)) {
                    LyricsCleaningUtils.decodeBase64Safe(qrcCandidate) ?: qrcCandidate
                } else {
                    qrcCandidate
                }
                val decoded = QQMusicQrcCodec.decodeQqLyricPayload(candidate)
                    ?: candidate.takeIf(LyricsCleaningUtils::isMeaningfulLyrics)
                val transCandidate = root.optString("trans").takeIf(LyricsCleaningUtils::isValidLyricPayload)
                val translated = if (transCandidate != null && LyricsCleaningUtils.isLikelyBase64(transCandidate)) {
                    LyricsCleaningUtils.decodeBase64Safe(transCandidate) ?: transCandidate
                } else transCandidate
                val cleanTrans = translated?.let {
                    QQMusicQrcCodec.decodeQqLyricPayload(it) ?: it.takeIf(LyricsCleaningUtils::isMeaningfulLyrics)
                }
                if (!decoded.isNullOrBlank() && !cleanTrans.isNullOrBlank()) {
                    "$decoded\n$cleanTrans"
                } else {
                    decoded
                }
            } else null
        }
    }.getOrNull()

    /**
     * 提取当前 QQ 音乐统一认证上下文 (QQMusicAuthContext)
     */
    fun getAuthContext(): QQMusicAuthContext {
        val account = accountManager.getAccountState(OnlinePlatform.QQ)
        val guid = guidProvider.getGuid()
        val cCount = try { JSONObject(account.cookiesJson ?: "{}").length() } catch (_: Exception) { 0 }
        QQLoginDiagnostics.log("[QQMusicSource] getAuthContext: account.isLoggedIn=${account.isLoggedIn}, cookiesJsonCount=$cCount, guidPresent=${guid.isNotBlank()}")
        return QQMusicAuthContext.buildFromCookies(
            rawCookiesJsonOrHeader = account.cookiesJson,
            guid = guid,
            isExplicitlyLoggedIn = account.isLoggedIn,
        )
    }

    /**
     * 提取当前 QQ 音乐账号登录凭证 (保持向后兼容)
     */
    fun getAuthCredentials(): QQAuthCredentials {
        val ctx = getAuthContext()
        return QQAuthCredentials(
            isLoggedIn = ctx.loggedIn,
            uin = ctx.uinOrZero,
            cookieHeader = ctx.cookieHeader,
            cookiesMap = ctx.cookiesMap,
            gtk = ctx.gTk,
            guid = ctx.guid,
        )
    }

    /**
     * 执行通用的 QQ 音乐 RPC 请求 (musicu.fcg)
     */
    private fun rpc(
        payload: String,
        creds: QQAuthCredentials? = null,
        platform: String = "yqq",
        ct: Int = 24,
        cv: Int = 0,
    ): JSONObject? {
        return try {
            val auth = getAuthContext()
            val effectiveUin = creds?.uin?.takeIf { it != "0" } ?: auth.uinOrZero
            val effectiveGtk = creds?.gtk ?: auth.gTk
            val effectiveCookieHeader = creds?.cookieHeader?.takeIf { it.isNotBlank() } ?: auth.cookieHeader

            val root = JSONObject(payload)
            if (!root.has("comm")) {
                val comm = JSONObject()
                comm.put("loginUin", effectiveUin)
                comm.put("hostUin", 0)
                comm.put("g_tk", effectiveGtk)
                comm.put("inCharset", "utf8")
                comm.put("outCharset", "utf-8")
                comm.put("notice", 0)
                comm.put("platform", platform)
                comm.put("needNewCode", 0)
                comm.put("format", "json")
                comm.put("ct", ct)
                comm.put("cv", cv)
                root.put("comm", comm)
            } else {
                val comm = root.getJSONObject("comm")
                if (!comm.has("loginUin")) comm.put("loginUin", effectiveUin)
                if (!comm.has("g_tk")) comm.put("g_tk", effectiveGtk)
                if (!comm.has("format")) comm.put("format", "json")
            }

            val requestStr = root.toString()
            val sign = signProvider.sign(requestStr)
            val url = "https://u.y.qq.com/cgi-bin/musicu.fcg?sign=$sign"
            val mediaType = "application/json; charset=utf-8".toMediaType()
            val requestBody = requestStr.toRequestBody(mediaType)

            val requestBuilder = Request.Builder()
                .url(url)
                .post(requestBody)
                .header("User-Agent", USER_AGENT)
                .header("Referer", REFERER)

            if (effectiveCookieHeader.isNotBlank()) {
                requestBuilder.header("Cookie", effectiveCookieHeader)
            }

            val firstModule = root.keys().asSequence().firstOrNull { it != "comm" } ?: "unknown"

            client.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "QQMusic [RPC] module=$firstModule httpStatus=${response.code} error")
                    return null
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return null
                val resJson = JSONObject(body)
                val code = resJson.optInt("code", 0)
                Log.d(TAG, "QQMusic [RPC] module=$firstModule code=$code loggedIn=${auth.loggedIn}")
                resJson
            }
        } catch (e: Exception) {
            Log.e(TAG, "QQMusic [RPC] request failed: ${e.message}")
            null
        }
    }


    /**
     * 动态获取 QQ 音乐全量官方排行榜（移植自 FuoEvolve ToplistInfoServer.GetAll）
     */
    suspend fun fetchHotToplists(): List<OnlinePlaylist> = withContext(Dispatchers.IO) {
        try {
            val reqPayload = """{"topList":{"module":"musicToplist.ToplistInfoServer","method":"GetAll","param":{}},"comm":{"ct":23,"cv":0,"platform":"h5","needNewCode":1}}"""
            val root = rpc(reqPayload)
            val group = root?.optJSONObject("topList")?.optJSONObject("data")?.optJSONArray("group")
                ?: return@withContext emptyList()

            val result = mutableListOf<OnlinePlaylist>()
            for (g in 0 until group.length()) {
                val gObj = group.optJSONObject(g) ?: continue
                val list = gObj.optJSONArray("toplist")
                    ?: gObj.optJSONArray("topList")
                    ?: gObj.optJSONArray("list")
                    ?: continue
                for (i in 0 until list.length()) {
                    val item = list.optJSONObject(i) ?: continue
                    val topId = item.optString("topId").ifBlank { item.optString("id") }
                    if (topId.isBlank()) continue
                    val title = item.optString("title")
                        .ifBlank { item.optString("topTitle") }
                        .ifBlank { item.optString("name") }
                    var pic = item.optString("headPicUrl")
                        .ifBlank { item.optString("frontPicUrl") }
                        .ifBlank { item.optString("picUrl") }
                    if (pic.startsWith("//")) pic = "https:$pic"
                    val intro = item.optString("intro").ifBlank { item.optString("updateTips") }
                    val count = item.optInt("totalNum").takeIf { it > 0 } ?: item.optInt("songNum").takeIf { it > 0 }
                    val listen = item.optLong("listenNum").takeIf { it > 0 } ?: item.optLong("listenCount").takeIf { it > 0 }
                    val period = item.optString("period").ifBlank { item.optString("update_key") }

                    result.add(
                        OnlinePlaylist(
                            id = topId,
                            platform = OnlinePlatform.QQ,
                            title = title,
                            coverUrl = pic.takeIf { it.isNotBlank() },
                            description = intro,
                            playCount = listen,
                            trackCount = count ?: 100,
                            period = period.takeIf { it.isNotBlank() },
                        )
                    )
                }
            }
            Log.d(TAG, "QQMusic [Toplist] successfully loaded ${result.size} official toplists")
            result.distinctBy { it.id }
        } catch (e: Exception) {
            Log.e(TAG, "QQMusic [Toplist] fetch failed: ${e.message}")
            emptyList()
        }
    }

    /**
     * 获取榜单详情曲目（优先通过现代 ToplistInfoServer.GetDetail RPC，失败回退 legacy CGI）
     */
    suspend fun fetchToplistDetail(topId: String): OnlinePlaylistDetail? = withContext(Dispatchers.IO) {
        val numericTopId = topId.toIntOrNull() ?: return@withContext null

        // 1. 优先使用现代化 ToplistInfoServer.GetDetail RPC 接口
        try {
            val reqPayload = JSONObject().apply {
                put("detail", JSONObject().apply {
                    put("module", "musicToplist.ToplistInfoServer")
                    put("method", "GetDetail")
                    put("param", JSONObject().apply {
                        put("topId", numericTopId)
                        put("offset", 0)
                        put("num", 100)
                    })
                })
                put("comm", JSONObject().apply {
                    put("ct", 24)
                    put("cv", 0)
                })
            }
            val root = rpc(reqPayload.toString(), ct = 24, cv = 0)
            val detailData = root?.optJSONObject("detail")?.optJSONObject("data")
            val meta = detailData?.optJSONObject("data") ?: detailData
            val songInfoList = detailData?.optJSONArray("songInfoList")
                ?: meta?.optJSONArray("songInfoList")
                ?: meta?.optJSONArray("song")
                ?: meta?.optJSONArray("songlist")

            if (meta != null && songInfoList != null && songInfoList.length() > 0) {
                val title = meta.optString("title").ifBlank { meta.optString("ListName") }.ifBlank { "QQ音乐排行榜" }
                var pic = meta.optString("headPicUrl").ifBlank { meta.optString("frontPicUrl") }.ifBlank { meta.optString("picUrl") }
                if (pic.startsWith("//")) pic = "https:$pic"
                val desc = meta.optString("intro").ifBlank { meta.optString("info") }
                val totalNum = meta.optInt("totalNum").takeIf { it > 0 } ?: songInfoList.length()
                val listenNum = meta.optLong("listenNum").takeIf { it > 0 }

                val songs = mutableListOf<Song>()
                for (i in 0 until songInfoList.length()) {
                    val raw = songInfoList.getJSONObject(i)
                    val item = raw.optJSONObject("songInfo") ?: raw.optJSONObject("data") ?: raw
                    val songMid = item.optString("mid").ifBlank { item.optString("songmid") }
                    if (songMid.isBlank()) continue

                    val rawName = item.optString("name").ifBlank { item.optString("title") }.ifBlank { item.optString("songname") }
                    val songName = rawName.replace("<em>", "").replace("</em>", "").trim()
                    if (songName.isBlank()) continue

                    val albumObj = item.optJSONObject("album")
                    val albumMid = albumObj?.optString("mid") ?: item.optString("albummid")
                    val rawAlbumName = albumObj?.optString("name") ?: item.optString("albumname")
                    val albumName = (rawAlbumName ?: "QQ音乐单曲").replace("<em>", "").replace("</em>", "").trim()

                    val durationSec = item.optLong("interval", 0L)
                    val durationMs = if (durationSec > 0L) durationSec * 1000L else item.optLong("duration", 0L)

                    val singers = item.optJSONArray("singer")
                    val artistName = buildString {
                        if (singers != null) {
                            for (s in 0 until singers.length()) {
                                if (s > 0) append(" / ")
                                append(singers.getJSONObject(s).optString("name"))
                            }
                        }
                    }.ifBlank { "未知歌手" }

                    val coverUrl = if (!albumMid.isNullOrBlank() && albumMid != "00000000000000") {
                        "https://y.gtimg.cn/music/photo_new/T002R300x300M000$albumMid.jpg"
                    } else pic.takeIf { it.isNotBlank() }

                    val fakeId = -Math.abs(("qq_top_${topId}_${songMid}").hashCode().toLong()).coerceAtLeast(1L)
                    val fileObj = item.optJSONObject("file")
                    val mediaMid = fileObj?.optString("media_mid").orEmpty().ifBlank { item.optString("media_mid") }
                    val isFree = isFreeSong(item)
                    val sourcePath = buildString {
                        append("online://qq/$songMid")
                        val queryParams = mutableListOf<String>()
                        if (mediaMid.isNotBlank()) queryParams.add("media_mid=$mediaMid")
                        if (isFree) queryParams.add("free=1") else queryParams.add("vip=1")
                        if (queryParams.isNotEmpty()) {
                            append("?").append(queryParams.joinToString("&"))
                        }
                    }
                    if (mediaMid.isNotBlank()) {
                        synchronized(mediaMidCache) { mediaMidCache.put(songMid, mediaMid) }
                    }
                    songs.add(
                        Song(
                            id = fakeId,
                            title = songName,
                            artist = artistName,
                            album = "$albumName · [QQ音乐]",
                            durationMs = durationMs,
                            uri = Uri.parse("https://y.qq.com/n/ryqq/songDetail/$songMid"),
                            albumArtUri = coverUrl?.let { Uri.parse(it) },
                            sourcePath = sourcePath,
                        )
                    )
                }

                if (songs.isNotEmpty()) {
                    Log.d(TAG, "QQMusic [ToplistDetail] loaded via ToplistInfoServer.GetDetail topId=$topId count=${songs.size}")
                    return@withContext OnlinePlaylistDetail(
                        playlist = OnlinePlaylist(
                            id = topId,
                            platform = OnlinePlatform.QQ,
                            title = title,
                            coverUrl = pic.takeIf { it.isNotBlank() },
                            description = desc,
                            trackCount = totalNum,
                            playCount = listenNum,
                        ),
                        songs = songs,
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "QQMusic [ToplistDetail] ToplistInfoServer failed: ${e.message}, falling back to legacy CGI")
        }

        // 2. 备用兜底：旧版 fcg_v8_toplist_cp.fcg 接口
        try {
            val url = "https://c.y.qq.com/v8/fcg-bin/fcg_v8_toplist_cp.fcg?g_tk=5381&topid=$topId&format=json&inCharset=utf8&outCharset=utf-8&notice=0&platform=yqq&needNewCode=0&page=detail&type=top&tpl=3"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Referer", REFERER)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val bodyStr = response.body?.string().orEmpty()
                val root = JSONObject(bodyStr)
                val topinfo = root.optJSONObject("topinfo")
                val songlist = root.optJSONArray("songlist") ?: return@withContext null

                val title = topinfo?.optString("ListName").orEmpty().ifBlank { "QQ音乐排行榜" }
                val pic = topinfo?.optString("pic_album") ?: topinfo?.optString("pic_v12")
                val desc = topinfo?.optString("info").orEmpty()

                val songs = mutableListOf<Song>()
                for (i in 0 until songlist.length()) {
                    val wrapper = songlist.getJSONObject(i)
                    val data = wrapper.optJSONObject("data") ?: continue
                    val songMid = data.optString("songmid")
                    if (songMid.isBlank()) continue

                    val songName = data.optString("songname").trim()
                    val albumMid = data.optString("albummid")
                    val durationSec = data.optLong("interval", 0L)

                    val singers = data.optJSONArray("singer")
                    val artistName = buildString {
                        if (singers != null) {
                            for (s in 0 until singers.length()) {
                                if (s > 0) append(" / ")
                                append(singers.getJSONObject(s).optString("name"))
                            }
                        }
                    }.ifBlank { "未知歌手" }

                    val coverUrl = if (albumMid.isNotBlank()) {
                        "https://y.gtimg.cn/music/photo_new/T002R300x300M000$albumMid.jpg"
                    } else null

                    val fakeId = -Math.abs(("qq_top_${topId}_${songMid}").hashCode().toLong()).coerceAtLeast(1L)
                    val mediaMid = data.optString("media_mid")
                        .ifBlank { data.optJSONObject("file")?.optString("media_mid").orEmpty() }
                    val isFree = isFreeSong(data)
                    val sourcePath = buildString {
                        append("online://qq/$songMid")
                        val queryParams = mutableListOf<String>()
                        if (mediaMid.isNotBlank()) queryParams.add("media_mid=$mediaMid")
                        if (isFree) queryParams.add("free=1") else queryParams.add("vip=1")
                        if (queryParams.isNotEmpty()) {
                            append("?").append(queryParams.joinToString("&"))
                        }
                    }
                    if (mediaMid.isNotBlank()) {
                        synchronized(mediaMidCache) { mediaMidCache.put(songMid, mediaMid) }
                    }
                    songs.add(
                        Song(
                            id = fakeId,
                            title = songName,
                            artist = artistName,
                            album = "$title · [QQ音乐]",
                            durationMs = durationSec * 1000L,
                            uri = Uri.parse("https://y.qq.com/n/ryqq/songDetail/$songMid"),
                            albumArtUri = coverUrl?.let { Uri.parse(it) },
                            sourcePath = sourcePath,
                        )
                    )
                }

                if (songs.isNotEmpty()) {
                    OnlinePlaylistDetail(
                        playlist = OnlinePlaylist(
                            id = topId,
                            platform = OnlinePlatform.QQ,
                            title = title,
                            coverUrl = pic,
                            description = desc,
                            trackCount = songs.size,
                        ),
                        songs = songs,
                    )
                } else null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Fetch QQMusic toplist detail failed: ${e.message}")
            null
        }
    }

    /**
     * 获取每日推荐 / 为你推荐歌曲
     * 1. 优先尝试现代化 RecommendFeedServer（登录与未登录皆有推荐流）
     * 2. 高可靠 Fallback 到新歌榜 (TopId=27) 或飙升榜 (TopId=62)，确保首刷 100% 出推荐歌曲
     */
    suspend fun fetchRecommendDailySongs(): List<Song> = withContext(Dispatchers.IO) {
        val creds = getAuthCredentials()
        // 1. 优先尝试 RecommendFeedServer 获取推荐流
        try {
            val uinStr = if (creds.isLoggedIn && creds.uin.isNotBlank()) creds.uin else "0"
            val reqPayload = JSONObject().apply {
                put("req_0", JSONObject().apply {
                    put("module", "recommend.RecommendFeedServer")
                    put("method", "get_recommend_feed")
                    put("param", JSONObject().apply {
                        put("direction", 0)
                        put("page", 1)
                        put("v_cache", org.json.JSONArray())
                        put("v_uniq", org.json.JSONArray())
                        put("s_num", 0)
                    })
                })
                put("comm", JSONObject().apply {
                    put("ct", 20)
                    put("cv", 1770)
                    put("g_tk", creds.gtk)
                    put("uin", uinStr)
                    put("format", "json")
                    put("inCharset", "utf-8")
                    put("outCharset", "utf-8")
                    put("platform", "wk_v17")
                    put("uid", "")
                    put("guid", creds.guid.ifBlank { "1234567890123456" })
                })
            }
            val root = rpc(reqPayload.toString(), creds = if (creds.isLoggedIn) creds else null, platform = "wk_v17", ct = 20, cv = 1770)
            val shelf = root?.optJSONObject("req_0")?.optJSONObject("data")?.optJSONArray("v_shelf")
            var targetPlaylistId: String? = null
            if (shelf != null) {
                for (s in 0 until shelf.length()) {
                    val niche = shelf.optJSONObject(s)?.optJSONArray("v_niche") ?: continue
                    for (n in 0 until niche.length()) {
                        val cards = niche.optJSONObject(n)?.optJSONArray("v_card") ?: continue
                        for (c in 0 until cards.length()) {
                            val card = cards.optJSONObject(c) ?: continue
                            val jumpType = card.optInt("jumptype")
                            val moduleID = card.optJSONObject("extra_info")?.optString("moduleID").orEmpty()
                            if (jumpType == 10014 && (moduleID.startsWith("recforyou") || targetPlaylistId == null)) {
                                val id = card.optString("id").trim()
                                if (id.isNotBlank() && id != "0") {
                                    targetPlaylistId = id
                                    val cardTitle = card.optString("title")
                                    if (cardTitle.contains("每日") || cardTitle.contains("推荐")) {
                                        break
                                    }
                                }
                            }
                        }
                        if (targetPlaylistId != null) break
                    }
                    if (targetPlaylistId != null) break
                }
            }

            if (!targetPlaylistId.isNullOrBlank()) {
                Log.d(TAG, "QQMusic [RecommendFeed] found personalized daily playlist id=$targetPlaylistId")
                val detail = fetchPlaylistDetail(targetPlaylistId)
                if (detail != null && detail.songs.isNotEmpty()) {
                    Log.d(TAG, "QQMusic [RecommendFeed] personalized songs loaded: ${detail.songs.size}")
                    return@withContext detail.songs.take(30)
                }
            }
            Log.w(TAG, "[Fallback] source=RecommendFeed reason=NoRecCardOrDetailEmpty target=Toplist 27 (新歌榜)")
        } catch (e: Exception) {
            Log.w(TAG, "[Fallback] source=RecommendFeed reason=${e.message} target=Toplist 27 (新歌榜)")
        }

        // 2. 公开内容高可靠兜底（新歌榜 topId=27 -> 飙升榜 topId=62 -> 流行榜 topId=4）
        val fallback = fetchToplistDetail("27")
            ?: fetchToplistDetail("62")
            ?: fetchToplistDetail("4")
        val fallbackSongs = fallback?.songs?.take(30).orEmpty()
        Log.i(TAG, "QQMusic [RecommendDailySongs] loaded fallback songs count=${fallbackSongs.size}")
        fallbackSongs
    }

    private var recommendFeedPage: Int = 1

    /**
     * 获取热门推荐歌单
     * 优先通过现代 RecommendFeedServer 获取动态推荐信息流卡片，支持下拉刷新换批
     * 融合 HotRecommendServer 作为高品质热门歌单补充
     */
    suspend fun fetchRecommendPlaylists(refresh: Boolean = false, page: Int? = null): List<OnlinePlaylist> = withContext(Dispatchers.IO) {
        val targetPage = page ?: if (refresh) {
            recommendFeedPage = (recommendFeedPage % 5) + 1
            recommendFeedPage
        } else {
            recommendFeedPage
        }

        val creds = getAuthCredentials()
        val feedPlaylists = mutableListOf<OnlinePlaylist>()

        try {
            val reqPayload = JSONObject().apply {
                put("req_0", JSONObject().apply {
                    put("module", "recommend.RecommendFeedServer")
                    put("method", "get_recommend_feed")
                    put("param", JSONObject().apply {
                        put("direction", 0)
                        put("page", targetPage)
                        put("v_cache", org.json.JSONArray())
                        put("v_uniq", org.json.JSONArray())
                        put("s_num", (targetPage - 1) * 10)
                    })
                })
                put("comm", JSONObject().apply {
                    put("ct", 20)
                    put("cv", 1770)
                    put("g_tk", creds.gtk)
                    put("uin", creds.uin.ifBlank { "0" })
                    put("format", "json")
                    put("inCharset", "utf-8")
                    put("outCharset", "utf-8")
                    put("platform", "wk_v17")
                    put("uid", "")
                    put("guid", creds.guid)
                })
            }

            val root = rpc(reqPayload.toString(), creds = if (creds.isLoggedIn) creds else null, platform = "wk_v17", ct = 20, cv = 1770)
            val vShelf = root?.optJSONObject("req_0")?.optJSONObject("data")?.optJSONArray("v_shelf")
            if (vShelf != null) {
                for (s in 0 until vShelf.length()) {
                    val shelf = vShelf.optJSONObject(s) ?: continue
                    val vNiche = shelf.optJSONArray("v_niche") ?: continue
                    for (n in 0 until vNiche.length()) {
                        val niche = vNiche.optJSONObject(n) ?: continue
                        val vCard = niche.optJSONArray("v_card") ?: continue
                        for (c in 0 until vCard.length()) {
                            val card = vCard.optJSONObject(c) ?: continue
                            val jumpType = card.optInt("jumptype")
                            val id = card.optString("id").trim()
                            if (jumpType == 10014 && id.isNotBlank() && id != "0") {
                                val title = card.optString("title")
                                val cover = card.optString("cover")
                                val extraInfo = card.optJSONObject("extra_info")
                                val desc = card.optString("subtitle")
                                    .ifBlank { extraInfo?.optString("rcmdcontent").orEmpty() }
                                    .ifBlank { "为你推荐精选好歌" }
                                val cnt = card.optLong("cnt").takeIf { it > 0 }
                                feedPlaylists.add(
                                    OnlinePlaylist(
                                        id = id,
                                        platform = OnlinePlatform.QQ,
                                        title = title,
                                        coverUrl = cover,
                                        description = desc,
                                        playCount = cnt,
                                        trackCount = 30,
                                        isPersonalized = creds.isLoggedIn,
                                    )
                                )
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "QQMusic [RecommendFeed] fetch failed: ${e.message}")
        }

        val hotPlaylists = fetchHotRecommendPlaylistsInternal(creds)
        val combined = (feedPlaylists + hotPlaylists).distinctBy { it.id }
        Log.d(TAG, "QQMusic [RecommendPlaylists] targetPage=$targetPage total=${combined.size} (feed=${feedPlaylists.size}, hot=${hotPlaylists.size})")
        if (combined.isNotEmpty()) {
            combined
        } else {
            hotPlaylists
        }
    }

    private fun fetchHotRecommendPlaylistsInternal(creds: QQAuthCredentials): List<OnlinePlaylist> {
        return try {
            val reqPayload = """{"recomPlaylist":{"module":"playlist.HotRecommendServer","method":"get_hot_recommend","param":{"cmd":2,"async":1}}}"""
            val root = rpc(reqPayload, if (creds.isLoggedIn) creds else null)
            val vHot = root?.optJSONObject("recomPlaylist")?.optJSONObject("data")?.optJSONArray("v_hot")
                ?: return emptyList()

            val list = mutableListOf<OnlinePlaylist>()
            for (i in 0 until vHot.length()) {
                val item = vHot.getJSONObject(i)
                val id = item.optString("content_id").ifBlank { item.optString("id") }
                if (id.isBlank() || id == "0") continue
                val title = item.optString("title")
                val cover = item.optString("cover")
                val desc = item.optString("rcmdtemplate").ifBlank { "QQ音乐热门推荐" }
                val listenNum = item.optLong("listen_num").takeIf { it > 0 }
                list.add(
                    OnlinePlaylist(
                        id = id,
                        platform = OnlinePlatform.QQ,
                        title = title,
                        coverUrl = cover,
                        description = desc,
                        playCount = listenNum,
                        trackCount = 30,
                        isPersonalized = creds.isLoggedIn,
                    )
                )
            }
            list
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * 动态获取歌单广场分类标签（移植自 FuoEvolve fcg_get_diss_tag_conf.fcg）
     */
    suspend fun fetchPlaylistCategories(): List<OnlinePlaylistCategory> = withContext(Dispatchers.IO) {
        try {
            val url = "https://c.y.qq.com/splcloud/fcgi-bin/fcg_get_diss_tag_conf.fcg?format=json&inCharset=utf8&outCharset=utf-8"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Referer", REFERER)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext listOf(OnlinePlaylistCategory("10000000", "全部"))
                val body = response.body?.string().orEmpty()
                val root = JSONObject(body)
                val categoriesArr = root.optJSONObject("data")?.optJSONArray("categories")
                    ?: return@withContext listOf(OnlinePlaylistCategory("10000000", "全部"))

                val result = mutableListOf<OnlinePlaylistCategory>()
                result.add(OnlinePlaylistCategory("10000000", "全部"))
                for (c in 0 until categoriesArr.length()) {
                    val catObj = categoriesArr.optJSONObject(c) ?: continue
                    val items = catObj.optJSONArray("items") ?: catObj.optJSONArray("item") ?: continue
                    for (it in 0 until items.length()) {
                        val item = items.optJSONObject(it) ?: continue
                        val id = item.optString("categoryId").ifBlank { item.optString("id") }
                        val name = item.optString("categoryName").ifBlank { item.optString("name") }
                        val usable = item.optBoolean("usable", true)
                        if (id.isNotBlank() && name.isNotBlank() && usable && id != "10000000") {
                            result.add(OnlinePlaylistCategory(id, name))
                        }
                    }
                }
                Log.d(TAG, "QQMusic [PlaylistSquare] loaded categories: ${result.size}")
                result.distinctBy { it.id }
            }
        } catch (e: Exception) {
            Log.e(TAG, "QQMusic [PlaylistSquare] load categories failed: ${e.message}")
            listOf(OnlinePlaylistCategory("10000000", "全部"))
        }
    }

    /**
     * 获取歌单广场精选分类歌单（支持动态分类与分页）
     */
    suspend fun fetchPlaylistSquare(
        categoryId: String = "10000000",
        sortId: String = "5",
        page: Int = 1,
        pageSize: Int = 30,
    ): List<OnlinePlaylist> = withContext(Dispatchers.IO) {
        try {
            val sin = (page - 1) * pageSize
            val ein = page * pageSize - 1
            val url = "https://c.y.qq.com/splcloud/fcgi-bin/fcg_get_diss_by_tag.fcg?format=json&inCharset=utf8&outCharset=utf-8&categoryId=$categoryId&sortId=$sortId&sin=$sin&ein=$ein&picmid=1"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Referer", REFERER)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                val body = response.body?.string().orEmpty()
                val root = JSONObject(body)
                val data = root.optJSONObject("data") ?: return@withContext emptyList()
                val array = data.optJSONArray("list") ?: data.optJSONArray("disslist") ?: return@withContext emptyList()

                val list = mutableListOf<OnlinePlaylist>()
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    val dissid = item.optString("dissid").ifBlank { item.optString("tid") }
                    if (dissid.isBlank()) continue
                    val name = item.optString("dissname")
                    val img = item.optString("imgurl")
                    val creator = item.optJSONObject("creator")?.optString("name").orEmpty()
                    val desc = if (creator.isNotBlank()) "达人: $creator" else "精选分类歌单"
                    val playCount = item.optLong("listennum").takeIf { it > 0 }
                    list.add(
                        OnlinePlaylist(
                            id = dissid,
                            platform = OnlinePlatform.QQ,
                            title = name,
                            coverUrl = img,
                            description = desc,
                            playCount = playCount,
                            trackCount = 30,
                            creator = creator.takeIf { it.isNotBlank() },
                        )
                    )
                }
                Log.d(TAG, "QQMusic [PlaylistSquare] category=$categoryId sort=$sortId page=$page count=${list.size}")
                list
            }
        } catch (e: Exception) {
            Log.e(TAG, "QQMusic [PlaylistSquare] fetch failed: ${e.message}")
            emptyList()
        }
    }

    /**
     * 获取歌手广场歌手列表（移植自 FuoEvolve Music.SingerListServer.get_singer_list，支持多维度与分页）
     */
    suspend fun fetchArtistSquare(
        area: String = "-100",
        sex: String = "-100",
        genre: String = "-100",
        index: String = "-100",
        page: Int = 1,
        pageSize: Int = 30,
    ): List<OnlineArtist> = withContext(Dispatchers.IO) {
        try {
            val serverPageStart = (page - 1) * pageSize
            val curPage = page
            val reqPayload = """{"singerList":{"module":"Music.SingerListServer","method":"get_singer_list","param":{"area":$area,"sex":$sex,"genre":$genre,"index":$index,"sin":$serverPageStart,"cur_page":$curPage}}}"""
            val root = rpc(reqPayload)
            val data = root?.optJSONObject("singerList")?.optJSONObject("data") ?: root?.optJSONObject("data")
            val array = data?.optJSONArray("singerlist") ?: data?.optJSONArray("list") ?: return@withContext emptyList()

            val result = mutableListOf<OnlineArtist>()
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i).optJSONObject("singer_info") ?: array.getJSONObject(i)
                val mid = item.optString("singer_mid").ifBlank { item.optString("Fsinger_mid") }.ifBlank { item.optString("mid") }
                val name = item.optString("singer_name").ifBlank { item.optString("Fsinger_name") }.ifBlank { item.optString("name") }.trim()
                val id = item.optString("singer_id").ifBlank { item.optString("Fsinger_id") }.ifBlank { mid }
                if (mid.isBlank() || name.isBlank()) continue

                val avatar = item.optString("singer_pic").ifBlank { "https://y.gtimg.cn/music/photo_new/T001R300x300M000$mid.jpg" }
                result.add(
                    OnlineArtist(
                        id = id,
                        mid = mid,
                        name = name,
                        avatarUrl = avatar,
                        platform = OnlinePlatform.QQ,
                    )
                )
            }
            Log.d(TAG, "QQMusic [SingerSquare] area=$area sex=$sex page=$page count=${result.size}")
            result.take(pageSize)
        } catch (e: Exception) {
            Log.e(TAG, "QQMusic [SingerSquare] fetch failed: ${e.message}")
            emptyList()
        }
    }

    /**
     * 获取用户自建歌单与“我喜欢”歌单（移植自 FuoEvolve QQMusicUserLibrary.profileHome）
     */
    suspend fun fetchUserCreatedPlaylists(): List<OnlinePlaylist> = withContext(Dispatchers.IO) {
        val creds = getAuthCredentials()
        if (!creds.isLoggedIn || creds.uin == "0") return@withContext emptyList()

        try {
            val url = "https://c.y.qq.com/rsc/fcgi-bin/fcg_get_profile_homepage.fcg?cv=4747474&ct=24&format=json&inCharset=utf-8&outCharset=utf-8&notice=0&platform=yqq.json&needNewCode=0&uin=${creds.uin}&g_tk_new_20200303=0&g_tk=0&cid=205360838&userid=${creds.uin}&reqfrom=1&reqtype=0&loginUin=${creds.uin}"
            val requestBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Referer", "https://y.qq.com/portal/profile.html?uin=${creds.uin}")

            if (creds.cookieHeader.isNotBlank()) {
                requestBuilder.header("Cookie", creds.cookieHeader)
            }

            client.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                val body = response.body?.string().orEmpty()
                val root = JSONObject(body)
                val data = root.optJSONObject("data") ?: return@withContext emptyList()

                val result = mutableListOf<OnlinePlaylist>()

                // 1. “我喜欢”歌单 (mymusic)
                val mymusic = data.optJSONArray("mymusic")
                if (mymusic != null && mymusic.length() > 0) {
                    val favObj = mymusic.getJSONObject(0)
                    val id = favObj.optString("id")
                    val title = favObj.optString("title").ifBlank { "我喜欢" }
                    val num = favObj.optInt("num")
                    val pic = favObj.optString("pic")
                    result.add(
                        OnlinePlaylist(
                            id = id,
                            platform = OnlinePlatform.QQ,
                            title = title,
                            coverUrl = pic.takeIf { it.isNotBlank() },
                            description = "QQ音乐 · 我喜欢的音乐",
                            trackCount = num,
                            isPersonalized = true,
                        )
                    )
                }

                // 2. 自建歌单 (mydiss)
                val mydissList = data.optJSONObject("mydiss")?.optJSONArray("list")
                if (mydissList != null) {
                    for (i in 0 until mydissList.length()) {
                        val item = mydissList.getJSONObject(i)
                        val dissid = item.optString("dissid")
                        if (dissid.isBlank()) continue
                        val title = item.optString("title")
                        val pic = item.optString("pic")
                        val num = item.optInt("num")
                        result.add(
                            OnlinePlaylist(
                                id = dissid,
                                platform = OnlinePlatform.QQ,
                                title = title,
                                coverUrl = pic.takeIf { it.isNotBlank() },
                                description = "QQ音乐 · 自建歌单",
                                trackCount = num,
                                isPersonalized = true,
                            )
                        )
                    }
                }

                Log.d(TAG, "QQMusic [UserLibrary] fetched created & favorite playlists: ${result.size}")
                result
            }
        } catch (e: Exception) {
            Log.e(TAG, "QQMusic [UserLibrary] fetch created playlists failed: ${e.message}")
            emptyList()
        }
    }

    /**
     * 获取用户收藏歌单（移植自 FuoEvolve QQMusicUserLibrary.loadFavoritePlaylists）
     */
    suspend fun fetchUserFavoritePlaylists(page: Int = 1, pageSize: Int = 30): List<OnlinePlaylist> = withContext(Dispatchers.IO) {
        val creds = getAuthCredentials()
        if (!creds.isLoggedIn || creds.uin == "0") return@withContext emptyList()

        try {
            val offset = (page - 1) * pageSize
            val euin = creds.cookiesMap["euin"] ?: creds.cookiesMap["encuin"] ?: creds.uin
            val reqPayload = """{"favoritePlaylists":{"module":"music.musicasset.PlaylistFavRead","method":"CgiGetPlaylistFavInfo","param":{"uin":"$euin","offset":$offset,"size":$pageSize}}}"""
            val root = rpc(reqPayload, creds)
            val data = root?.optJSONObject("favoritePlaylists")?.optJSONObject("data")
            val array = data?.optJSONArray("v_list")
                ?: data?.optJSONArray("v_playlist")
                ?: data?.optJSONArray("list")
                ?: return@withContext emptyList()

            val result = mutableListOf<OnlinePlaylist>()
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                val id = item.optString("dissid").ifBlank { item.optString("tid") }
                if (id.isBlank()) continue
                val title = item.optString("dissname").ifBlank { item.optString("title") }
                val cover = item.optString("picurl").ifBlank { item.optString("logo") }
                val num = item.optInt("songnum").takeIf { it > 0 } ?: item.optInt("track_count")
                val nickname = item.optJSONObject("creator")?.optString("nick").orEmpty()
                result.add(
                    OnlinePlaylist(
                        id = id,
                        platform = OnlinePlatform.QQ,
                        title = title,
                        coverUrl = cover.takeIf { it.isNotBlank() },
                        description = if (nickname.isNotBlank()) "创建者: $nickname" else "收藏歌单",
                        trackCount = num,
                        creator = nickname.takeIf { it.isNotBlank() },
                        isPersonalized = true,
                    )
                )
            }
            Log.d(TAG, "QQMusic [UserLibrary] fetched subscribed playlists: ${result.size}")
            result
        } catch (e: Exception) {
            Log.e(TAG, "QQMusic [UserLibrary] fetch favorite playlists failed: ${e.message}")
            emptyList()
        }
    }

    /**
     * 获取私人电台曲目（移植自 FuoEvolve mb_track_radio_svr.get_radio_track）
     */
    suspend fun fetchPrivateFm(num: Int = 15): List<Song> = withContext(Dispatchers.IO) {
        try {
            val creds = getAuthCredentials()
            val requestLimit = num.coerceIn(1, 50)
            val reqPayload = """{"songlist":{"module":"mb_track_radio_svr","method":"get_radio_track","param":{"id":99,"firstplay":0,"num":$requestLimit}}}"""
            val root = rpc(reqPayload, if (creds.isLoggedIn) creds else null)
            val tracksArr = root?.optJSONObject("songlist")?.optJSONObject("data")?.optJSONArray("tracks")
                ?: return@withContext emptyList()

            val songs = mutableListOf<Song>()
            for (i in 0 until tracksArr.length()) {
                val item = tracksArr.getJSONObject(i)
                val songMid = item.optString("mid").ifBlank { item.optString("songmid") }
                if (songMid.isBlank()) continue
                val songName = item.optString("name").ifBlank { item.optString("songname") }.trim()
                val albumMid = item.optJSONObject("album")?.optString("mid") ?: item.optString("albummid")
                val durationSec = item.optLong("interval", 0L)

                val singers = item.optJSONArray("singer")
                val artistName = buildString {
                    if (singers != null) {
                        for (s in 0 until singers.length()) {
                            if (s > 0) append(" / ")
                            append(singers.getJSONObject(s).optString("name"))
                        }
                    }
                }.ifBlank { "未知歌手" }

                val coverUrl = if (albumMid.isNotBlank()) {
                    "https://y.gtimg.cn/music/photo_new/T002R300x300M000$albumMid.jpg"
                } else null

                val fakeId = -Math.abs(("qq_fm_${songMid}").hashCode().toLong()).coerceAtLeast(1L)
                val mediaMid = item.optJSONObject("file")?.optString("media_mid").orEmpty()
                val isFree = isFreeSong(item)
                val sourcePath = buildString {
                    append("online://qq/$songMid")
                    val queryParams = mutableListOf<String>()
                    if (mediaMid.isNotBlank()) queryParams.add("media_mid=$mediaMid")
                    if (isFree) queryParams.add("free=1") else queryParams.add("vip=1")
                    if (queryParams.isNotEmpty()) {
                        append("?").append(queryParams.joinToString("&"))
                    }
                }
                if (mediaMid.isNotBlank()) {
                    synchronized(mediaMidCache) { mediaMidCache.put(songMid, mediaMid) }
                }
                songs.add(
                    Song(
                        id = fakeId,
                        title = songName,
                        artist = artistName,
                        album = "私人电台 · [QQ音乐]",
                        durationMs = durationSec * 1000L,
                        uri = Uri.parse("https://y.qq.com/n/ryqq/songDetail/$songMid"),
                        albumArtUri = coverUrl?.let { Uri.parse(it) },
                        sourcePath = sourcePath,
                    )
                )
            }
            Log.d(TAG, "QQMusic [Radio] fetched radio tracks: ${songs.size}")
            songs
        } catch (e: Exception) {
            Log.e(TAG, "QQMusic [Radio] fetch radio tracks failed: ${e.message}")
            emptyList()
        }
    }


    /**
     * 获取 MV 广场热门音乐视频列表
     */
    suspend fun fetchMvSquare(): List<Song> = withContext(Dispatchers.IO) {
        try {
            val reqPayload = """{"mv_list":{"module":"MvService.MvInfoProServer","method":"GetAllocMvInfo","param":{"start":0,"size":30,"version_id":7,"area_id":15,"order":1}}}"""
            val sign = qqSign(reqPayload)
            val url = "https://u.y.qq.com/cgi-bin/musicu.fcg?sign=$sign&data=${URLEncoder.encode(reqPayload, "UTF-8")}"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Referer", REFERER)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                val body = response.body?.string().orEmpty()
                val root = JSONObject(body)
                val mvListObj = root.optJSONObject("mv_list")?.optJSONObject("data") ?: return@withContext emptyList()
                val array = mvListObj.optJSONArray("list") ?: mvListObj.optJSONArray("mv_list") ?: return@withContext emptyList()

                val list = mutableListOf<Song>()
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    val vid = item.optString("vid")
                    if (vid.isBlank()) continue
                    val title = item.optString("title").ifBlank { item.optString("name") }
                    val picurl = item.optString("picurl")
                    val durationSec = item.optLong("duration", 0L)
                    val singers = item.optJSONArray("singers")
                    val artist = buildString {
                        if (singers != null) {
                            for (s in 0 until singers.length()) {
                                if (s > 0) append(" / ")
                                append(singers.getJSONObject(s).optString("name"))
                            }
                        }
                    }.ifBlank { item.optString("singer_name").ifBlank { "QQ音乐" } }

                    val fakeId = -Math.abs(("qq_mv_$vid").hashCode().toLong()).coerceAtLeast(1L)
                    list.add(
                        Song(
                            id = fakeId,
                            title = title,
                            artist = artist,
                            album = "QQ音乐 · MV广场",
                            durationMs = durationSec * 1000L,
                            uri = Uri.parse("https://y.qq.com/n/ryqq/mv/$vid"),
                            albumArtUri = picurl.takeIf { it.isNotBlank() }?.let { Uri.parse(it) },
                            sourcePath = "online://qq/$vid",
                        )
                    )
                }
                list
            }
        } catch (e: Exception) {
            Log.e(TAG, "Fetch QQMusic MV square failed: ${e.message}")
            emptyList()
        }
    }

    /**
     * 获取歌单或榜单详情曲目（支持数字 TopId 与普通 DissId 歌单）
     * 优先通过现代 uniform_get_Dissinfo RPC 解析（彻底突破旧 QZone 接口隐私风控）
     * 失败时优雅回退至 fcg_ucc_getcdinfo_byids_cp 接口
     */
    suspend fun fetchPlaylistDetail(playlistId: String): OnlinePlaylistDetail? = withContext(Dispatchers.IO) {
        val isToplist = playlistId.toIntOrNull()?.let { it < 1000 } == true
        if (isToplist) {
            val topDetail = fetchToplistDetail(playlistId)
            if (topDetail != null && topDetail.songs.isNotEmpty()) {
                return@withContext topDetail
            }
        }

        val creds = getAuthCredentials()
        val numericDissId = playlistId.filter { it.isDigit() }.toLongOrNull() ?: 0L

        // 1. 现代化 uniform_get_Dissinfo RPC 解析（针对现代创建的歌单与达人歌单，无 check privacy error）
        if (numericDissId > 0L) {
            try {
                val reqPayload = JSONObject().apply {
                    put("req_0", JSONObject().apply {
                        put("module", "music.srfDissInfo.aiDissInfo")
                        put("method", "uniform_get_Dissinfo")
                        put("param", JSONObject().apply {
                            put("disstid", numericDissId)
                            put("enc_host_uin", "")
                            put("tag", 1)
                            put("userinfo", 1)
                            put("song_begin", 0)
                            put("song_num", 100)
                        })
                    })
                    put("comm", JSONObject().apply {
                        put("g_tk", creds.gtk)
                        put("uin", creds.uin.ifBlank { "0" })
                        put("format", "json")
                        put("inCharset", "utf-8")
                        put("outCharset", "utf-8")
                        put("notice", 0)
                        put("platform", "h5")
                        put("needNewCode", 1)
                    })
                }
                val root = rpc(reqPayload.toString(), creds = if (creds.isLoggedIn) creds else null, platform = "h5")
                val req0 = root?.optJSONObject("req_0")
                val code = req0?.optInt("code", -1) ?: -1
                val data = req0?.optJSONObject("data")
                val subcode = data?.optInt("subcode", -1) ?: -1

                if (code == 0 && (subcode == 0 || subcode == -1) && data != null) {
                    val dirinfo = data.optJSONObject("dirinfo")
                    val songlist = data.optJSONArray("songlist")
                    if (dirinfo != null && songlist != null && songlist.length() > 0) {
                        val dissname = dirinfo.optString("title").ifBlank { "QQ音乐精选歌单" }
                        val logo = dirinfo.optString("picurl")
                        val desc = dirinfo.optString("desc")
                        val creator = dirinfo.optString("host_nick")
                            .ifBlank { dirinfo.optJSONObject("creator")?.optString("name").orEmpty() }
                        val totalCount = dirinfo.optInt("songnum").takeIf { it > 0 } ?: songlist.length()
                        val listenNum = dirinfo.optLong("listennum").takeIf { it > 0 }

                        val songs = mutableListOf<Song>()
                        for (i in 0 until songlist.length()) {
                            val item = songlist.getJSONObject(i)
                            val songMid = item.optString("mid").ifBlank { item.optString("songmid") }
                            if (songMid.isBlank()) continue

                            val rawName = item.optString("name").ifBlank { item.optString("title") }.ifBlank { item.optString("songname") }
                            val songName = rawName.replace("<em>", "").replace("</em>", "").trim()
                            if (songName.isBlank()) continue

                            val albumObj = item.optJSONObject("album")
                            val albumMid = albumObj?.optString("mid") ?: item.optString("albummid")
                            val rawAlbumName = albumObj?.optString("name") ?: item.optString("albumname")
                            val albumName = (rawAlbumName ?: "QQ音乐单曲").replace("<em>", "").replace("</em>", "").trim()

                            val durationSec = item.optLong("interval", 0L)
                            val durationMs = if (durationSec > 0L) durationSec * 1000L else item.optLong("duration", 0L)

                            val singers = item.optJSONArray("singer")
                            val artistName = buildString {
                                if (singers != null) {
                                    for (s in 0 until singers.length()) {
                                        if (s > 0) append(" / ")
                                        val sName = singers.getJSONObject(s).optString("name")
                                            .replace("<em>", "").replace("</em>", "").trim()
                                        append(sName)
                                    }
                                }
                            }.ifBlank { "未知歌手" }

                            val coverUrl = if (!albumMid.isNullOrBlank() && albumMid != "00000000000000") {
                                "https://y.gtimg.cn/music/photo_new/T002R300x300M000$albumMid.jpg"
                            } else logo.takeIf { it.isNotBlank() }

                            val fakeId = -Math.abs(("qq_diss_${playlistId}_${songMid}").hashCode().toLong()).coerceAtLeast(1L)
                            val fileObj = item.optJSONObject("file")
                            val mediaMid = fileObj?.optString("media_mid").orEmpty()
                            val isFree = isFreeSong(item)
                            val sourcePath = buildString {
                                append("online://qq/$songMid")
                                val queryParams = mutableListOf<String>()
                                if (mediaMid.isNotBlank()) queryParams.add("media_mid=$mediaMid")
                                if (isFree) queryParams.add("free=1") else queryParams.add("vip=1")
                                if (queryParams.isNotEmpty()) {
                                    append("?").append(queryParams.joinToString("&"))
                                }
                            }
                            if (mediaMid.isNotBlank()) {
                                synchronized(mediaMidCache) { mediaMidCache.put(songMid, mediaMid) }
                            }
                            songs.add(
                                Song(
                                    id = fakeId,
                                    title = songName,
                                    artist = artistName,
                                    album = "$albumName · [QQ音乐]",
                                    durationMs = durationMs,
                                    uri = Uri.parse("https://y.qq.com/n/ryqq/songDetail/$songMid"),
                                    albumArtUri = coverUrl?.let { Uri.parse(it) },
                                    sourcePath = sourcePath,
                                )
                            )
                        }

                        if (songs.isNotEmpty()) {
                            Log.d(TAG, "QQMusic [PlaylistDetail] loaded via uniform_get_Dissinfo id=$playlistId count=${songs.size}")
                            return@withContext OnlinePlaylistDetail(
                                playlist = OnlinePlaylist(
                                    id = playlistId,
                                    platform = OnlinePlatform.QQ,
                                    title = dissname,
                                    coverUrl = logo,
                                    description = desc,
                                    trackCount = totalCount,
                                    creator = creator.takeIf { it.isNotBlank() },
                                    playCount = listenNum,
                                ),
                                songs = songs,
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "QQMusic [PlaylistDetail] uniform_get_Dissinfo failed: ${e.message}, falling back to legacy")
            }
        }

        // 2. 备用兜底：旧版 fcg_ucc_getcdinfo_byids_cp 接口
        try {
            val url = "https://c.y.qq.com/qzone/fcg-bin/fcg_ucc_getcdinfo_byids_cp.fcg?type=1&json=1&utf8=1&onlysong=0&disstid=$playlistId&format=json&inCharset=utf8&outCharset=utf-8&new_format=1"
            val requestBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Referer", REFERER)

            if (creds.cookieHeader.isNotBlank()) {
                requestBuilder.header("Cookie", creds.cookieHeader)
            }

            client.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val bodyStr = response.body?.string().orEmpty()
                val root = JSONObject(bodyStr)
                val cdlist = root.optJSONArray("cdlist") ?: return@withContext null
                if (cdlist.length() == 0) return@withContext null
                val cd = cdlist.getJSONObject(0)

                val dissname = cd.optString("dissname").ifBlank { "QQ音乐精选歌单" }
                val logo = cd.optString("logo")
                val desc = cd.optString("desc")
                val songlist = cd.optJSONArray("songlist") ?: return@withContext null

                val songs = mutableListOf<Song>()
                for (i in 0 until songlist.length()) {
                    val data = songlist.getJSONObject(i)
                    val songMid = data.optString("mid").ifBlank { data.optString("songmid") }
                    if (songMid.isBlank()) continue

                    val songName = data.optString("name").ifBlank { data.optString("songname") }.trim()
                    val albumMid = data.optJSONObject("album")?.optString("mid") ?: data.optString("albummid")
                    val durationSec = data.optLong("interval", 0L)

                    val singers = data.optJSONArray("singer")
                    val artistName = buildString {
                        if (singers != null) {
                            for (s in 0 until singers.length()) {
                                if (s > 0) append(" / ")
                                append(singers.getJSONObject(s).optString("name"))
                            }
                        }
                    }.ifBlank { "未知歌手" }

                    val coverUrl = if (albumMid.isNotBlank()) {
                        "https://y.gtimg.cn/music/photo_new/T002R300x300M000$albumMid.jpg"
                    } else logo.takeIf { it.isNotBlank() }

                    val fakeId = -Math.abs(("qq_diss_${playlistId}_${songMid}").hashCode().toLong()).coerceAtLeast(1L)
                    val mediaMid = data.optString("media_mid")
                        .ifBlank { data.optJSONObject("file")?.optString("media_mid").orEmpty() }
                    val isFree = isFreeSong(data)
                    val sourcePath = buildString {
                        append("online://qq/$songMid")
                        val queryParams = mutableListOf<String>()
                        if (mediaMid.isNotBlank()) queryParams.add("media_mid=$mediaMid")
                        if (isFree) queryParams.add("free=1") else queryParams.add("vip=1")
                        if (queryParams.isNotEmpty()) {
                            append("?").append(queryParams.joinToString("&"))
                        }
                    }
                    if (mediaMid.isNotBlank()) {
                        synchronized(mediaMidCache) { mediaMidCache.put(songMid, mediaMid) }
                    }
                    songs.add(
                        Song(
                            id = fakeId,
                            title = songName,
                            artist = artistName,
                            album = "$dissname · [QQ音乐]",
                            durationMs = durationSec * 1000L,
                            uri = Uri.parse("https://y.qq.com/n/ryqq/songDetail/$songMid"),
                            albumArtUri = coverUrl?.let { Uri.parse(it) },
                            sourcePath = sourcePath,
                        )
                    )
                }

                OnlinePlaylistDetail(
                    playlist = OnlinePlaylist(
                        id = playlistId,
                        platform = OnlinePlatform.QQ,
                        title = dissname,
                        coverUrl = logo,
                        description = desc,
                        trackCount = songs.size,
                    ),
                    songs = songs,
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Fetch QQMusic diss playlist detail failed: ${e.message}")
            null
        }
    }


    private fun md5Hex(input: String): String = LegacyQQSignProvider.md5Hex(input)

    private fun qqSign(data: String): String = signProvider.sign(data)

    fun buildFilename(mediaMid: String, quality: String): String {
        return when (quality.uppercase()) {
            "SQ" -> "C600$mediaMid.m4a"
            "HQ" -> "M800$mediaMid.mp3"
            "LQ" -> "M500$mediaMid.mp3"
            else -> "M500$mediaMid.mp3"
        }
    }

    private suspend fun resolveViaVkey(cleanSongMid: String, mediaMidHint: String? = null, caller: String = "PLAYBACK"): QQResolveResult {
        val auth = getAuthContext()
        val guid = auth.guid
        val uin = auth.uinOrZero
        val loginFlag = auth.loginFlag

        val authKeyType = when {
            !auth.cookiesMap["qm_keyst"].isNullOrBlank() -> "qm_keyst"
            !auth.cookiesMap["qqmusic_key"].isNullOrBlank() -> "qqmusic_key"
            !auth.cookiesMap["musickey"].isNullOrBlank() -> "musickey"
            !auth.cookiesMap["psrf_musickey"].isNullOrBlank() -> "psrf_musickey"
            !auth.cookiesMap["psrf_qqaccess_token"].isNullOrBlank() -> "psrf_qqaccess_token"
            !auth.cookiesMap["p_skey"].isNullOrBlank() -> "p_skey"
            !auth.cookiesMap["skey"].isNullOrBlank() -> "skey"
            else -> "NONE"
        }
        val authKeyPresent = !auth.authKey.isNullOrBlank()
        QQLoginDiagnostics.logVkeyAuthContext(
            loggedIn = auth.loggedIn,
            loginFlag = auth.loginFlag,
            uinPresent = !auth.uin.isNullOrBlank() && auth.uin != "0",
            musicIdPresent = !auth.musicId.isNullOrBlank(),
            authKeySource = authKeyType,
            authKeyPresent = authKeyPresent,
            cookieCount = auth.cookiesMap.size,
            authContextState = auth.authenticationState.name
        )

        // 解析真实底层音频物理文件 mediaMid：优先使用传参 Hint，其次查询缓存/单曲详情，若最终仍缺失则安全 fallback 至 cleanSongMid
        val discoveredMediaMid = mediaMidHint?.takeIf { it.isNotBlank() } ?: fetchMediaMid(cleanSongMid)
        val (mediaMid, mediaMidSource) = when {
            !mediaMidHint.isNullOrBlank() -> mediaMidHint to "HINT"
            !discoveredMediaMid.isNullOrBlank() -> discoveredMediaMid to "FETCHED"
            else -> {
                val fallbackMsg = "[QQVKey] mediaMid missing for songMid=$cleanSongMid, fallback to songMid (mediaMidSource=SONG_MID_FALLBACK)"
                Log.w("QQMusicVkey", fallbackMsg)
                try { AppLogCollector.append("QQMusicVkey", fallbackMsg) } catch (_: Throwable) {}
                cleanSongMid to "SONG_MID_FALLBACK"
            }
        }
        val mediaLog = "[QQVKey] mediaMid resolved: mediaMid=$mediaMid, mediaMidSource=$mediaMidSource for cleanSongMid=$cleanSongMid"
        Log.i("QQMusicVkey", mediaLog)
        try { AppLogCollector.append("QQMusicVkey", mediaLog) } catch (_: Throwable) {}

        val candidates = listOf(
            buildFilename(mediaMid, "SQ") to "SQ",
            buildFilename(mediaMid, "HQ") to "HQ",
            buildFilename(mediaMid, "LQ") to "LQ"
        )

        var lastAuthResultCode: Int? = null

        for ((filename, qualityLabel) in candidates) {
            val reqMsg = "[QQSource][VKEY_REQUEST] caller=$caller, songMid=$cleanSongMid, mediaMid=$mediaMid, mediaMidSource=$mediaMidSource, filename=$filename, quality=$qualityLabel, authState=${auth.authenticationState}, loginFlag=$loginFlag, sessionId=${auth.authSessionId}"
            Log.d("QQMusicVkey", reqMsg)
            try { AppLogCollector.append("QQMusicVkey", reqMsg) } catch (_: Throwable) {}

            val paramObj = JSONObject().apply {
                put("filename", org.json.JSONArray().apply { put(filename) })
                put("guid", guid)
                put("songmid", org.json.JSONArray().apply { put(cleanSongMid) })
                put("songtype", org.json.JSONArray().apply { put(0) })
                put("uin", uin)
                put("loginflag", loginFlag)
                put("platform", "20")
            }

            val req0Obj = JSONObject().apply {
                put("module", "vkey.GetVkeyServer")
                put("method", "CgiGetVkey")
                put("param", paramObj)
            }

            val commObj = JSONObject().apply {
                put("uin", uin)
                put("format", "json")
                put("ct", 19)
                put("cv", 0)
                // 登录态强化透传：仅携带专用的 App authKey (qm_keyst ?: qqmusic_key ?: musickey 等) 作为 authst 认证凭据；Web 端 p_skey 走 HTTP Cookie 请求头，坚决不向 authst 错传 p_skey
                val appAuthKey = auth.cookiesMap["qm_keyst"]
                    ?: auth.cookiesMap["qqmusic_key"]
                    ?: auth.cookiesMap["musickey"]
                    ?: auth.cookiesMap["psrf_musickey"]
                val authstPresent = !appAuthKey.isNullOrBlank()
                val authstLength = appAuthKey?.length ?: 0
                QQLoginDiagnostics.logVkeyRequestAuth(authstPresent, authstLength)
                if (authstPresent) {
                    put("authst", appAuthKey)
                }
                if (auth.gTk > 0L) {
                    put("g_tk", auth.gTk)
                }
            }


            val reqPayloadObj = JSONObject().apply {
                put("req_0", req0Obj)
                put("comm", commObj)
            }

            val reqPayload = reqPayloadObj.toString()
            val sign = signProvider.sign(reqPayload)
            val gTkParam = if (auth.gTk > 0L) "&g_tk=${auth.gTk}" else ""
            val url = "https://u.y.qq.com/cgi-bin/musicu.fcg?sign=$sign$gTkParam&data=${URLEncoder.encode(reqPayload, "UTF-8")}"

            val requestBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Referer", REFERER)

            if (auth.cookieHeader.isNotBlank()) {
                requestBuilder.header("Cookie", auth.cookieHeader)
            }

            try {
                val callResult: QQResolveResult? = client.newCall(requestBuilder.build()).execute().use { response ->
                    val httpCode = response.code
                    if (!response.isSuccessful) {
                        val failMsg = "[QQVKey][HTTP_ERR] caller=$caller filename=$filename httpCode=$httpCode"
                        Log.w("QQMusicVkey", failMsg)
                        try { AppLogCollector.append("QQMusicVkey", failMsg) } catch (_: Throwable) {}
                        return@use QQResolveResult.TemporaryFailure("HTTP $httpCode")
                    }
                    val body = response.body?.string().orEmpty()
                    val root = JSONObject(body)
                    val req0 = root.optJSONObject("req_0")
                    val req0Code = req0?.optInt("code", -1) ?: -1

                    // 核心防御：若返回 104009 invalidq，判定为客户端认证上下文拒绝，立即终止循环，防止盲目轰炸
                    if (req0Code == 104009) {
                        val errLog = "[QQVKey] caller=$caller songMid=$cleanSongMid mediaMid=$mediaMid filename=$filename httpCode=$httpCode req0Code=104009 msg=invalidq (auth context rejected, breaking loop)"
                        Log.w("QQMusicVkey", errLog)
                        try { AppLogCollector.append("QQMusicVkey", errLog) } catch (_: Throwable) {}
                        return@use QQResolveResult.InvalidRequest(104009, "客户端认证被拒(104009 invalidq)")
                    }

                    if (req0Code != 0) {
                        val errLog = "[QQVKey] caller=$caller songMid=$cleanSongMid mediaMid=$mediaMid filename=$filename req0Code=$req0Code"
                        Log.w("QQMusicVkey", errLog)
                        try { AppLogCollector.append("QQMusicVkey", errLog) } catch (_: Throwable) {}
                        return@use QQResolveResult.TemporaryFailure("QQMusic RPC error: $req0Code")
                    }

                    val data = req0?.optJSONObject("data")
                    val sipArr = data?.optJSONArray("sip")
                    val midurlinfo = data?.optJSONArray("midurlinfo")?.optJSONObject(0)
                    val purl = midurlinfo?.optString("purl").orEmpty()
                    val result = midurlinfo?.optInt("result", -999) ?: -999
                    val subcode = midurlinfo?.optInt("subcode", -999) ?: -999
                    val hasVkey = !midurlinfo?.optString("vkey").isNullOrBlank()

                    val vkeyResultLog = "[QQSource][VKEY_RESULT] caller=$caller, songMid=$cleanSongMid, mediaMid=$mediaMid, mediaMidSource=$mediaMidSource, filename=$filename, req0Code=$req0Code, purlPresent=${purl.isNotBlank()}, result=$result, subcode=$subcode, hasVkey=$hasVkey, sipCount=${sipArr?.length() ?: 0}"
                    Log.i("QQMusicVkey", vkeyResultLog)
                    try { AppLogCollector.append("QQMusicVkey", vkeyResultLog) } catch (_: Throwable) {}

                    // 脱敏安全结构化诊断日志：脱敏输出，严禁泄露完整 Cookie、Token 与凭证
                    val maskedUin = when {
                        auth.uin.isNullOrBlank() || auth.uin == "0" -> "none/0"
                        auth.uin.length <= 4 -> "****"
                        else -> "${auth.uin.take(3)}****${auth.uin.takeLast(2)}"
                    }
                    val detailLog = "[QQVKey] caller=$caller songMid=$cleanSongMid mediaMid=$mediaMid quality=$qualityLabel filename=$filename authState=${auth.authenticationState} uinPresent=${!auth.uin.isNullOrBlank() && auth.uin != "0"} uinMasked=$maskedUin cookiePresent=${auth.cookieHeader.isNotBlank()} loginFlag=$loginFlag httpCode=$httpCode req0Code=$req0Code result=$result subcode=$subcode sipCount=${sipArr?.length() ?: 0} purlPresent=${purl.isNotBlank()} hasVkey=$hasVkey"
                    Log.d("QQMusicVkey", detailLog)
                    try { AppLogCollector.append("QQMusicVkey", detailLog) } catch (_: Throwable) {}

                    // 104003：明确界定为权限/鉴权受限(AUTH_OR_PERMISSION_RESTRICTED)，触发平滑音质降级，严禁视为未登录、登出账号或全局无源
                    if (result == 104003) {
                        lastAuthResultCode = 104003
                        val downgradeMsg = "[QQVKey][AUTH_OR_PERMISSION_RESTRICTED] caller=$caller, songMid=$cleanSongMid, mediaMid=$mediaMid, quality=$qualityLabel restricted (result=104003), attempting downgrade..."
                        Log.i("QQMusicVkey", downgradeMsg)
                        try { AppLogCollector.append("QQMusicVkey", downgradeMsg) } catch (_: Throwable) {}
                        return@use null
                    }

                    if (purl.isNotBlank() && sipArr != null && sipArr.length() > 0) {
                        val cleanPurl = purl.removePrefix("/")
                        for (s in 0 until sipArr.length()) {
                            val rawSip = sipArr.optString(s)
                            if (rawSip.isBlank()) continue
                            val normalizedSip = if (rawSip.endsWith("/")) rawSip else "$rawSip/"
                            val candidateBase = if (cleanPurl.startsWith("http")) cleanPurl else "$normalizedSip$cleanPurl"
                            // 优先升级为 HTTPS 协议，保障主流网络环境安全直连
                            val candidateUrl = if (candidateBase.startsWith("http://")) {
                                candidateBase.replaceFirst("http://", "https://")
                            } else {
                                candidateBase
                            }
                            if (candidateUrl.startsWith("http")) {
                                val candidateDomain = candidateUrl.substringBefore("?")
                                val hitMsg = "[QQSource][PLAYABLE_URL] caller=$caller, songMid=$cleanSongMid, mediaMid=$mediaMid, filename=$filename, sipIndex=$s, candidateDomain=$candidateDomain, scheme=${candidateUrl.substringBefore(":")}"
                                Log.i("QQMusicVkey", hitMsg)
                                try { AppLogCollector.append("QQMusicVkey", hitMsg) } catch (_: Throwable) {}
                                return@use QQResolveResult.Success(
                                    ResolvedStream(
                                        url = candidateUrl,
                                        headers = emptyMap(), // 音频直链无需额外追加网页端 Referer，防止触发防盗链 403
                                        quality = qualityLabel,
                                    )
                                )
                            }
                        }
                    } else {
                        Log.w("QQMusicVkey", "[QQVKey] caller=$caller filename=$filename purl is empty, result=$result, subcode=$subcode")
                    }
                    null
                }

                if (callResult is QQResolveResult.Success) {
                    return callResult
                }
                if (callResult is QQResolveResult.InvalidRequest) {
                    return callResult
                }
            } catch (e: Exception) {
                val exLog = "[QQVKey][EXCEPTION] caller=$caller filename=$filename err=${e.message}"
                Log.w("QQMusicVkey", exLog, e)
                try { AppLogCollector.append("QQMusicVkey", exLog) } catch (_: Throwable) {}
            }
        }

        if (lastAuthResultCode == 104003) {
            return QQResolveResult.PermissionDenied("当前曲目无对应音质播放权限或账号权限受限(104003)", 104003)
        }

        val failureCause = when {
            cleanSongMid.startsWith("-") || (cleanSongMid.all { it.isDigit() } && cleanSongMid.length < 8) -> ResolveFailureCause.CORRUPTED_SONG_MID
            discoveredMediaMid.isNullOrBlank() && mediaMidHint.isNullOrBlank() -> ResolveFailureCause.MEDIA_MID_MISSING
            else -> ResolveFailureCause.VKEY_EMPTY_PURL
        }
        val detailedReason = when (failureCause) {
            ResolveFailureCause.CORRUPTED_SONG_MID -> "QQ音乐歌曲标识异常(CORRUPTED_SONG_MID: $cleanSongMid)"
            ResolveFailureCause.MEDIA_MID_MISSING -> "QQ音乐媒体资源标识缺失且回退未命中(MEDIA_MID_MISSING: $cleanSongMid)"
            ResolveFailureCause.VKEY_EMPTY_PURL -> "QQ音乐所有候选音质VKey均返回空地址(VKEY_EMPTY_PURL: $cleanSongMid)"
            else -> "All VKey candidates returned empty purl"
        }
        return QQResolveResult.TemporaryFailure(detailedReason, failureCause = failureCause)
    }

    data class VKeyCandidateDiagnosis(
        val quality: String,
        val filename: String,
        val httpCode: Int,
        val req0Code: Int,
        val result: Int,
        val subcode: Int,
        val sipCount: Int,
        val purlPresent: Boolean,
        val hasVkey: Boolean,
        val purlUrl: String? = null,
    )

    data class QQPlaybackDiagnosis(
        val songMid: String,
        val mediaMid: String?,
        val mediaMidSource: String,
        val authState: String,
        val uinPresent: Boolean,
        val guidPresent: Boolean,
        val authKeySource: String,
        val authKeyPresent: Boolean,
        val authstPresent: Boolean,
        val sq: VKeyCandidateDiagnosis?,
        val hq: VKeyCandidateDiagnosis?,
        val lq: VKeyCandidateDiagnosis?,
        val diagnosis: String,
        val playableUrl: String? = null,
    )

    /**
     * 仅用于开发调试与排查的 QQ 播放诊断接口。
     * 完整输出曲目解析全链路各阶段状态，准确识别根因。
     */
    suspend fun diagnoseQQPlayback(songMid: String): QQPlaybackDiagnosis = withContext(Dispatchers.IO) {
        val cleanSongMid = songMid.trim().removePrefix("online://qq/").substringBefore("?").substringBefore("/")
        val auth = getAuthContext()
        val authKeyType = when {
            !auth.cookiesMap["qm_keyst"].isNullOrBlank() -> "qm_keyst"
            !auth.cookiesMap["qqmusic_key"].isNullOrBlank() -> "qqmusic_key"
            !auth.cookiesMap["musickey"].isNullOrBlank() -> "musickey"
            !auth.cookiesMap["psrf_musickey"].isNullOrBlank() -> "psrf_musickey"
            !auth.cookiesMap["psrf_qqaccess_token"].isNullOrBlank() -> "psrf_qqaccess_token"
            !auth.cookiesMap["p_skey"].isNullOrBlank() -> "p_skey"
            !auth.cookiesMap["skey"].isNullOrBlank() -> "skey"
            else -> "NONE"
        }
        val appAuthKey = auth.cookiesMap["qm_keyst"]
            ?: auth.cookiesMap["qqmusic_key"]
            ?: auth.cookiesMap["musickey"]
            ?: auth.cookiesMap["psrf_musickey"]

        val mediaResult = fetchMediaMidDetailed(cleanSongMid)
        val (mediaMid, mediaMidSource) = when {
            !mediaResult.mediaMid.isNullOrBlank() -> mediaResult.mediaMid to "FETCHED"
            else -> cleanSongMid to "SONG_MID_FALLBACK"
        }

        var sqDiag: VKeyCandidateDiagnosis? = null
        var hqDiag: VKeyCandidateDiagnosis? = null
        var lqDiag: VKeyCandidateDiagnosis? = null
        var hitPlayableUrl: String? = null

        val qualities = listOf("SQ", "HQ", "LQ")
        for (q in qualities) {
            val filename = buildFilename(mediaMid, q)
            val paramObj = JSONObject().apply {
                put("filename", org.json.JSONArray().apply { put(filename) })
                put("guid", auth.guid)
                put("songmid", org.json.JSONArray().apply { put(cleanSongMid) })
                put("songtype", org.json.JSONArray().apply { put(0) })
                put("uin", auth.uinOrZero)
                put("loginflag", auth.loginFlag)
                put("platform", "20")
            }
            val req0Obj = JSONObject().apply {
                put("module", "vkey.GetVkeyServer")
                put("method", "CgiGetVkey")
                put("param", paramObj)
            }
            val commObj = JSONObject().apply {
                put("uin", auth.uinOrZero)
                put("format", "json")
                put("ct", 19)
                put("cv", 0)
                if (!appAuthKey.isNullOrBlank()) {
                    put("authst", appAuthKey)
                }
                if (auth.gTk > 0L) {
                    put("g_tk", auth.gTk)
                }
            }
            val reqPayload = JSONObject().apply {
                put("req_0", req0Obj)
                put("comm", commObj)
            }.toString()

            val sign = signProvider.sign(reqPayload)
            val gTkParam = if (auth.gTk > 0L) "&g_tk=${auth.gTk}" else ""
            val url = "https://u.y.qq.com/cgi-bin/musicu.fcg?sign=$sign$gTkParam&data=${URLEncoder.encode(reqPayload, "UTF-8")}"
            val requestBuilder = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Referer", REFERER)
            if (auth.cookieHeader.isNotBlank()) {
                requestBuilder.header("Cookie", auth.cookieHeader)
            }

            try {
                client.newCall(requestBuilder.build()).execute().use { response ->
                    val httpCode = response.code
                    val body = response.body?.string().orEmpty()
                    val root = JSONObject(body)
                    val req0 = root.optJSONObject("req_0")
                    val req0Code = req0?.optInt("code", -1) ?: -1
                    val data = req0?.optJSONObject("data")
                    val sipArr = data?.optJSONArray("sip")
                    val midurlinfo = data?.optJSONArray("midurlinfo")?.optJSONObject(0)
                    val purl = midurlinfo?.optString("purl").orEmpty()
                    val result = midurlinfo?.optInt("result", -999) ?: -999
                    val subcode = midurlinfo?.optInt("subcode", -999) ?: -999
                    val hasVkey = !midurlinfo?.optString("vkey").isNullOrBlank()

                    var purlUrl: String? = null
                    if (purl.isNotBlank() && sipArr != null && sipArr.length() > 0) {
                        val sip = sipArr.optString(0)
                        val sep = if (sip.endsWith("/")) "" else "/"
                        purlUrl = "$sip$sep${purl.removePrefix("/")}"
                        if (hitPlayableUrl == null) {
                            hitPlayableUrl = purlUrl
                        }
                    }

                    val candidateDiag = VKeyCandidateDiagnosis(
                        quality = q,
                        filename = filename,
                        httpCode = httpCode,
                        req0Code = req0Code,
                        result = result,
                        subcode = subcode,
                        sipCount = sipArr?.length() ?: 0,
                        purlPresent = purl.isNotBlank(),
                        hasVkey = hasVkey,
                        purlUrl = purlUrl,
                    )
                    when (q) {
                        "SQ" -> sqDiag = candidateDiag
                        "HQ" -> hqDiag = candidateDiag
                        "LQ" -> lqDiag = candidateDiag
                    }
                }
            } catch (e: Exception) {
                val candidateDiag = VKeyCandidateDiagnosis(
                    quality = q,
                    filename = filename,
                    httpCode = -1,
                    req0Code = -1,
                    result = -1,
                    subcode = -1,
                    sipCount = 0,
                    purlPresent = false,
                    hasVkey = false,
                    purlUrl = null,
                )
                when (q) {
                    "SQ" -> sqDiag = candidateDiag
                    "HQ" -> hqDiag = candidateDiag
                    "LQ" -> lqDiag = candidateDiag
                }
            }
        }

        val finalDiagnosis = when {
            cleanSongMid.startsWith("-") -> "CORRUPTED_SONG_MID"
            mediaResult.mediaMid.isNullOrBlank() -> "MEDIA_MID_MISSING"
            hitPlayableUrl != null -> "PLAYABLE"
            sqDiag?.result == 104003 && hqDiag?.result == 104003 && lqDiag?.result == 104003 -> "PERMISSION_RESTRICTED_104003"
            sqDiag?.req0Code == 104009 -> "INVALIDQ_104009"
            else -> "ALL_VKEY_EMPTY_PURL"
        }

        QQPlaybackDiagnosis(
            songMid = cleanSongMid,
            mediaMid = mediaResult.mediaMid,
            mediaMidSource = mediaMidSource,
            authState = auth.authenticationState.name,
            uinPresent = !auth.uin.isNullOrBlank() && auth.uin != "0",
            guidPresent = auth.guid.isNotBlank(),
            authKeySource = authKeyType,
            authKeyPresent = !auth.authKey.isNullOrBlank(),
            authstPresent = !appAuthKey.isNullOrBlank(),
            sq = sqDiag,
            hq = hqDiag,
            lq = lqDiag,
            diagnosis = finalDiagnosis,
            playableUrl = hitPlayableUrl,
        )
    }
}

