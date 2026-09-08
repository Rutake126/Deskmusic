package com.deckmusic.app.data.cover

import com.deckmusic.app.data.cover.manager.CoverMatchEngine
import com.deckmusic.app.data.cover.model.CoverResult
import com.deckmusic.app.data.cover.model.CoverSearchRequest
import com.deckmusic.app.data.cover.model.CoverSource
import com.deckmusic.app.data.cover.util.CoverKeyGenerator
import com.deckmusic.app.data.cover.util.MusicMetadataNormalizer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CoverEngineTest {

    @Test
    fun `metadata normalizer cleans noise and handles fullwidth chars`() {
        val title = "晴天 [Official Audio] (320k)"
        val normTitle = MusicMetadataNormalizer.normalizeTitle(title)
        assertEquals("晴天", normTitle)

        val artist = "周杰伦 feat. 蔡依林"
        val normArtist = MusicMetadataNormalizer.normalizeArtist(artist)
        assertEquals("周杰伦", normArtist)

        val album = "叶惠美【无损】"
        val normAlbum = MusicMetadataNormalizer.normalizeAlbum(album)
        assertEquals("叶惠美", normAlbum)
    }

    @Test
    fun `cover key generator produces deterministic SHA256 key`() {
        val key1 = CoverKeyGenerator.generate("周杰伦", "晴天", "叶惠美")
        val key2 = CoverKeyGenerator.generate("周杰伦 ", "晴天 [FLAC]", "叶惠美")
        assertEquals(key1, key2)
        assertEquals(64, key1.length)
    }

    @Test
    fun `match engine scores exact match with 100 points`() {
        val engine = CoverMatchEngine()
        val request = CoverSearchRequest(
            title = "晴天",
            artist = "周杰伦",
            album = "叶惠美",
            durationMs = 269000L,
        )
        val exactResult = CoverResult(
            source = CoverSource.QQ_MUSIC,
            title = "晴天",
            artist = "周杰伦",
            album = "叶惠美",
            durationMs = 269000L,
            coverUrl = "https://example.com/cover.jpg",
            width = 500,
            height = 500,
        )

        val score = engine.scoreResult(request, exactResult)
        assertEquals(100, score)

        val best = engine.findBestMatch(request, listOf(exactResult))
        assertNotNull(best)
        assertEquals("https://example.com/cover.jpg", best?.coverUrl)
    }

    @Test
    fun `match engine rejects mismatched song under threshold`() {
        val engine = CoverMatchEngine()
        val request = CoverSearchRequest(
            title = "晴天",
            artist = "周杰伦",
            album = "叶惠美",
            durationMs = 269000L,
        )
        val mismatchResult = CoverResult(
            source = CoverSource.NETEASE,
            title = "千里之外",
            artist = "费玉清",
            album = "依然范特西",
            durationMs = 120000L,
            coverUrl = "https://example.com/wrong.jpg",
        )

        val score = engine.scoreResult(request, mismatchResult)
        assertTrue(score < CoverMatchEngine.MIN_ACCEPTABLE_SCORE)

        val best = engine.findBestMatch(request, listOf(mismatchResult))
        assertNull(best)
    }
}
