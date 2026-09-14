package com.deckmusic.app.data.source.provider.account

import android.net.Uri
import android.util.Log
import com.deckmusic.app.util.AppLogCollector
import java.util.UUID

/**
 * QQ 扫码登录全链路脱敏诊断监控系统。
 *
 * 核心原则：
 * 1. 唯一 Session ID 串联全生命周期流程；
 * 2. 严禁打印 Cookie value、Token、密钥或包含敏感参数的完整 URL；
 * 3. 明确区分三层成功状态：QR_AUTH_SUCCESS、WEB_LOGIN_STATE、CREDENTIAL_VALID；
 * 4. 追踪 Cookie 数量与 Diff（定位 18 -> 9 丢失点）；
 * 5. 追踪 AuthContext 实例生命周期（定位 GUEST / 缓存复用问题）；
 * 6. 生成标准脱敏诊断摘要 (QQ LOGIN DIAGNOSTIC SUMMARY)。
 */
object QQLoginDiagnostics {

    private const val TAG = "QQLogin"

    @Volatile
    var currentSessionId: String = generateSessionId()
        private set

    // 前一次采集到的 Cookie 键值长度映射（仅存储 key -> length，严禁存 value）
    private val previousCookieLengths = mutableMapOf<String, Int>()

    // 当前诊断会话指标快照
    @Volatile var qrAuthSuccess: Boolean = false
    @Volatile var webLoginState: Boolean = false
    @Volatile var webviewCookieCount: Int = 0
    @Volatile var webviewIdentityPresent: Boolean = false
    @Volatile var webviewAuthKeyPresent: Boolean = false
    @Volatile var credentialConstructed: Boolean = false
    @Volatile var credentialValid: Boolean = false
    @Volatile var accountLoginCalled: Boolean = false
    @Volatile var accountLoginSuccess: Boolean = false
    @Volatile var authContextCookieCount: Int = 0
    @Volatile var authContextState: String = "UNKNOWN"
    @Volatile var authContextReused: Boolean = false
    @Volatile var vkeyLoggedIn: Boolean = false
    @Volatile var failureStage: String = "NONE"
    @Volatile var failureReason: String = "NONE"

    fun newSession(): String {
        currentSessionId = generateSessionId()
        synchronized(previousCookieLengths) {
            previousCookieLengths.clear()
        }
        resetMetrics()
        log("LOGIN_PAGE_OPEN")
        return currentSessionId
    }

    fun setSessionId(sessionId: String) {
        if (sessionId.isNotBlank()) {
            currentSessionId = sessionId
        }
    }

    private fun generateSessionId(): String {
        return UUID.randomUUID().toString().replace("-", "").take(6).uppercase()
    }

    fun resetMetrics() {
        qrAuthSuccess = false
        webLoginState = false
        webviewCookieCount = 0
        webviewIdentityPresent = false
        webviewAuthKeyPresent = false
        credentialConstructed = false
        credentialValid = false
        accountLoginCalled = false
        accountLoginSuccess = false
        authContextCookieCount = 0
        authContextState = "UNKNOWN"
        authContextReused = false
        vkeyLoggedIn = false
        failureStage = "NONE"
        failureReason = "NONE"
    }

    /**
     * 基础日志输出（同时发送到 Logcat 和内置 AppLogCollector）
     */
    fun log(message: String) {
        val formatted = "[QQLogin][session=$currentSessionId] $message"
        Log.d(TAG, formatted)
        try {
            AppLogCollector.append(TAG, formatted)
        } catch (_: Throwable) {}
    }

    /**
     * URL 安全脱敏：仅输出 scheme、host 与 path，剔除所有 query 与 hash
     */
    fun sanitizeUrl(rawUrl: String?): String {
        if (rawUrl.isNullOrBlank()) return "empty"
        return try {
            val uri = Uri.parse(rawUrl)
            val scheme = uri.scheme.orEmpty()
            val host = uri.host.orEmpty()
            val path = uri.path.orEmpty()
            if (scheme.isNotBlank() || host.isNotBlank()) {
                "scheme=$scheme host=$host path=$path"
            } else {
                "host=none path=$rawUrl"
            }
        } catch (_: Throwable) {
            "unparseable_url"
        }
    }

    /**
     * 记录 WebView 生命周期相关事件
     */
    fun logWebViewLoadStart(rawUrl: String?) {
        log("WEBVIEW_LOAD_START ${sanitizeUrl(rawUrl)}")
    }

    fun logWebViewLoadFinish(rawUrl: String?) {
        log("WEBVIEW_LOAD_FINISH ${sanitizeUrl(rawUrl)}")
    }

    fun logWebViewRedirect(rawUrl: String?) {
        log("WEBVIEW_REDIRECT ${sanitizeUrl(rawUrl)}")
    }

    /**
     * 记录三层独立状态
     */
    fun logTriState(qrSuccess: Boolean, webState: Boolean, credValid: Boolean) {
        qrAuthSuccess = qrSuccess
        webLoginState = webState
        credentialValid = credValid
        log("QR_AUTH_SUCCESS=$qrSuccess")
        log("WEB_LOGIN_STATE=$webState")
        log("CREDENTIAL_VALID=$credValid")
    }

    /**
     * 记录 Cookie 采集、域统计与增量变化 (Diff)
     */
    fun logCookieCollection(
        domainCounts: Map<String, Int>,
        currentCookies: Map<String, String>,
    ) {
        log("COOKIE_COLLECTION_START")
        domainCounts.forEach { (domain, count) ->
            if (count > 0) {
                log("domain=$domain count=$count")
            }
        }

        webviewCookieCount = currentCookies.size

        // 记录重点关注 Cookie 属性（绝不输出 value）
        val inspectedKeys = listOf(
            "uin", "wxuin", "p_uin", "music_uin", "pt2gguin", "listen_uin", "login_uin", "euin", "qq_uin",
            "musicid", "openid", "psrf_qqopenid", "o_cookie",
            "qm_keyst", "qqmusic_key", "musickey", "p_skey", "skey", "pt4_token", "openkey", "psrf_musickey"
        )
        inspectedKeys.forEach { key ->
            val value = currentCookies[key]
            if (value != null) {
                val isZero = value == "0" || value.all { it == '0' }
                log("COOKIE: name=$key present=true length=${value.length} zero=$isZero")
            }
        }

        // 记录快照
        val sortedKeys = currentCookies.keys.sorted()
        log("COOKIE_SNAPSHOT count=${currentCookies.size} keys=[${sortedKeys.joinToString(", ")}]")

        // 记录 DIFF
        synchronized(previousCookieLengths) {
            val prevKeys = previousCookieLengths.keys
            val currKeys = currentCookies.keys

            val addedKeys = currKeys - prevKeys
            val removedKeys = prevKeys - currKeys
            val changed = mutableListOf<String>()

            currKeys.intersect(prevKeys).forEach { k ->
                val oldLen = previousCookieLengths[k] ?: 0
                val newLen = currentCookies[k]?.length ?: 0
                if (oldLen != newLen) {
                    changed.add("name=$k oldLength=$oldLen newLength=$newLen")
                }
            }

            if (addedKeys.isNotEmpty() || removedKeys.isNotEmpty() || changed.isNotEmpty() || previousCookieLengths.isEmpty()) {
                log("COOKIE_DIFF added=[${addedKeys.joinToString(", ")}] removed=[${removedKeys.joinToString(", ")}] changed=[${changed.joinToString(", ")}]")
            }

            previousCookieLengths.clear()
            currentCookies.forEach { (k, v) ->
                previousCookieLengths[k] = v.length
            }
        }

        // 记录 UIN 与标识状态
        val uinVal = currentCookies["uin"]
        val uinPresent = !uinVal.isNullOrBlank()
        val uinType = when {
            !uinPresent -> "NONE"
            uinVal == "0" || uinVal?.all { it == '0' } == true -> "ZERO"
            else -> "VALID"
        }
        val musicidPresent = !currentCookies["musicid"].isNullOrBlank() && currentCookies["musicid"] != "0"
        val euinPresent = !currentCookies["euin"].isNullOrBlank() && currentCookies["euin"] != "0"
        val openidPresent = !(currentCookies["psrf_qqopenid"] ?: currentCookies["openid"]).isNullOrBlank()

        log("UIN_STATE uin: present=$uinPresent valueType=$uinType, musicid: present=$musicidPresent, euin: present=$euinPresent, openid: present=$openidPresent")

        log("COOKIE_COLLECTION_FINISH count=${currentCookies.size}")
    }

    /**
     * 记录 Credential 提取前后的诊断数据
     */
    fun logCredentialExtraction(
        cookies: Map<String, String>,
        uin: String?,
        musicId: String?,
        openId: String?,
        euin: String?,
        authKey: String?,
        isValid: Boolean,
    ) {
        log("[CREDENTIAL] EXTRACTION_START")

        val uinPresent = !uin.isNullOrBlank() && uin != "0"
        val musicIdPresent = !musicId.isNullOrBlank()
        val euinPresent = !euin.isNullOrBlank()
        val openIdPresent = !openId.isNullOrBlank()
        val psrfOpenIdPresent = !cookies["psrf_qqopenid"].isNullOrBlank()
        val oCookiePresent = !cookies["o_cookie"].isNullOrBlank()

        log("[CREDENTIAL] identityCandidates: uin=$uinPresent, musicid=$musicIdPresent, euin=$euinPresent, openid=$openIdPresent, psrf_qqopenid=$psrfOpenIdPresent, o_cookie=$oCookiePresent")

        val qmKeystPresent = !cookies["qm_keyst"].isNullOrBlank()
        val qqmusicKeyPresent = !cookies["qqmusic_key"].isNullOrBlank()
        val musickeyPresent = !cookies["musickey"].isNullOrBlank()
        val psrfMusickeyPresent = !cookies["psrf_musickey"].isNullOrBlank()

        log("[CREDENTIAL] authKeyCandidates: qm_keyst=$qmKeystPresent, qqmusic_key=$qqmusicKeyPresent, musickey=$musickeyPresent, psrf_musickey=$psrfMusickeyPresent")

        val identitySource = when {
            uinPresent -> "uin"
            musicIdPresent -> "musicid"
            euinPresent -> "euin"
            openIdPresent -> "openid"
            else -> "NONE"
        }

        if (identitySource == "NONE") {
            log("[CREDENTIAL] identitySource=NONE reason=NO_VALID_IDENTITY")
        } else {
            log("[CREDENTIAL] identitySource=$identitySource")
        }

        val authKeySource = when {
            qmKeystPresent -> "qm_keyst"
            qqmusicKeyPresent -> "qqmusic_key"
            musickeyPresent -> "musickey"
            psrfMusickeyPresent -> "psrf_musickey"
            !cookies["p_skey"].isNullOrBlank() -> "p_skey"
            !cookies["skey"].isNullOrBlank() -> "skey"
            !cookies["psrf_qqaccess_token"].isNullOrBlank() -> "psrf_qqaccess_token"
            else -> "NONE"
        }

        val authKeyPresent = !authKey.isNullOrBlank()
        val authKeyLength = authKey?.length ?: 0
        log("[CREDENTIAL] authKeySource=$authKeySource authKeyPresent=$authKeyPresent authKeyLength=$authKeyLength")

        val identityPresent = (identitySource != "NONE")
        webviewIdentityPresent = identityPresent
        webviewAuthKeyPresent = authKeyPresent
        credentialConstructed = true
        credentialValid = isValid

        val authState = if (isValid) "LOGGED_IN" else "GUEST"
        val loginFlag = if (isValid) 1 else 0

        val failureReason = when {
            isValid -> "NONE"
            !identityPresent && !authKeyPresent -> "NO_IDENTITY_AND_NO_AUTH_KEY"
            !identityPresent -> "NO_IDENTITY"
            !authKeyPresent -> "NO_AUTH_KEY"
            else -> "VALIDATION_FAILED"
        }

        if (!isValid) {
            this.failureStage = "CREDENTIAL_EXTRACTION"
            this.failureReason = failureReason
        }

        log("[CREDENTIAL_RESULT] identityPresent=$identityPresent authKeyPresent=$authKeyPresent credentialConstructed=true credentialValid=$isValid authenticationState=$authState loginFlag=$loginFlag failureReason=$failureReason")
        log("CREDENTIAL_EXTRACTION_FINISH valid=$isValid")
    }

    /**
     * 记录 OnlineAccountManager 操作
     */
    fun logAccountLoginStart(platform: String, inputCookieCount: Int, keys: List<String>) {
        accountLoginCalled = true
        log("[ACCOUNT] LOGIN_START platform=$platform inputCookieCount=$inputCookieCount cookieKeys=[${keys.sorted().joinToString(", ")}]")
    }

    fun logAccountLoginResult(
        success: Boolean,
        reason: String,
        inputCookieCount: Int,
        normalizedCookieCount: Int,
        storedCookieCount: Int,
    ) {
        accountLoginSuccess = success
        if (!success) {
            failureStage = "ACCOUNT_MANAGER"
            failureReason = reason
        }
        log("[ACCOUNT] LOGIN_RESULT success=$success reason=$reason inputCookieCount=$inputCookieCount normalizedCookieCount=$normalizedCookieCount storedCookieCount=$storedCookieCount")
    }

    /**
     * 记录 AuthContext 构建与生命周期
     */
    fun logAuthContextCreate(
        cookieCount: Int,
        keys: List<String>,
        uinPresent: Boolean,
        musicIdPresent: Boolean,
        euinPresent: Boolean,
        openIdPresent: Boolean,
        authKeySource: String,
        authenticationState: String,
        loginFlag: Int,
        isReused: Boolean = false,
    ) {
        authContextCookieCount = cookieCount
        authContextState = authenticationState
        authContextReused = isReused

        log("[AUTH_CONTEXT] ${if (isReused) "INSTANCE_REUSE" else "INSTANCE_CREATE"}")
        log("[AUTH_CONTEXT] CREATE cookieCount=$cookieCount cookieKeys=[${keys.sorted().joinToString(", ")}]")
        log("[AUTH_CONTEXT] uinPresent=$uinPresent musicIdPresent=$musicIdPresent euinPresent=$euinPresent openIdPresent=$openIdPresent")
        log("[AUTH_CONTEXT] authKeySource=$authKeySource authenticationState=$authenticationState loginFlag=$loginFlag")
    }

    /**
     * 记录 QQMusicSource 中发起 VKEY 鉴权请求时的状态
     */
    fun logVkeyAuthContext(
        loggedIn: Boolean,
        loginFlag: Int,
        uinPresent: Boolean,
        musicIdPresent: Boolean,
        authKeySource: String,
        authKeyPresent: Boolean,
        cookieCount: Int,
        authContextState: String,
    ) {
        vkeyLoggedIn = loggedIn
        log("[VKEY] AUTH_CONTEXT loggedIn=$loggedIn loginFlag=$loginFlag uinPresent=$uinPresent musicIdPresent=$musicIdPresent authKeySource=$authKeySource authKeyPresent=$authKeyPresent cookieCount=$cookieCount")
        if (!loggedIn) {
            log("[VKEY] AUTH_CONTEXT authContextState=$authContextState")
            if (failureStage == "NONE") {
                failureStage = "VKEY_LAYER"
                failureReason = "AUTH_CONTEXT_NOT_LOGGED_IN"
            }
        }
    }

    fun logVkeyRequestAuth(authstPresent: Boolean, authstLength: Int) {
        log("[VKEY] REQUEST_AUTH authstPresent=$authstPresent authstLength=$authstLength")
    }

    // =====================================================
    // WebView 全链路诊断（扫码确认后 URL/错误/配置追踪）
    // =====================================================

    /** WebView 错误回调 */
    fun logWebViewError(errorCode: Int, description: String?, rawUrl: String?) {
        val sanitized = sanitizeUrl(rawUrl)
        log("WEBVIEW_ERROR code=$errorCode desc=${description?.take(120)} $sanitized")
        if (failureStage == "NONE") {
            failureStage = "WEBVIEW_ERROR"
            failureReason = "HTTP_OR_NET_ERROR code=$errorCode"
        }
    }

    /** HTTP 错误（4xx/5xx） */
    fun logWebViewHttpError(statusCode: Int, rawUrl: String?) {
        val sanitized = sanitizeUrl(rawUrl)
        log("WEBVIEW_HTTP_ERROR statusCode=$statusCode $sanitized")
    }

    /** SSL 证书错误 */
    fun logWebViewSslError(errorCode: Int, rawUrl: String?) {
        val sanitized = sanitizeUrl(rawUrl)
        log("WEBVIEW_SSL_ERROR errorCode=$errorCode $sanitized")
    }

    /** 页面加载进度 */
    fun logWebViewProgress(progress: Int, rawUrl: String?) {
        if (progress == 100 || progress % 25 == 0) {
            val sanitized = sanitizeUrl(rawUrl)
            log("WEBVIEW_PROGRESS progress=$progress $sanitized")
        }
    }

    /**
     * 对 URL 进行 QQ 登录语义分类，输出易读的阶段标签。
     * 只分析 host + path，不打印 query 参数。
     */
    fun classifyQQUrl(rawUrl: String?): String {
        if (rawUrl.isNullOrBlank()) return "URL_EMPTY"
        return try {
            val uri = android.net.Uri.parse(rawUrl)
            val host = uri.host.orEmpty().lowercase()
            val path = uri.path.orEmpty().lowercase()
            when {
                host.contains("ptlogin2") && (path.contains("qrlogin") || path.contains("ptqrlogin")) ->
                    "URL_PTQRLOGIN"
                host.contains("ptlogin2") && path.contains("check_sig") ->
                    "URL_CHECK_SIG"
                host.contains("ptlogin2") && path.contains("qrbind") ->
                    "URL_QRBIND"
                host.contains("ptlogin2") && path.contains("ptuiCB") ->
                    "URL_PTUICB"
                host.contains("ptlogin2") ->
                    "URL_PTLOGIN2"
                host.contains("xui.ptlogin2") ->
                    "URL_XUI_PTLOGIN2"
                host.contains("ssl.ptlogin2") ->
                    "URL_SSL_PTLOGIN2"
                host.contains("ui.ptlogin2") ->
                    "URL_UI_PTLOGIN2"
                host.contains("graph.qq.com") ->
                    "URL_GRAPH_QQ"
                host == "y.qq.com" && (path.startsWith("/n/ryqq") || path.startsWith("/portal")) ->
                    "URL_QQMUSIC_HOME"
                host.contains("y.qq.com") ->
                    "URL_QQMUSIC"
                host.contains("qq.com") ->
                    "URL_QQ_COM"
                else -> "URL_OTHER host=$host path=$path"
            }
        } catch (_: Throwable) {
            "URL_PARSE_FAIL"
        }
    }

    /** 带语义分类的 URL 跳转日志 */
    fun logUrlRedirectWithClass(rawUrl: String?) {
        val sanitized = sanitizeUrl(rawUrl)
        val cls = classifyQQUrl(rawUrl)
        log("WEBVIEW_REDIRECT [$cls] $sanitized")

        // 检测关键 QR 回调路径
        when (cls) {
            "URL_PTQRLOGIN"  -> log("QR_STATUS state=PTQRLOGIN_REQUEST")
            "URL_CHECK_SIG"  -> log("QR_STATUS state=CHECK_SIG")
            "URL_QRBIND"     -> log("QR_STATUS state=QRBIND")
            "URL_PTUICB"     -> log("QR_STATUS state=PTUICB_CALLBACK")
            "URL_QQMUSIC_HOME" -> log("QR_STATUS state=REDIRECTED_TO_QQMUSIC")
        }
    }

    /** 带语义分类的 onPageStarted */
    fun logPageStartedWithClass(rawUrl: String?) {
        val sanitized = sanitizeUrl(rawUrl)
        val cls = classifyQQUrl(rawUrl)
        log("WEBVIEW_PAGE_STARTED [$cls] $sanitized")
    }

    /** 带语义分类的 onPageFinished */
    fun logPageFinishedWithClass(rawUrl: String?) {
        val sanitized = sanitizeUrl(rawUrl)
        val cls = classifyQQUrl(rawUrl)
        log("WEBVIEW_PAGE_FINISHED [$cls] $sanitized")
        when (cls) {
            "URL_QQMUSIC_HOME" -> log("QR_STATUS state=PAGE_LOADED_QQMUSIC_HOME")
            "URL_CHECK_SIG"    -> log("QR_STATUS state=CHECK_SIG_PAGE_LOADED")
            "URL_PTQRLOGIN"    -> log("QR_STATUS state=PTQRLOGIN_PAGE_LOADED")
        }
    }

    /** JS Console 登录关键词检测（仅过滤与 QQ 登录相关的关键日志，去除噪音） */
    fun logJsConsoleIfRelevant(level: String, message: String?) {
        if (message.isNullOrBlank()) return
        val msg = message.lowercase()
        val isRelevant = msg.contains("login") || msg.contains("qr") ||
                msg.contains("ptui") || msg.contains("success") ||
                msg.contains("error") || msg.contains("check_sig") ||
                msg.contains("expired") || msg.contains("timeout") ||
                msg.contains("callback") || msg.contains("ptuicb") ||
                msg.contains("scanstate") || msg.contains("qqlogin")
        if (isRelevant) {
            // 仅截取前 200 字符防止泄露 token
            val truncated = message.take(200)
            log("JS_CONSOLE [$level] $truncated")
        }
    }

    /** JS 登录回调事件（由 addJavascriptInterface 或 evaluateJavascript 观察到）*/
    fun logJsLoginCallback(callbackType: String, data: String? = null) {
        log("JS_LOGIN_CALLBACK_RECEIVED type=$callbackType data=${data?.take(100) ?: "null"}")
    }

    /** WebView 配置快照（仅在 onCreate 记录一次）*/
    fun logWebViewConfig(
        jsEnabled: Boolean,
        domStorageEnabled: Boolean,
        thirdPartyCookies: Boolean,
        mixedContentMode: Int,
        userAgent: String,
    ) {
        log("WEBVIEW_CONFIG javaScriptEnabled=$jsEnabled domStorageEnabled=$domStorageEnabled thirdPartyCookies=$thirdPartyCookies mixedContentMode=$mixedContentMode uaSnippet=${userAgent.take(60)}")
    }

    /** Activity 生命周期打点 */
    fun logActivityLifecycle(event: String) {
        log("ACTIVITY $event")
    }

    /**
     * Poll tick 详情日志（每轮都记录，不做压缩）。
     * 包含当前 URL 分类与 Cookie 数量，用于发现扫码确认后状态机卡死位置。
     */
    fun logPollTick(tick: Int, rawUrl: String?, cookieCount: Int, hasQrCookie: Boolean, hasMusicIdCookie: Boolean) {
        val cls = classifyQQUrl(rawUrl)
        log("QR_POLL_TICK tick=$tick [$cls] cookieCount=$cookieCount hasQrCookie=$hasQrCookie hasMusicIdCookie=$hasMusicIdCookie")
    }

    /**
     * 打印最终诊断摘要
     */
    fun printDiagnosticSummary() {
        val summary = buildString {
            appendLine()
            appendLine("==================================================")
            appendLine("QQ LOGIN DIAGNOSTIC SUMMARY")
            appendLine("==================================================")
            appendLine("session=$currentSessionId")
            appendLine()
            appendLine("QR_AUTH_SUCCESS=$qrAuthSuccess")
            appendLine("WEB_LOGIN_STATE=$webLoginState")
            appendLine()
            appendLine("WEBVIEW_COOKIE_COUNT=$webviewCookieCount")
            appendLine("WEBVIEW_IDENTITY_PRESENT=$webviewIdentityPresent")
            appendLine("WEBVIEW_AUTHKEY_PRESENT=$webviewAuthKeyPresent")
            appendLine()
            appendLine("CREDENTIAL_CONSTRUCTED=$credentialConstructed")
            appendLine("CREDENTIAL_VALID=$credentialValid")
            appendLine()
            appendLine("ACCOUNT_LOGIN_CALLED=$accountLoginCalled")
            appendLine("ACCOUNT_LOGIN_SUCCESS=$accountLoginSuccess")
            appendLine()
            appendLine("AUTH_CONTEXT_COOKIE_COUNT=$authContextCookieCount")
            appendLine("AUTH_CONTEXT_STATE=$authContextState")
            appendLine("AUTH_CONTEXT_REUSED=$authContextReused")
            appendLine()
            appendLine("VKEY_LOGGED_IN=$vkeyLoggedIn")
            appendLine()
            appendLine("FAILURE_STAGE=$failureStage")
            appendLine("FAILURE_REASON=$failureReason")
            appendLine("==================================================")
        }
        Log.i(TAG, summary)
        try {
            AppLogCollector.append(TAG, summary)
        } catch (_: Throwable) {}
    }
}
