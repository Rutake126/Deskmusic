package com.deckmusic.app.data.lyrics

import android.net.Uri
import com.deckmusic.app.data.model.LyricProvider
import com.deckmusic.app.data.model.LyricsCandidate
import com.deckmusic.app.data.model.Song
import javax.inject.Inject
import org.json.JSONObject

class NeteaseNativeLyricsDataSource @Inject constructor(
    private val httpClient: LyricsHttpClient,
) : LyricsDataSource {
    override val provider: LyricProvider = LyricProvider.NETEASE_NATIVE

    override fun search(song: Song): List<LyricsCandidate> {
        val keyword = "${song.title} ${song.artist}".trim()
        if (keyword.isBlank()) return emptyList()

        val searchUrl = Uri.parse(BASE_URL).buildUpon()
            .appendEncodedPath("api/search/get/web")
            .appendQueryParameter("s", keyword)
            .appendQueryParameter("type", "1")
            .appendQueryParameter("limit", SEARCH_LIMIT.toString())
            .appendQueryParameter("offset", "0")
            .build()
            .toString()

        val songs = JSONObject(httpClient.requestJson(searchUrl, REFERER))
            .optJSONObject("result")
            ?.optJSONArray("songs")
            ?: return emptyList()

        return buildList {
            for (i in 0 until songs.length()) {
                val item = songs.optJSONObject(i) ?: continue
                val id = item.optLong("id", 0L).takeIf { it > 0L } ?: continue
                val lyrics = requestLyrics(id) ?: continue
                val parsed = LyricsParser.parseLyrics(lyrics)
                if (parsed.isEmpty()) continue

                val title = item.optString("name").ifBlank { song.title }
                val artist = parseArtists(item).ifBlank { song.artist }
                val album = item.optJSONObject("album")?.optString("name")?.takeIf { it.isNotBlank() }
                val durationMs = item.optLong("duration", 0L).takeIf { it > 0L }
                val score = LyricsMatchScorer.score(song, title, artist, album, durationMs)
                if (score < MIN_MATCH_SCORE) continue

                add(
                    LyricsCandidate(
                        id = "netease_native_${id}_${lyrics.hashCode()}",
                        provider = provider,
                        title = title,
                        artist = artist,
                        album = album,
                        durationMs = durationMs,
                        isSynced = LyricsParser.hasTimedLyrics(lyrics),
                        rawLyrics = lyrics,
                        lines = parsed,
                    )
                )
            }
        }
    }

    private fun requestLyrics(id: Long): String? {
        val url = Uri.parse(BASE_URL).buildUpon()
            .appendEncodedPath("api/song/lyric")
            .appendQueryParameter("id", id.toString())
            .appendQueryParameter("lv", "1")
            .appendQueryParameter("kv", "1")
            .appendQueryParameter("tv", "-1")
            .build()
            .toString()
        val json = JSONObject(httpClient.requestJson(url, REFERER))
        val lrc = json.optJSONObject("lrc")?.optString("lyric")?.takeIf { it.isNotBlank() }
        val translated = json.optJSONObject("tlyric")?.optString("lyric")?.takeIf { it.isNotBlank() }
        return when {
            !lrc.isNullOrBlank() && !translated.isNullOrBlank() -> "$lrc\n$translated"
            !lrc.isNullOrBlank() -> lrc
            !translated.isNullOrBlank() -> translated
            else -> null
        }
    }

    private fun parseArtists(item: JSONObject): String {
        val artists = item.optJSONArray("artists") ?: item.optJSONArray("ar") ?: return ""
        return buildList {
            for (i in 0 until artists.length()) {
                artists.optJSONObject(i)
                    ?.optString("name")
                    ?.takeIf { it.isNotBlank() }
                    ?.let(::add)
            }
        }.joinToString(" / ")
    }

    private companion object {
        const val BASE_URL = "https://music.163.com"
        const val REFERER = "https://music.163.com/"
        const val SEARCH_LIMIT = 8
        const val MIN_MATCH_SCORE = 55
    }
}
