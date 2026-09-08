package com.deckmusic.app.data.lyrics

import android.net.Uri
import com.deckmusic.app.data.model.LyricProvider
import com.deckmusic.app.data.model.LyricsCandidate
import com.deckmusic.app.data.model.Song
import javax.inject.Inject
import org.json.JSONObject

class QqNativeLyricsDataSource @Inject constructor(
    private val httpClient: LyricsHttpClient,
) : LyricsDataSource {
    override val provider: LyricProvider = LyricProvider.QQ_NATIVE

    override fun search(song: Song): List<LyricsCandidate> {
        val directMid = if (song.sourcePath.startsWith("online://qq/")) {
            song.sourcePath.removePrefix("online://qq/").substringBefore("?").trim()
        } else null

        if (!directMid.isNullOrBlank()) {
            val lyrics = requestLyrics(directMid)
            if (!lyrics.isNullOrBlank()) {
                val parsed = LyricsParser.parseLyrics(lyrics)
                if (parsed.isNotEmpty()) {
                    return listOf(
                        LyricsCandidate(
                            id = "qq_native_${directMid}_direct",
                            provider = provider,
                            title = song.title,
                            artist = song.artist,
                            album = song.album,
                            durationMs = song.durationMs,
                            isSynced = LyricsParser.hasTimedLyrics(lyrics),
                            rawLyrics = lyrics,
                            lines = parsed,
                        )
                    )
                }
            }
        }

        val keyword = "${song.title} ${song.artist}".trim()
        if (keyword.isBlank()) return emptyList()

        val searchUrl = Uri.parse(BASE_URL).buildUpon()
            .appendEncodedPath("splcloud/fcgi-bin/smartbox_new.fcg")
            .appendQueryParameter("is_xml", "0")
            .appendQueryParameter("format", "json")
            .appendQueryParameter("key", keyword)
            .appendQueryParameter("g_tk", "5381")
            .appendQueryParameter("loginUin", "0")
            .appendQueryParameter("hostUin", "0")
            .appendQueryParameter("inCharset", "utf8")
            .appendQueryParameter("outCharset", "utf-8")
            .appendQueryParameter("notice", "0")
            .appendQueryParameter("platform", "yqq.json")
            .appendQueryParameter("needNewCode", "0")
            .build()
            .toString()

        val items = JSONObject(httpClient.requestJson(searchUrl, REFERER))
            .optJSONObject("data")
            ?.optJSONObject("song")
            ?.optJSONArray("itemlist")
            ?: return emptyList()

        return buildList {
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                val mid = item.optString("mid").takeIf { it.isNotBlank() } ?: continue
                val lyrics = requestLyrics(mid) ?: continue
                val parsed = LyricsParser.parseLyrics(lyrics)
                if (parsed.isEmpty()) continue

                val title = item.optString("name").ifBlank { song.title }
                val artist = item.optString("singer").ifBlank { song.artist }
                val score = LyricsMatchScorer.score(
                    song = song,
                    candidateTitle = title,
                    candidateArtist = artist,
                    candidateAlbum = null,
                    candidateDurationMs = null,
                )
                if (score < MIN_MATCH_SCORE) continue

                add(
                    LyricsCandidate(
                        id = "qq_native_${mid}_${lyrics.hashCode()}",
                        provider = provider,
                        title = title,
                        artist = artist,
                        album = null,
                        durationMs = null,
                        isSynced = LyricsParser.hasTimedLyrics(lyrics),
                        rawLyrics = lyrics,
                        lines = parsed,
                    )
                )
            }
        }
    }

    private fun requestLyrics(mid: String): String? {
        val url = Uri.parse(BASE_URL).buildUpon()
            .appendEncodedPath("lyric/fcgi-bin/fcg_query_lyric_new.fcg")
            .appendQueryParameter("songmid", mid)
            .appendQueryParameter("format", "json")
            .appendQueryParameter("nobase64", "1")
            .build()
            .toString()
        val json = JSONObject(httpClient.requestJson(url, REFERER))
        val qrc = json.optString("qrc").takeIf(com.deckmusic.app.data.lyrics.parser.LyricsCleaningUtils::isValidLyricPayload)
        val rawLyric = qrc ?: json.optString("lyric").takeIf(com.deckmusic.app.data.lyrics.parser.LyricsCleaningUtils::isValidLyricPayload)
        if (rawLyric.isNullOrBlank()) return null

        val candidate = if (com.deckmusic.app.data.lyrics.parser.LyricsCleaningUtils.isLikelyBase64(rawLyric)) {
            com.deckmusic.app.data.lyrics.parser.LyricsCleaningUtils.decodeBase64Safe(rawLyric) ?: rawLyric
        } else {
            rawLyric
        }
        val decoded = com.deckmusic.app.data.source.provider.codec.QQMusicQrcCodec.decodeQqLyricPayload(candidate)
            ?: candidate.takeIf(com.deckmusic.app.data.lyrics.parser.LyricsCleaningUtils::isMeaningfulLyrics)

        val transCandidate = json.optString("trans").takeIf(com.deckmusic.app.data.lyrics.parser.LyricsCleaningUtils::isValidLyricPayload)
        val translated = if (transCandidate != null && com.deckmusic.app.data.lyrics.parser.LyricsCleaningUtils.isLikelyBase64(transCandidate)) {
            com.deckmusic.app.data.lyrics.parser.LyricsCleaningUtils.decodeBase64Safe(transCandidate) ?: transCandidate
        } else transCandidate
        val cleanTrans = translated?.let {
            com.deckmusic.app.data.source.provider.codec.QQMusicQrcCodec.decodeQqLyricPayload(it)
                ?: it.takeIf(com.deckmusic.app.data.lyrics.parser.LyricsCleaningUtils::isMeaningfulLyrics)
        }

        return when {
            !decoded.isNullOrBlank() && !cleanTrans.isNullOrBlank() -> "$decoded\n$cleanTrans"
            !decoded.isNullOrBlank() -> decoded
            !cleanTrans.isNullOrBlank() -> cleanTrans
            else -> null
        }
    }

    private companion object {
        const val BASE_URL = "https://c.y.qq.com"
        const val REFERER = "https://y.qq.com/"
        const val MIN_MATCH_SCORE = 75
    }
}
