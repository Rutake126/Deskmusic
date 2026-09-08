package com.deckmusic.app.data.cover.provider

import com.deckmusic.app.data.cover.model.CoverResult
import com.deckmusic.app.data.cover.model.CoverSearchRequest
import com.deckmusic.app.data.cover.model.CoverSource
import com.deckmusic.app.data.cover.util.MusicMetadataNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class KugouCoverProvider @Inject constructor() : CoverProvider {

    override val source: CoverSource = CoverSource.KUGOU

    override suspend fun search(request: CoverSearchRequest): List<CoverResult> = withContext(Dispatchers.IO) {
        val normTitle = MusicMetadataNormalizer.normalizeTitle(request.title)
        val normArtist = MusicMetadataNormalizer.normalizeArtist(request.artist)
        val query = if (normArtist.isNotBlank()) "$normArtist $normTitle" else normTitle
        if (query.isBlank()) return@withContext emptyList()

        runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val urlString = "http://mobilecdn.kugou.com/api/v3/search/song?format=json&keyword=$encoded&page=1&pagesize=8"
            val jsonStr = httpGet(urlString)
            val root = JSONObject(jsonStr)
            val info = root.optJSONObject("data")?.optJSONArray("info")
                ?: return@runCatching emptyList()

            buildList {
                for (i in 0 until info.length()) {
                    val item = info.getJSONObject(i)
                    val hash = item.optString("hash")
                    val songName = item.optString("songname").trim()
                    val singerName = item.optString("singername").trim()
                    val albumName = item.optString("album_name").trim()
                    val durationSec = item.optLong("duration", 0L)
                    val albumId = item.optString("album_id")

                    // 获取酷狗歌曲/专辑大图
                    val coverUrl = if (albumId.isNotBlank() && albumId != "0") {
                        "http://imge.kugou.com/stdmusic/400/$albumId.jpg"
                    } else {
                        "http://imge.kugou.com/stdmusic/400/$hash.jpg"
                    }

                    add(
                        CoverResult(
                            source = source,
                            sourceId = hash,
                            title = songName,
                            artist = singerName,
                            album = albumName,
                            durationMs = if (durationSec > 0) durationSec * 1000L else null,
                            coverUrl = coverUrl,
                            width = 400,
                            height = 400,
                        )
                    )
                }
            }
        }.getOrElse { emptyList() }
    }

    private fun httpGet(url: String): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5000
            readTimeout = 5000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "Deckmusic/0.1.0 (Android)")
        }
        return try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
