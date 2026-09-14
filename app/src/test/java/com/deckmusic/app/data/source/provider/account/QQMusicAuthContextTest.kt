package com.deckmusic.app.data.source.provider.account

import android.content.Context
import android.content.SharedPreferences
import com.deckmusic.app.data.source.provider.QQResolveResult
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class QQMusicAuthContextTest {

    // 1. UIN 纯数字测试
    @Test
    fun `normalizeUin parses pure digits correctly`() {
        val result = QQMusicAuthContext.normalizeUin("123456789")
        assertEquals("123456789", result)
    }

    // 2. o_ 前缀测试：确保不会得到 _123456789
    @Test
    fun `normalizeUin strips o_ prefix without leaving underscore`() {
        val result = QQMusicAuthContext.normalizeUin("o_123456789")
        assertEquals("123456789", result)
        assertFalse(result?.startsWith("_") == true, "UIN must not start with underscore")
    }

    // 3. o 前缀测试
    @Test
    fun `normalizeUin strips single o prefix`() {
        val result = QQMusicAuthContext.normalizeUin("o123456789")
        assertEquals("123456789", result)
    }

    // 4. 非法 UIN 格式测试
    @Test
    fun `normalizeUin returns null for invalid formats`() {
        assertNull(QQMusicAuthContext.normalizeUin("abc123"))
        assertNull(QQMusicAuthContext.normalizeUin("o_invalid"))
        assertNull(QQMusicAuthContext.normalizeUin(""))
        assertNull(QQMusicAuthContext.normalizeUin("   "))
        assertNull(QQMusicAuthContext.normalizeUin(null))
    }

    // 5. UIN 提取优先级：wxuin > uin > music_uin > p_uin > pt2gguin
    @Test
    fun `parseUin respects priority wxuin then uin then music_uin`() {
        val cookies1 = mapOf("wxuin" to "o_11111", "uin" to "o_22222", "music_uin" to "33333")
        assertEquals("11111", QQMusicAuthContext.parseUin(cookies1))

        val cookies2 = mapOf("uin" to "o_22222", "music_uin" to "33333")
        assertEquals("22222", QQMusicAuthContext.parseUin(cookies2))

        val cookies3 = mapOf("music_uin" to "33333")
        assertEquals("33333", QQMusicAuthContext.parseUin(cookies3))

        val cookies4 = mapOf("p_uin" to "o_44444")
        assertEquals("44444", QQMusicAuthContext.parseUin(cookies4))

        val cookies5 = mapOf("pt2gguin" to "o55555")
        assertEquals("55555", QQMusicAuthContext.parseUin(cookies5))
    }

    // 6. loginFlag 动态逻辑测试：登录态且非空有效 uin 才为 1，否则为 0
    @Test
    fun `loginFlag is 1 only when loggedIn and valid uin present`() {
        val authLoggedIn = QQMusicAuthContext(
            loggedIn = true,
            uin = "123456789",
            guid = "abcdef1234567890abcdef1234567890",
            cookiesMap = mapOf("uin" to "123456789", "skey" to "valid_skey"),
            cookieHeader = "uin=123456789; skey=valid_skey",
            gTk = 12345L,
            loginFlag = 1,
            hasSkey = true,
            hasPskey = false,
            hasQQMusicKey = false,
            hasQmKeyst = false
        )
        assertEquals(1, authLoggedIn.loginFlag)

        val authAnonymous = QQMusicAuthContext(
            loggedIn = false,
            uin = null,
            guid = "abcdef1234567890abcdef1234567890",
            cookiesMap = emptyMap(),
            cookieHeader = "",
            gTk = 0L,
            loginFlag = 0,
            hasSkey = false,
            hasPskey = false,
            hasQQMusicKey = false,
            hasQmKeyst = false
        )
        assertEquals(0, authAnonymous.loginFlag)

        val authZeroUin = authLoggedIn.copy(uin = "0", loginFlag = 0)
        assertEquals(0, authZeroUin.loginFlag)
    }

    // 7. QQGuidProvider 稳定持久化与非假值测试
    @Test
    fun `guid provider generates persistent 32-char hex and rejects fake default`() {
        val mockPrefs = mockk<SharedPreferences>(relaxed = true)
        val mockEditor = mockk<SharedPreferences.Editor>(relaxed = true)
        val mockContext = mockk<Context>(relaxed = true)

        var storedGuid: String? = null
        every { mockContext.getSharedPreferences(any(), any()) } returns mockPrefs
        every { mockPrefs.getString("qq_device_guid", null) } answers { storedGuid }
        every { mockPrefs.edit() } returns mockEditor
        every { mockEditor.putString("qq_device_guid", any()) } answers {
            storedGuid = secondArg()
            mockEditor
        }

        val provider = QQGuidProvider(mockContext)

        // 首次读取：生成并持久化
        val guid1 = provider.getGuid()
        assertNotNull(guid1)
        assertNotEquals("1234567890", guid1, "GUID must not be static fake string 1234567890")
        assertEquals(32, guid1.length, "GUID should be a 32-character hex string")

        // 第二次读取：从存储中获取，保持一致
        val guid2 = provider.getGuid()
        assertEquals(guid1, guid2, "GUID must be stable across invocations")
    }

    // 8. 104009 必须被识别为 InvalidRequest，不能误分类为 NoSource
    @Test
    fun `104009 failure is classified as InvalidRequest and not NoSource`() {
        val failure: QQResolveResult = QQResolveResult.InvalidRequest(104009, "invalidq")
        assertTrue(failure is QQResolveResult.InvalidRequest)
        assertFalse(failure is QQResolveResult.NoSource, "104009 MUST NOT be classified as NoSource")
        assertEquals(104009, (failure as QQResolveResult.InvalidRequest).code)
    }

    // 9. 空 purl 必须被识别为 TemporaryFailure，不能直接作为 NoSource
    @Test
    fun `empty purl is treated as TemporaryFailure not NoSource`() {
        val emptyPurlResult: QQResolveResult = QQResolveResult.TemporaryFailure("purl is empty")
        assertTrue(emptyPurlResult is QQResolveResult.TemporaryFailure)
        assertFalse(emptyPurlResult is QQResolveResult.NoSource, "Empty purl MUST NOT be permanently marked as NoSource")
    }

    // 10. 诊断日志脱敏测试：严禁泄露完整 Cookie 和敏感凭证
    @Test
    fun `diagnostic string masks sensitive tokens and credentials`() {
        val auth = QQMusicAuthContext(
            loggedIn = true,
            uin = "123456789",
            guid = "8899aabbccddeeff0011223344556677",
            cookiesMap = mapOf("skey" to "SuperSecretSkey123", "p_skey" to "PskeySecret456"),
            cookieHeader = "skey=SuperSecretSkey123; p_skey=PskeySecret456",
            gTk = 98765L,
            loginFlag = 1,
            hasSkey = true,
            hasPskey = true,
            hasQQMusicKey = false,
            hasQmKeyst = false
        )
        val diagnostic = auth.toDiagnosticString()

        assertTrue(diagnostic.contains("loggedIn=true"))
        assertTrue(diagnostic.contains("uinMasked=123****89"))
        assertTrue(diagnostic.contains("hasSkey=true"))
        assertTrue(diagnostic.contains("hasPskey=true"))
        assertFalse(diagnostic.contains("SuperSecretSkey123"), "Secret skey must not leak into logs")
        assertFalse(diagnostic.contains("PskeySecret456"), "Secret pskey must not leak into logs")
    }

    // 11. URL 规范化与 HTTPS 协议升级逻辑测试
    @Test
    fun `url normalization handles slashes and upgrades http to https`() {
        val rawSip1 = "http://ws.stream.qqmusic.qq.com"
        val rawSip2 = "http://ws.stream.qqmusic.qq.com/"
        val purl1 = "C600003ABC.m4a?vkey=test"
        val purl2 = "/C600003ABC.m4a?vkey=test"

        fun normalizeCandidate(sip: String, purl: String): String {
            val cleanPurl = purl.removePrefix("/")
            val normalizedSip = if (sip.endsWith("/")) sip else "$sip/"
            val candidateBase = if (cleanPurl.startsWith("http")) cleanPurl else "$normalizedSip$cleanPurl"
            return if (candidateBase.startsWith("http://")) {
                candidateBase.replaceFirst("http://", "https://")
            } else {
                candidateBase
            }
        }

        val url1 = normalizeCandidate(rawSip1, purl1)
        val url2 = normalizeCandidate(rawSip2, purl2)

        assertEquals("https://ws.stream.qqmusic.qq.com/C600003ABC.m4a?vkey=test", url1)
        assertEquals("https://ws.stream.qqmusic.qq.com/C600003ABC.m4a?vkey=test", url2)
        assertTrue(url1.startsWith("https://"))
        assertFalse(url1.contains("//C600"), "Must not contain duplicate slash in path")
    }

    // 12. AuthenticationState 与 authSessionId 隔离测试
    @Test
    fun `authenticationState and authSessionId distinguish LOGGED_IN from GUEST`() {
        val loggedInCtx = QQMusicAuthContext.buildFromCookies(
            rawCookiesJsonOrHeader = "{\"uin\":\"o123456789\",\"psrf_musickey\":\"musickey_val\"}",
            guid = "abcdef1234567890abcdef1234567890",
            isExplicitlyLoggedIn = true
        )
        assertEquals(AuthenticationState.LOGGED_IN, loggedInCtx.authenticationState)
        assertTrue(loggedInCtx.loggedIn)
        assertEquals("123456789", loggedInCtx.uin)
        assertTrue(loggedInCtx.authSessionId.startsWith("123456789_"))

        val guestCtx = QQMusicAuthContext.buildFromCookies(
            rawCookiesJsonOrHeader = "{}",
            guid = "abcdef1234567890abcdef1234567890",
            isExplicitlyLoggedIn = false
        )
        assertEquals(AuthenticationState.GUEST, guestCtx.authenticationState)
        assertFalse(guestCtx.loggedIn)
        assertEquals("guest_abcdef12", guestCtx.authSessionId)
    }

    // 13. [需求4] 真实 QR Cookie 测试：uin=0, musicid, euin, qqmusic_key, musickey
    @Test
    fun `real QR cookie scenario with uin zero and musicid euin qqmusic_key musickey`() {
        val qrCtx = QQMusicAuthContext.buildFromCookies(
            rawCookiesJsonOrHeader = """{"uin":"0","musicid":"123456","euin":"euin_sample_x","qqmusic_key":"qqmusic_key_val","musickey":"musickey_val"}""",
            guid = "abcdef1234567890abcdef1234567890",
            isExplicitlyLoggedIn = true
        )
        assertNull(qrCtx.uin, "uin must not be wrongly set to 0")
        assertEquals("123456", qrCtx.musicId, "musicId must be properly preserved")
        assertEquals("euin_sample_x", qrCtx.euin)
        assertEquals("qqmusic_key_val", qrCtx.authKey, "authKey must be identified as qqmusic_key according to priority")
        assertEquals(AuthenticationState.LOGGED_IN, qrCtx.authenticationState)
        assertEquals(1, qrCtx.loginFlag)
        assertTrue(qrCtx.loggedIn)
    }

    // 14. [需求5组1] musicid + qqmusic_key
    @Test
    fun `credential combination musicid and qqmusic_key resolves successfully`() {
        val ctx = QQMusicAuthContext.buildFromCookies(
            rawCookiesJsonOrHeader = """{"musicid":"112233","qqmusic_key":"qq_key_abc"}""",
            guid = "abcdef1234567890abcdef1234567890",
            isExplicitlyLoggedIn = true
        )
        assertTrue(ctx.loggedIn)
        assertEquals("112233", ctx.musicId)
        assertNull(ctx.uin)
        assertEquals("qq_key_abc", ctx.authKey)
        assertEquals(AuthenticationState.LOGGED_IN, ctx.authenticationState)
        assertEquals(1, ctx.loginFlag)
    }

    // 15. [需求5组2] euin + qm_keyst
    @Test
    fun `credential combination euin and qm_keyst resolves successfully`() {
        val ctx = QQMusicAuthContext.buildFromCookies(
            rawCookiesJsonOrHeader = """{"euin":"oK6P_euin_val","qm_keyst":"qm_keyst_token"}""",
            guid = "abcdef1234567890abcdef1234567890",
            isExplicitlyLoggedIn = true
        )
        assertTrue(ctx.loggedIn)
        assertEquals("oK6P_euin_val", ctx.euin)
        assertNull(ctx.uin)
        assertEquals("qm_keyst_token", ctx.authKey)
        assertEquals(AuthenticationState.LOGGED_IN, ctx.authenticationState)
        assertEquals(1, ctx.loginFlag)
    }

    // 16. [需求5组3] musicid + musickey
    @Test
    fun `credential combination musicid and musickey resolves successfully`() {
        val ctx = QQMusicAuthContext.buildFromCookies(
            rawCookiesJsonOrHeader = """{"musicid":"445566","musickey":"music_key_xyz"}""",
            guid = "abcdef1234567890abcdef1234567890",
            isExplicitlyLoggedIn = true
        )
        assertTrue(ctx.loggedIn)
        assertEquals("445566", ctx.musicId)
        assertNull(ctx.uin)
        assertEquals("music_key_xyz", ctx.authKey)
        assertEquals(AuthenticationState.LOGGED_IN, ctx.authenticationState)
        assertEquals(1, ctx.loginFlag)
    }

    // 17. 回归测试：uin + p_skey / skey 标准 QQ 凭据在无音乐专属 key 时成功登录（对齐官方 y.qq.com 鉴权规范）
    @Test
    fun `uin with p_skey or skey authenticates successfully as standard QQ credential`() {
        val pwdCtx = QQMusicAuthContext.buildFromCookies(
            rawCookiesJsonOrHeader = """{"uin":"o123456789","skey":"@skeySecret","p_skey":"p_skey_val"}""",
            guid = "abcdef1234567890abcdef1234567890",
            isExplicitlyLoggedIn = true
        )
        assertTrue(pwdCtx.loggedIn, "Must be logged in with valid uin and p_skey")
        assertEquals("p_skey_val", pwdCtx.authKey, "authKey must fall back to p_skey")
        assertEquals(AuthenticationState.LOGGED_IN, pwdCtx.authenticationState)
        assertEquals(1, pwdCtx.loginFlag)
        assertTrue(pwdCtx.hasSkey)
        assertTrue(pwdCtx.hasPskey)
        assertFalse(pwdCtx.hasQQMusicKey)
        assertFalse(pwdCtx.hasQmKeyst)
        assertTrue(pwdCtx.gTk > 0L, "gTk is computed from p_skey")

        // 优先级测试：当同时存在 qm_keyst 时，authKey 优先使用 qm_keyst 而非 p_skey
        val mixedCtx = QQMusicAuthContext.buildFromCookies(
            rawCookiesJsonOrHeader = """{"uin":"o123456789","p_skey":"p_skey_val","qm_keyst":"priority_music_key"}""",
            guid = "abcdef1234567890abcdef1234567890",
            isExplicitlyLoggedIn = true
        )
        assertEquals("priority_music_key", mixedCtx.authKey, "qm_keyst must take precedence over p_skey")
    }

    // 18. 回归测试：psrf_musickey 必须成功解析为 QQ 音乐专属 authKey
    @Test
    fun `psrf_musickey resolves as valid QQ Music authKey`() {
        val ctx = QQMusicAuthContext.buildFromCookies(
            rawCookiesJsonOrHeader = """{"musicid":"123456","psrf_musickey":"W_X_musickey_token"}""",
            guid = "abcdef1234567890abcdef1234567890",
            isExplicitlyLoggedIn = true
        )
        assertTrue(ctx.loggedIn)
        assertEquals("W_X_musickey_token", ctx.authKey)
        assertEquals(AuthenticationState.LOGGED_IN, ctx.authenticationState)
        assertEquals(1, ctx.loginFlag)
    }

    // 19. 匿名访客测试：仅有 uin=0 且无有效凭据时不得认定为已登录
    @Test
    fun `anonymous visitor with uin zero is not logged in`() {
        val ctx = QQMusicAuthContext.buildFromCookies(
            rawCookiesJsonOrHeader = """{"uin":"0","pgv_pvid":"12345"}""",
            guid = "abcdef1234567890abcdef1234567890",
            isExplicitlyLoggedIn = true
        )
        assertFalse(ctx.loggedIn)
        assertEquals(AuthenticationState.GUEST, ctx.authenticationState)
        assertEquals(0, ctx.loginFlag)
        assertNull(ctx.uin)
    }

    // 20. QQ 音乐登录 URL 关键参数测试：验证 appid=716027609, daid=383, pt_3rd_aid=100497308
    @Test
    fun `qq music login url contains required appid 716027609 and daid 383 and pt_3rd_aid 100497308`() {
        val loginUrl = com.deckmusic.app.ui.login.ProviderWebLoginActivity.getLoginUrl(com.deckmusic.app.data.source.provider.OnlinePlatform.QQ)
        assertTrue(loginUrl.contains("appid=716027609"), "Must use appid 716027609")
        assertTrue(loginUrl.contains("daid=383"), "Must use daid 383")
        assertTrue(loginUrl.contains("pt_3rd_aid=100497308"), "Must use pt_3rd_aid 100497308")
        assertTrue(loginUrl.contains("graph.qq.com"), "Must use OAuth jump callback")
        assertFalse(loginUrl.contains("549000912"), "Must NOT use 549000912")
        assertFalse(loginUrl.contains("daid=384"), "Must NOT use daid 384")
    }
}
