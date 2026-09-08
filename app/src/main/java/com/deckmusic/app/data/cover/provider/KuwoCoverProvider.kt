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
class KuwoCoverProvider @Inject constructor() : CoverProvider {

    override val source: CoverSource = CoverSource.KUWO

    override suspend fun search(request: CoverSearchRequest): List<CoverResult> = withContext(Dispatchers.IO) {
        val normTitle = MusicMetadataNormalizer.normalizeTitle(request.title)
        val normArtist = MusicMetadataNormalizer.normalizeArtist(request.artist)
        val query = if (normArtist.isNotBlank()) "$normArtist $normTitle" else normTitle
        if (query.isBlank()) return@withContext emptyList()

        runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val urlString = "https://search.kuwo.cn/r.s?client=kt&all=$encoded&pn=0&rn=8&rformat=json&encoding=utf8"
            val rawStr = httpGet(urlString)
            val jsonStr = rawStr.replace('\'', '"')
            val root = JSONObject(jsonStr)
            val list = root.optJSONArray("abslist")
                ?: return@runCatching emptyList()

            buildList {
                for (i in 0 until list.length()) {
                    val item = list.getJSONObject(i)
                    val musicRid = item.optString("MUSICRID")
                    val songName = item.optString("SONGNAME").trim()
                    val artistName = item.optString("ARTIST").trim()
                    val albumName = item.optString("ALBUM").trim()
                    val durationSec = item.optLong("DURATION", 0L)
                    val webPic = item.optString("web_albumpic_short").takeIf { it.isNotBlank() }
                        ?: item.optString("pic").takeIf { it.isNotBlank() }
                    if (webPic.isNullOrBlank()) continue

                    val coverUrl = if (webPic.startsWith("http")) {
                        webPic
                    } else {
                        "https://img4.kuwo.cn/star/albumcover/$webPic"
                    }

                    add(
                        CoverResult(
                            source = source,
                            sourceId = musicRid,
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
