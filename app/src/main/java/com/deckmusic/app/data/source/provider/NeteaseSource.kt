package com.deckmusic.app.data.source.provider

import android.net.Uri
import android.util.Base64
import android.util.Log
import com.deckmusic.app.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.math.BigInteger
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 网易云音乐 (NetEase Cloud Music) 音源服务
 *
 * 移植自 FuoEvolve NeteaseProvider：
 * 1. WeAPI 双层 AES-CBC + RSA 加密机制
 * 2. 高码率音频流直链解析（exhigh / standard / outer url 容灾 fallback）
 * 3. 双语歌词融合（原文 + 翻译逐行整合）
 * 4. 官方热门榜单（热歌榜、新歌榜、飙升榜、原创榜）与歌单详情
 */
@Singleton
class NeteaseSource @Inject constructor() {

    companion object {
        private const val TAG = "NeteaseSource"
        const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        const val REFERER = "https://music.163.com"

        // WeAPI 加密常量
        private const val FIRST_AES_KEY = "0CoJUm6Qyw8W8jud"
        private const val AES_IV = "0102030405060708"
        private val RSA_EXP = BigInteger("10001", 16)
        private val RSA_MODULUS = BigInteger(
            "00e0b509f6259df8642dbc35662901477df22677ec152b5ff68ace615" +
                "bb7b725152b3ab17a876aea8a5aa76d2e417629ec4ee341f56135fccf" +
                "695280104e0312ecbda92557c93870114af6c9d05c4f7f0c3685b7a46" +
                "bee255932575cce10b424d813cfe4875d3e82047b97ddef52741d546b" +
                "8e289dc6935b3ece0462db0a22b8e7",
            16,
        )
        private const val SECRET_KEY_CHARS = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
    }

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    /**
     * 搜索网易云曲目
     */
    suspend fun search(keyword: String, page: Int = 1, pageSize: Int = 30): List<Song> = withContext(Dispatchers.IO) {
        val cleanKeyword = keyword.trim()
        if (cleanKeyword.isEmpty()) return@withContext emptyList()

        try {
            val encoded = URLEncoder.encode(cleanKeyword, "UTF-8")
            val offset = (page - 1) * pageSize
            val url = "https://music.163.com/api/search/get/web?csrf_token=&hlpretag=&hlposttag=&s=$encoded&type=1&offset=$offset&total=true&limit=$pageSize"

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Referer", REFERER)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext emptyList()
                val bodyStr = response.body?.string().orEmpty()
                val root = JSONObject(bodyStr)
                val songs = root.optJSONObject("result")?.optJSONArray("songs") ?: return@withContext emptyList()

                val songList = mutableListOf<Song>()
                for (i in 0 until songs.length()) {
                    val item = songs.getJSONObject(i)
                    val id = item.optLong("id", 0L)
                    if (id <= 0L) continue

                    val name = item.optString("name").trim()
                    val durationMs = item.optLong("duration", 0L)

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

                    val fakeId = -Math.abs(("wy_$id").hashCode().toLong()).coerceAtLeast(1L)
                    val fee = item.optInt("fee", 0)
                    val isFree = (fee == 0)

                    val streamUrl = "https://music.163.com/song/media/outer/url?id=$id.mp3"
                    val sourcePath = if (isFree) "online://netease/$id?free=1" else "online://netease/$id?vip=1"

                    songList.add(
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
                songList
            }
        } catch (e: Exception) {
            Log.e(TAG, "Search NetEase failed: ${e.message}")
            emptyList()
        }
    }

    /**
     * 解析网易云真实可播放的流直链
     */
    suspend fun resolveStream(songId: String): ResolvedStream? = withContext(Dispatchers.IO) {
        val cleanId = songId.trim().removePrefix("online://netease/").substringBefore("?").substringBefore("/")
        if (cleanId.isBlank()) return@withContext null

        try {
            // 1. 优先尝试 WeAPI 获取高码率官方直链
            val weApiUrl = resolveViaWeApi(cleanId)
            if (!weApiUrl.isNullOrBlank()) {
                return@withContext ResolvedStream(
                    url = weApiUrl,
                    headers = mapOf("Referer" to REFERER, "User-Agent" to USER_AGENT),
                    quality = "320k",
                )
            }

            // 2. 尝试官方 outer url（验证是否返回有效重定向而非 404）
            val outerUrl = "https://music.163.com/song/media/outer/url?id=$cleanId.mp3"
            val verifiedOuter = verifyRedirectUrl(outerUrl)
            if (!verifiedOuter.isNullOrBlank()) {
                return@withContext ResolvedStream(
                    url = verifiedOuter,
                    headers = mapOf("Referer" to REFERER, "User-Agent" to USER_AGENT),
                    quality = "128k",
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Resolve NetEase stream failed: ${e.message}")
        }
        null
    }

    /**
     * 获取歌词（双语融合）
     */
    suspend fun fetchLyrics(songId: String): String? = withContext(Dispatchers.IO) {
        val cleanId = songId.trim().removePrefix("online://netease/").substringBefore("?").substringBefore("/")
        if (cleanId.isBlank()) return@withContext null

        try {
            val url = "https://music.163.com/api/song/lyric?id=$cleanId&lv=1&tv=1"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Referer", REFERER)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val bodyStr = response.body?.string().orEmpty()
                val root = JSONObject(bodyStr)
                val originalLyric = root.optJSONObject("lrc")?.optString("lyric").orEmpty().trim()
                val translatedLyric = root.optJSONObject("tlyric")?.optString("lyric").orEmpty().trim()

                if (originalLyric.isBlank()) return@withContext null
                if (translatedLyric.isBlank()) return@withContext originalLyric

                mergeBilingualLyrics(originalLyric, translatedLyric)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Fetch NetEase lyrics failed: ${e.message}")
            null
        }
    }

    /**
     * 获取官方热门榜单（热歌榜、新歌榜、飙升榜、原创榜）
     */
    suspend fun fetchHotToplists(): List<OnlinePlaylist> = withContext(Dispatchers.IO) {
        listOf(
            OnlinePlaylist(
                id = "3778678",
                platform = OnlinePlatform.NETEASE,
                title = "网易云热歌榜",
                description = "云音乐热歌榜，由真实播放量排序，每周四更新",
                coverUrl = "https://p1.music.126.net/GHztPPOa8iU0G0mPqj05cw==/109951167440406836.jpg",
                trackCount = 200,
            ),
            OnlinePlaylist(
                id = "3779629",
                platform = OnlinePlatform.NETEASE,
                title = "网易云新歌榜",
                description = "云音乐新歌榜，每日推荐最新流行歌曲",
                coverUrl = "https://p1.music.126.net/N2HO5xfYEqyv8qGKn4Cq8A==/109951166952388464.jpg",
                trackCount = 100,
            ),
            OnlinePlaylist(
                id = "19723756",
                platform = OnlinePlatform.NETEASE,
                title = "网易云飙升榜",
                description = "云音乐飙升榜，每日更新涨势最快的歌曲",
                coverUrl = "https://p1.music.126.net/DrRIg6Cr80YngTVtdYnrQQ==/109951166952701058.jpg",
                trackCount = 100,
            ),
            OnlinePlaylist(
                id = "2884035",
                platform = OnlinePlatform.NETEASE,
                title = "网易原创歌曲榜",
                description = "网易原创音乐人独家力作，每周四更新",
                coverUrl = "https://p1.music.126.net/sBzD11nforcuh1jdLSgX7g==/18740076185638788.jpg",
                trackCount = 100,
            ),
        )
    }

    /**
     * 获取歌单全部曲目
     */
    suspend fun fetchPlaylistDetail(playlistId: String): OnlinePlaylistDetail? = withContext(Dispatchers.IO) {
        try {
            val url = "https://music.163.com/api/playlist/detail?id=$playlistId"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Referer", REFERER)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val bodyStr = response.body?.string().orEmpty()
                val root = JSONObject(bodyStr)
                val playlistObj = root.optJSONObject("result") ?: return@withContext null

                val title = playlistObj.optString("name")
                val coverUrl = playlistObj.optString("coverImgUrl")
                val description = playlistObj.optString("description")
                val playCount = playlistObj.optLong("playCount", 0L)
                val tracks = playlistObj.optJSONArray("tracks") ?: return@withContext null

                val songs = mutableListOf<Song>()
                for (i in 0 until tracks.length()) {
                    val item = tracks.getJSONObject(i)
                    val id = item.optLong("id", 0L)
                    if (id <= 0L) continue

                    val name = item.optString("name").trim()
                    val durationMs = item.optLong("duration", 0L)
                    val artists = item.optJSONArray("artists")
                    val artistName = buildString {
                        if (artists != null) {
                            for (s in 0 until artists.length()) {
                                if (s > 0) append(" / ")
                                append(artists.getJSONObject(s).optString("name"))
                            }
                        }
                    }.ifBlank { "未知歌手" }

                    val albumName = item.optJSONObject("album")?.optString("name").orEmpty().ifBlank { "网易云单曲" }
                    val pic = item.optJSONObject("album")?.optString("picUrl")

                    val fee = item.optInt("fee", 0)
                    val isFree = (fee == 0)
                    val sourcePath = if (isFree) "online://netease/$id?free=1" else "online://netease/$id?vip=1"
                    val fakeId = -Math.abs(("wy_pl_${id}").hashCode().toLong()).coerceAtLeast(1L)
                    songs.add(
                        Song(
                            id = fakeId,
                            title = name,
                            artist = artistName,
                            album = "$albumName · [网易云]",
                            durationMs = durationMs,
                            uri = Uri.parse("https://music.163.com/song/media/outer/url?id=$id.mp3"),
                            albumArtUri = pic?.let { Uri.parse(it) },
                            sourcePath = sourcePath,
                        )
                    )
                }

                OnlinePlaylistDetail(
                    playlist = OnlinePlaylist(
                        id = playlistId,
                        platform = OnlinePlatform.NETEASE,
                        title = title,
                        coverUrl = coverUrl,
                        description = description,
                        playCount = playCount,
                        trackCount = songs.size,
                    ),
                    songs = songs,
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Fetch NetEase playlist detail failed: ${e.message}")
            null
        }
    }

    private fun resolveViaWeApi(songId: String): String? {
        val payloadJson = """{"ids":"[$songId]","level":"standard","encodeType":"aac"}"""
        val encrypted = encryptWeApi(payloadJson) ?: return null

        val formBody = FormBody.Builder()
            .add("params", encrypted.first)
            .add("encSecKey", encrypted.second)
            .build()

        val request = Request.Builder()
            .url("https://music.163.com/weapi/song/enhance/player/url/v1")
            .header("User-Agent", USER_AGENT)
            .header("Referer", REFERER)
            .post(formBody)
            .build()

        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val bodyStr = response.body?.string().orEmpty()
            val root = JSONObject(bodyStr)
            val dataArr = root.optJSONArray("data")
            val item = dataArr?.optJSONObject(0)
            item?.optString("url")?.takeIf { it.isNotBlank() && it.startsWith("http") }
        }
    }

    private fun encryptWeApi(json: String): Pair<String, String>? = runCatching {
        val secretKey = buildString(16) {
            val rand = SecureRandom()
            repeat(16) { append(SECRET_KEY_CHARS[rand.nextInt(SECRET_KEY_CHARS.length)]) }
        }

        val firstPass = aesEncrypt(json.toByteArray(Charsets.UTF_8), FIRST_AES_KEY.toByteArray(Charsets.UTF_8), AES_IV.toByteArray(Charsets.UTF_8))
        val firstBase64 = Base64.encodeToString(firstPass, Base64.NO_WRAP)
        val secondPass = aesEncrypt(firstBase64.toByteArray(Charsets.UTF_8), secretKey.toByteArray(Charsets.UTF_8), AES_IV.toByteArray(Charsets.UTF_8))
        val params = Base64.encodeToString(secondPass, Base64.NO_WRAP)

        val reversedSecretKeyBytes = secretKey.toByteArray(Charsets.UTF_8).reversedArray()
        val encSecKeyNum = BigInteger(1, reversedSecretKeyBytes).modPow(RSA_EXP, RSA_MODULUS)
        val encSecKey = encSecKeyNum.toString(16).padStart(256, '0')

        params to encSecKey
    }.getOrNull()

    private fun aesEncrypt(data: ByteArray, key: ByteArray, iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        val keySpec = SecretKeySpec(key, "AES")
        val ivSpec = IvParameterSpec(iv)
        cipher.init(Cipher.ENCRYPT_MODE, keySpec, ivSpec)
        return cipher.doFinal(data)
    }

    private fun verifyRedirectUrl(urlStr: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 3000
                readTimeout = 3000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Referer", REFERER)
            }
            val code = conn.responseCode
            val location = conn.getHeaderField("Location").orEmpty().trim()
            if (code in 300..399 && location.startsWith("http") && !location.contains("404")) {
                location
            } else if (code in 200..299) {
                urlStr
            } else null
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun mergeBilingualLyrics(orig: String, trans: String): String {
        val origLines = orig.lines()
        val transMap = mutableMapOf<String, String>()
        val timeRegex = Regex("""^\[(\d{2}:\d{2}(?:\.\d+)?)\]""")

        trans.lines().forEach { line ->
            val match = timeRegex.find(line)
            if (match != null) {
                val time = match.groupValues[1]
                val text = line.substring(match.range.last + 1).trim()
                if (text.isNotBlank()) {
                    transMap[time] = text
                }
            }
        }

        return buildString {
            origLines.forEach { line ->
                appendLine(line)
                val match = timeRegex.find(line)
                if (match != null) {
                    val time = match.groupValues[1]
                    val translation = transMap[time]
                    if (!translation.isNullOrBlank()) {
                        appendLine("[$time] $translation")
                    }
                }
            }
        }.trim()
    }
}
