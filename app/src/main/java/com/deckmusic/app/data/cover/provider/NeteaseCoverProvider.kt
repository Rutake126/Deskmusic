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
class NeteaseCoverProvider @Inject constructor() : CoverProvider {

    override val source: CoverSource = CoverSource.NETEASE

    override suspend fun search(request: CoverSearchRequest): List<CoverResult> = withContext(Dispatchers.IO) {
        val normTitle = MusicMetadataNormalizer.normalizeTitle(request.title)
        val normArtist = MusicMetadataNormalizer.normalizeArtist(request.artist)
        val query = if (normArtist.isNotBlank()) "$normArtist $normTitle" else normTitle
        if (query.isBlank()) return@withContext emptyList()

        runCatching {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val urlString = "https://music.163.com/api/search/get/web?csrf_token=&hlpretag=&hlposttag=&s=$encoded&type=1&offset=0&total=true&limit=8"
            val jsonStr = httpGet(urlString, referer = "https://music.163.com")
            val root = JSONObject(jsonStr)
            val songs = root.optJSONObject("result")?.optJSONArray("songs")
                ?: return@runCatching emptyList()

            buildList {
                for (i in 0 until songs.length()) {
                    val item = songs.getJSONObject(i)
                    val id = item.optLong("id", 0L)
                    val name = item.optString("name").trim()
                    val artists = item.optJSONArray("artists")
                    val artistName = buildString {
                        if (artists != null) {
                            for (s in 0 until artists.length()) {
                                if (s > 0) append(" / ")
                                append(artists.getJSONObject(s).optString("name"))
                            }
                        }
                    }
                    val albumObj = item.optJSONObject("album")
                    val albumName = albumObj?.optString("name").orEmpty().trim()
                    val picUrl = albumObj?.optString("picUrl")?.takeIf { it.isNotBlank() }
                        ?: albumObj?.optString("blurPicUrl")?.takeIf { it.isNotBlank() }
                    if (picUrl.isNullOrBlank()) continue

                    val durationMs = item.optLong("duration", 0L)
                    val highResCoverUrl = if (picUrl.contains("?")) {
                        picUrl.substringBefore("?") + "?param=500y500"
                    } else {
                        "$picUrl?param=500y500"
                    }

                    add(
                        CoverResult(
                            source = source,
                            sourceId = id.toString(),
                            title = name,
                            artist = artistName,
                            album = albumName,
                            durationMs = if (durationMs > 0) durationMs else null,
                            coverUrl = highResCoverUrl,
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
