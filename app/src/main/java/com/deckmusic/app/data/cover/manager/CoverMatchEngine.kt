package com.deckmusic.app.data.cover.manager

import com.deckmusic.app.data.cover.model.CoverResult
import com.deckmusic.app.data.cover.model.CoverSearchRequest
import com.deckmusic.app.data.cover.util.MusicMetadataNormalizer
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

@Singleton
class CoverMatchEngine @Inject constructor() {

    fun scoreResult(request: CoverSearchRequest, result: CoverResult): Int {
        var score = 0

        val reqTitle = MusicMetadataNormalizer.normalizeTitle(request.title).lowercase(Locale.ROOT)
        val resTitle = MusicMetadataNormalizer.normalizeTitle(result.title).lowercase(Locale.ROOT)

        val reqArtist = MusicMetadataNormalizer.normalizeArtist(request.artist).lowercase(Locale.ROOT)
        val resArtist = MusicMetadataNormalizer.normalizeArtist(result.artist).lowercase(Locale.ROOT)

        val reqAlbum = MusicMetadataNormalizer.normalizeAlbum(request.album).lowercase(Locale.ROOT)
        val resAlbum = MusicMetadataNormalizer.normalizeAlbum(result.album).lowercase(Locale.ROOT)

        // 1. 标题匹配 (最多 40 分)
        if (reqTitle.isNotBlank() && resTitle.isNotBlank()) {
            if (reqTitle == resTitle) {
                score += 40
            } else if (reqTitle.contains(resTitle) || resTitle.contains(reqTitle)) {
                score += 28
            }
        }

        // 2. 艺术家匹配 (最多 30 分)
        if (reqArtist.isNotBlank() && resArtist.isNotBlank()) {
            if (reqArtist == resArtist) {
                score += 30
            } else if (reqArtist.contains(resArtist) || resArtist.contains(reqArtist)) {
                score += 20
            }
        } else if (reqArtist.isBlank()) {
            // 如果本地无艺术家元数据，给予基础分
            score += 15
        }

        // 3. 专辑匹配 (最多 20 分)
        if (reqAlbum.isNotBlank() && resAlbum.isNotBlank()) {
            if (reqAlbum == resAlbum) {
                score += 20
            } else if (reqAlbum.contains(resAlbum) || resAlbum.contains(reqAlbum)) {
                score += 12
            }
        } else if (reqAlbum.isBlank()) {
            score += 10
        }

        // 4. 歌曲时长匹配 (最多 10 分)
        if (request.durationMs != null && result.durationMs != null && request.durationMs > 0 && result.durationMs > 0) {
            val diffMs = abs(request.durationMs - result.durationMs)
            when {
                diffMs <= 2500 -> score += 10
                diffMs <= 5000 -> score += 8
                diffMs <= 10000 -> score += 5
            }
        } else {
            score += 5
        }

        return score.coerceIn(0, 100)
    }

    fun findBestMatch(request: CoverSearchRequest, results: List<CoverResult>): CoverResult? {
        if (results.isEmpty()) return null

        val scoredList = results.map { result ->
            val score = scoreResult(request, result)
            result.copy(score = score)
        }

        val eligible = scoredList.filter { it.score >= MIN_ACCEPTABLE_SCORE }
        if (eligible.isEmpty()) return null

        // 优先最高分；若同分，优先更高分辨率
        return eligible.maxWithOrNull(
            compareBy<CoverResult> { it.score }
                .thenBy { (it.width ?: 0) * (it.height ?: 0) }
        )
    }

    companion object {
        const val MIN_ACCEPTABLE_SCORE = 70
    }
}
