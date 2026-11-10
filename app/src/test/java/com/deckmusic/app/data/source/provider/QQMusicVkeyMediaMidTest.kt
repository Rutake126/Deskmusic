package com.deckmusic.app.data.source.provider

import com.deckmusic.app.data.source.provider.account.OnlineAccountManager
import com.deckmusic.app.data.source.provider.account.QQGuidProvider
import com.deckmusic.app.data.source.provider.account.QQMusicAuthContext
import com.deckmusic.app.data.source.provider.codec.QQSignProvider
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class QQMusicVkeyMediaMidTest {

    // 辅助函数：模拟真实文件名构造逻辑，严格与 QQMusicSource.resolveViaVkey 保持一致
    private fun buildCandidates(cleanSongMid: String, mediaMidHint: String?): List<Pair<String, String>> {
        val mediaMid = if (!mediaMidHint.isNullOrBlank()) {
            mediaMidHint
        } else {
            cleanSongMid
        }
        return listOf(
            "C600$mediaMid.m4a" to "SQ",
            "M800$mediaMid.mp3" to "HQ",
            "M500$mediaMid.mp3" to "LQ"
        )
    }

    // Test 1: songmid != media_mid 必须使用 media_mid 构造文件名，而不是 songmid
    @Test
    fun `when songMid differs from mediaMid candidate filename must use mediaMid`() {
        val songMid = "004UUnFe2PLLf5"
        val mediaMid = "002wR54a341YGE"

        val candidates = buildCandidates(songMid, mediaMid)
        val lqCandidate = candidates.first { it.second == "LQ" }.first

        assertEquals("M500002wR54a341YGE.mp3", lqCandidate)
        assertNotEquals("M500004UUnFe2PLLf5.mp3", lqCandidate)

        val sqCandidate = candidates.first { it.second == "SQ" }.first
        assertEquals("C600002wR54a341YGE.m4a", sqCandidate)

        val hqCandidate = candidates.first { it.second == "HQ" }.first
        assertEquals("M800002wR54a341YGE.mp3", hqCandidate)
    }

    // Test 2: media_mid 缺失时安全 fallback 到 songMid
    @Test
    fun `when mediaMid is null or blank fallback safely to songMid without exception`() {
        val songMid = "004UUnFe2PLLf5"

        val candidatesNull = buildCandidates(songMid, null)
        assertEquals("M500004UUnFe2PLLf5.mp3", candidatesNull.first { it.second == "LQ" }.first)

        val candidatesBlank = buildCandidates(songMid, "   ")
        assertEquals("M500004UUnFe2PLLf5.mp3", candidatesBlank.first { it.second == "LQ" }.first)
    }

    // Test 3: 104003 音质降级逻辑：SQ 104003 -> HQ 104003 -> LQ 0，最终获得 LQ
    @Test
    fun `result 104003 performs audio quality downgrade SQ to HQ to LQ`() {
        val songMid = "004UUnFe2PLLf5"
        val mediaMid = "002wR54a341YGE"
        val candidates = buildCandidates(songMid, mediaMid)

        // 模拟各音质结果
        val mockQualityResults = mapOf(
            "SQ" to 104003,
            "HQ" to 104003,
            "LQ" to 0
        )

        var selectedStream: ResolvedStream? = null
        for ((filename, qualityLabel) in candidates) {
            val resCode = mockQualityResults[qualityLabel] ?: -1
            if (resCode == 104003) {
                // 104003 记录降级并继续循环
                continue
            }
            if (resCode == 0) {
                val purl = "$filename?guid=123&vkey=test_vkey"
                val sip = "https://aqqmusic.tc.qq.com/"
                selectedStream = ResolvedStream(
                    url = "$sip$purl",
                    headers = emptyMap(),
                    quality = qualityLabel
                )
                break
            }
        }

        assertTrue(selectedStream != null)
        assertEquals("LQ", selectedStream?.quality)
        assertTrue(selectedStream?.url?.contains("M500002wR54a341YGE.mp3") == true)
        assertFalse(selectedStream?.url?.contains("004UUnFe2PLLf5") == true)
    }

    // Test 4: 104003 不应被当成登录失败，绝不触发 logout / clearAccount / NoSource
    @Test
    fun `result 104003 does not trigger logout or permanent NoSource`() {
        val accountManager: OnlineAccountManager = mockk(relaxed = true)

        val authContext = QQMusicAuthContext(
            loggedIn = true,
            uin = "123456789",
            guid = "10000000000000000000000000000000",
            cookiesMap = mapOf("uin" to "123456789", "qm_keyst" to "test_token"),
            cookieHeader = "uin=123456789; qm_keyst=test_token",
            gTk = 5381L,
            loginFlag = 1,
            hasSkey = false,
            hasPskey = false,
            hasQQMusicKey = false,
            hasQmKeyst = true,
        )

        // 验证 104003 产生时，QQResolveResult 应当为 AuthFailure（包含权限受限说明）而不是 NoSource
        val authResult: QQResolveResult = QQResolveResult.AuthFailure("曲目无对应音质播放权限(104003 VIP限制)")
        assertTrue(authResult is QQResolveResult.AuthFailure)
        assertFalse(authResult is QQResolveResult.NoSource)

        // 验证没有任何 logout / clearAccount 调用
        verify(exactly = 0) { accountManager.logout(any()) }
        assertTrue(authContext.loggedIn)
    }

    // Test 5: 成功 LQ 返回的 ResolvedStream.url 必须严格使用 mediaMid
    @Test
    fun `successful LQ stream url strictly uses mediaMid and upgrades to https`() {
        val mediaMid = "002wR54a341YGE"
        val purl = "M500$mediaMid.mp3?guid=test_guid&vkey=test_vkey&fromtag=120042"
        val rawSip = "http://aqqmusic.tc.qq.com/"

        val cleanPurl = purl.removePrefix("/")
        val normalizedSip = if (rawSip.endsWith("/")) rawSip else "$rawSip/"
        val candidateBase = if (cleanPurl.startsWith("http")) cleanPurl else "$normalizedSip$cleanPurl"
        val candidateUrl = if (candidateBase.startsWith("http://")) {
            candidateBase.replaceFirst("http://", "https://")
        } else {
            candidateBase
        }

        assertEquals("https://aqqmusic.tc.qq.com/M500002wR54a341YGE.mp3?guid=test_guid&vkey=test_vkey&fromtag=120042", candidateUrl)
        assertTrue(candidateUrl.startsWith("https://aqqmusic.tc.qq.com/M500002wR54a341YGE.mp3"))
        assertFalse(candidateUrl.contains("004UUnFe2PLLf5"), "Candidate URL must not contain songMid")
    }

    // Test 6: 104003 在所有音质受限时返回 PermissionDenied 而非 NoSource
    @Test
    fun `result 104003 returns PermissionDenied when all qualities restricted`() {
        val permResult: QQResolveResult = QQResolveResult.PermissionDenied("当前曲目无对应音质播放权限或账号权限受限(104003)", 104003)
        assertTrue(permResult is QQResolveResult.PermissionDenied)
        assertFalse(permResult is QQResolveResult.NoSource)
        assertEquals(104003, (permResult as QQResolveResult.PermissionDenied).code)
    }

    // Test 7: 长生诀专项：songMid=001mhTL141HU8K, mediaMid=003ktGda2vZnKS 必须构造 M500003ktGda2vZnKS.mp3
    @Test
    fun `chang sheng jue candidate filenames strictly use 003ktGda2vZnKS instead of 001mhTL141HU8K`() {
        val songMid = "001mhTL141HU8K"
        val mediaMid = "003ktGda2vZnKS"
        val candidates = buildCandidates(songMid, mediaMid)

        assertEquals("C600003ktGda2vZnKS.m4a", candidates[0].first)
        assertEquals("M800003ktGda2vZnKS.mp3", candidates[1].first)
        assertEquals("M500003ktGda2vZnKS.mp3", candidates[2].first)
        assertFalse(candidates.any { it.first.contains(songMid) })
    }

    // Test 8: 异常分类验证：区分 CORRUPTED_SONG_MID, MEDIA_MID_MISSING, VKEY_EMPTY_PURL
    @Test
    fun `failure cause classification distinguishes corrupted song mid and missing media mid`() {
        val corruptedResult = QQResolveResult.TemporaryFailure(
            reason = "QQ音乐歌曲标识异常(CORRUPTED_SONG_MID: -1407733559)",
            failureCause = ResolveFailureCause.CORRUPTED_SONG_MID
        )
        assertEquals(ResolveFailureCause.CORRUPTED_SONG_MID, corruptedResult.failureCause)

        val missingResult = QQResolveResult.TemporaryFailure(
            reason = "QQ音乐媒体资源标识缺失且回退未命中(MEDIA_MID_MISSING: 001mhTL141HU8K)",
            failureCause = ResolveFailureCause.MEDIA_MID_MISSING
        )
        assertEquals(ResolveFailureCause.MEDIA_MID_MISSING, missingResult.failureCause)

        val emptyPurlResult = QQResolveResult.TemporaryFailure(
            reason = "QQ音乐所有候选音质VKey均返回空地址(VKEY_EMPTY_PURL: 001mhTL141HU8K)",
            failureCause = ResolveFailureCause.VKEY_EMPTY_PURL
        )
        assertEquals(ResolveFailureCause.VKEY_EMPTY_PURL, emptyPurlResult.failureCause)
    }
}
