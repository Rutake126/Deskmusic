package com.deckmusic.app.data.lyrics

import android.net.Uri
import com.deckmusic.app.data.model.LyricProvider
import com.deckmusic.app.data.model.LyricsCandidate
import com.deckmusic.app.data.model.Song
import javax.inject.Inject
import org.json.JSONArray

class LrcLibLyricsDataSource @Inject constructor(
    private val httpClient: LyricsHttpClient,
) : LyricsDataSource {
    override val provider: LyricProvider = LyricProvider.LRCLIB

    override fun search(song: Song): List<LyricsCandidate> {
        val url = Uri.parse(BASE_URL).buildUpon()
            .appendPath("api")
            .appendPath("search")
            .appendQueryParameter("track_name", song.title)
            .appendQueryParameter("artist_name", song.artist)
            .build()
            .toString()

        val array = JSONArray(httpClient.requestJson(url))
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                val synced = item.optString("syncedLyrics").takeIf { it.isNotBlank() }
                val plain = item.optString("plainLyrics").takeIf { it.isNotBlank() }
                val lyrics = synced ?: plain ?: continue
                val parsed = LyricsParser.parseLyrics(lyrics)
                if (parsed.isEmpty()) continue
                add(
                    LyricsCandidate(
                        id = "lrclib_${item.optLong("id", i.toLong())}_${lyrics.hashCode()}",
                        provider = provider,
                        title = item.optString("trackName").ifBlank { song.title },
                        artist = item.optString("artistName").ifBlank { song.artist },
                        album = item.optString("albumName").takeIf { it.isNotBlank() },
                        durationMs = item.optLong("duration", 0L).takeIf { it > 0L }?.times(1000L),
                        isSynced = synced != null,
                        rawLyrics = lyrics,
                        lines = parsed,
                    )
                )
            }
        }
    }

    private companion object {
        const val BASE_URL = "https://lrclib.net"
    }
}
