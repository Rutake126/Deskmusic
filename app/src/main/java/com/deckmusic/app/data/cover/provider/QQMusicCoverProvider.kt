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
class QQMusicCoverProvider @Inject constructor() : CoverProvider {

    override val source: CoverSource = CoverSource.QQ_MUSIC

    override suspend fun search(request: CoverSearchRequest): List<CoverResult> = withContext(Dispatchers.IO) {
        val normTitle = MusicMetadataNormalizer.normalizeTitle(request.title)
        val normArtist = MusicMetadataNormalizer.normalizeArtist(request.artist)
        val query = if (normArtist.isNotBlank()) "$normArtist $normTitle" else normTitle
        if (query.isBlank()) return@withContext emptyList()

        runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val urlString = "https://c.y.qq.com/soso/fcgi-bin/client_search_cp?w=$encoded&p=1&n=8&format=json"
            val jsonStr = httpGet(urlString, referer = "https://y.qq.com")
            val root = JSONObject(jsonStr)
            val list = root.optJSONObject("data")?.optJSONObject("song")?.optJSONArray("list")
                ?: return@runCatching emptyList()

            buildList {
                for (i in 0 until list.length()) {
                    val item = list.getJSONObject(i)
                    val albumMid = item.optString("albummid")
                    if (albumMid.isBlank()) continue

                    val songName = item.optString("songname").trim()
                    val singers = item.optJSONArray("singer")
                    val artistName = buildString {
                        if (singers != null) {
                            for (s in 0 until singers.length()) {
                                if (s > 0) append(" / ")
                                append(singers.getJSONObject(s).optString("name"))
                            }
                        }
                    }
                    val albumName = item.optString("albumname").trim()
                    val durationSec = item.optLong("interval", 0L)
                    val coverUrl = "https://y.gtimg.cn/music/photo_new/T002R500x500M000$albumMid.jpg"

                    add(
                        CoverResult(
                            source = source,
                            sourceId = item.optString("songmid"),
                            title = songName,
                            artist = artistName,
                            album = albumName,
                            durationMs = if (durationSec > 0) durationSec * 1000L else null,
                            coverUrl = coverUrl,
                            width = 500,
                            height = 500,
                        )
                    )
                }
            }
        }.getOrElse { emptyList() }
    }

    private fun httpGet(url: String, referer: String? = null): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5000
            readTimeout = 5000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "Deckmusic/0.1.0 (Android)")
            if (referer != null) setRequestProperty("Referer", referer)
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
