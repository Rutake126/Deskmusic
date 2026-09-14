package com.deckmusic.app.ui.login

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import java.io.ByteArrayInputStream
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import com.deckmusic.app.data.source.provider.OnlinePlatform
import com.deckmusic.app.data.source.provider.account.QQLoginDiagnostics
import com.deckmusic.app.data.source.provider.account.QQMusicAuthContext
import com.deckmusic.app.ui.theme.DeckmusicTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

@OptIn(ExperimentalMaterial3Api::class)
class ProviderWebLoginActivity : ComponentActivity() {

    private lateinit var platform: OnlinePlatform
    private lateinit var loginUrl: String
    private lateinit var webView: WebView
    private var statusMessage by mutableStateOf("正在加载官方登录页面...")
    private var isFinishedWithSuccess = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val platformName = intent.getStringExtra(EXTRA_PLATFORM).orEmpty()
        platform = try {
            OnlinePlatform.valueOf(platformName)
        } catch (e: Exception) {
            OnlinePlatform.QQ
        }
        loginUrl = intent.getStringExtra(EXTRA_LOGIN_URL) ?: getLoginUrl(platform)

        if (platform == OnlinePlatform.QQ) {
            QQLoginDiagnostics.newSession()
            QQLoginDiagnostics.log("WEBVIEW_CREATED")
        }

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)

        val userAgent = if (platform == OnlinePlatform.BILIBILI) {
            "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
        } else {
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
        }

        if (platform == OnlinePlatform.QQ) {
            QQLoginDiagnostics.logWebViewConfig(
                jsEnabled = true,
                domStorageEnabled = true,
                thirdPartyCookies = true,
                mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW,
                userAgent = userAgent,
            )
        }

        webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.allowFileAccess = true
            settings.allowContentAccess = true
            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            settings.userAgentString = userAgent
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.loadsImagesAutomatically = true
            settings.blockNetworkImage = false
            cookieManager.setAcceptThirdPartyCookies(this, true)
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                    val msg = consoleMessage?.message()
                    val level = consoleMessage?.messageLevel()?.name ?: "UNKNOWN"
                    // 原始 Logcat 全量输出（保留调试能力）
                    Log.d("WebLoginConsole", "$level: $msg")
                    // QQ 平台：过滤关键词上报到诊断日志
                    if (platform == OnlinePlatform.QQ) {
                        QQLoginDiagnostics.logJsConsoleIfRelevant(level, msg)
                    }
                    return super.onConsoleMessage(consoleMessage)
                }

                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    super.onProgressChanged(view, newProgress)
                    if (platform == OnlinePlatform.QQ) {
                        QQLoginDiagnostics.logWebViewProgress(newProgress, view?.url)
                    }
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val reqUrl = request?.url?.toString().orEmpty()
                    if (reqUrl.contains("localhost", ignoreCase = true) || reqUrl.contains("127.0.0.1")) {
                        return WebResourceResponse(
                            "text/plain",
                            "UTF-8",
                            404,
                            "Not Found",
                            null,
                            ByteArrayInputStream(ByteArray(0))
                        )
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    if (platform == OnlinePlatform.QQ) {
                        QQLoginDiagnostics.logPageStartedWithClass(url)
                    }
                }

                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    return handleUrlOverride(request.url.toString())
                }

                @Suppress("DEPRECATION")
                override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
                    return handleUrlOverride(url)
                }

                override fun onPageFinished(view: WebView, url: String?) {
                    super.onPageFinished(view, url)
                    if (platform == OnlinePlatform.QQ) {
                        QQLoginDiagnostics.logPageFinishedWithClass(url)
                    }
                    cookieManager.flush()

                    val cls = if (platform == OnlinePlatform.QQ) QQLoginDiagnostics.classifyQQUrl(url) else ""

                    // ptlogin2 页面加载完成后：注入自适应 CSS 杜绝裁剪，让原生二维码清晰居中呈现
                    if (platform == OnlinePlatform.QQ &&
                        (cls == "URL_PTLOGIN2" || cls == "URL_XUI_PTLOGIN2" ||
                         cls == "URL_UI_PTLOGIN2" || cls == "URL_SSL_PTLOGIN2")
                    ) {
                        QQLoginDiagnostics.log("PTLOGIN2_PAGE_LOADED injecting_qr_fix_css")
                        view.evaluateJavascript("""
                            (function() {
                                // 1. 注入自适应 CSS：针对父级容器解除固定尺寸与 overflow:hidden 限制，杜绝边缘裁剪
                                var style = document.getElementById('deck_qr_fix_style');
                                if (!style) {
                                    style = document.createElement('style');
                                    style.id = 'deck_qr_fix_style';
                                    style.innerHTML = `
                                        #qlogin, #qlogin_show, #qlogin_list, #qr_area, .qr_area, .qr_step {
                                            display: block !important;
                                            width: auto !important;
                                            max-width: 100% !important;
                                            height: auto !important;
                                            overflow: visible !important;
                                            text-align: center !important;
                                            margin: 0 auto !important;
                                            visibility: visible !important;
                                            opacity: 1 !important;
                                        }
                                        #qrlogin_img, .qrImg {
                                            display: block !important;
                                            width: 180px !important;
                                            height: 180px !important;
                                            max-width: 80vw !important;
                                            max-height: 80vw !important;
                                            margin: 8px auto !important;
                                            visibility: visible !important;
                                            opacity: 1 !important;
                                            background-color: #ffffff !important;
                                            border-radius: 8px !important;
                                            border: 1px solid #e0e0e0 !important;
                                            padding: 6px !important;
                                            box-sizing: border-box !important;
                                        }
                                        .qrlogin_step2, .qrlogin_step3 {
                                            text-align: center !important;
                                            margin: 10px auto !important;
                                        }
                                    `;
                                    (document.head || document.documentElement).appendChild(style);
                                }

                                // 2. 单次温和激活，避免节流报错，不启动任何竞争定时器
                                if (window.pt && window.pt.plogin) {
                                    try {
                                        window.pt.plogin.qrloginGetTime = 0;
                                        if (typeof window.pt.plogin.begin_qrlogin === 'function') {
                                            window.pt.plogin.begin_qrlogin();
                                        }
                                    } catch(e) {}
                                }
                            })()
                        """.trimIndent(), null)
                        statusMessage = "二维码已就绪：点击[截图并打开QQ扫码]，在手机QQ扫一扫中选[相册]识别确认；或用另一台设备直接扫码"
                    }

                    // y.qq.com 主页加载完成后：延迟 4s 再检查 Cookie（给 JS Token 交换时间）
                    if (cls == "URL_QQMUSIC_HOME" || cls == "URL_QQMUSIC") {
                        QQLoginDiagnostics.log("QR_CALLBACK_QQMUSIC_LOADED will_delay_4s_before_cookie_check")
                        lifecycleScope.launch {
                            delay(4000)
                            cookieManager.flush()
                            checkAndFinishWithCookies(url, auto = true)
                        }
                    } else {
                        checkAndFinishWithCookies(url, auto = true)
                    }
                }

                // ── 错误回调（扫码后请求失败的关键诊断点）──────────────────
                @Suppress("DEPRECATION")
                override fun onReceivedError(
                    view: WebView?,
                    errorCode: Int,
                    description: String?,
                    failingUrl: String?,
                ) {
                    super.onReceivedError(view, errorCode, description, failingUrl)
                    if (platform == OnlinePlatform.QQ) {
                        QQLoginDiagnostics.logWebViewError(errorCode, description, failingUrl)
                    }
                }

                override fun onReceivedError(
                    view: WebView,
                    request: WebResourceRequest,
                    error: WebResourceError,
                ) {
                    super.onReceivedError(view, request, error)
                    if (platform == OnlinePlatform.QQ) {
                        // 只对主文档错误（isForMainFrame）上报，忽略子资源噪音
                        if (request.isForMainFrame) {
                            QQLoginDiagnostics.logWebViewError(
                                errorCode   = error.errorCode,
                                description = error.description?.toString(),
                                rawUrl      = request.url.toString(),
                            )
                        }
                    }
                }

                override fun onReceivedHttpError(
                    view: WebView,
                    request: WebResourceRequest,
                    errorResponse: WebResourceResponse,
                ) {
                    super.onReceivedHttpError(view, request, errorResponse)
                    if (platform == OnlinePlatform.QQ && request.isForMainFrame) {
                        QQLoginDiagnostics.logWebViewHttpError(
                            statusCode = errorResponse.statusCode,
                            rawUrl     = request.url.toString(),
                        )
                    }
                }

                override fun onReceivedSslError(
                    view: WebView?,
                    handler: SslErrorHandler?,
                    error: SslError?,
                ) {
                    if (platform == OnlinePlatform.QQ) {
                        QQLoginDiagnostics.logWebViewSslError(
                            errorCode = error?.primaryError ?: -1,
                            rawUrl    = error?.url,
                        )
                    }
                    // 注意：此处继续 proceed 会降低安全性；只在调试阶段记录并放行
                    handler?.proceed()
                }
            }
        }

        // 启动后台协程轮询 Cookie 与二维码 DOM 状态机，解决扫码后 iframe 未触发顶层 onPageFinished 无法自动完成的问题
        var pollCounter = 0
        lifecycleScope.launch {
            while (isActive && !isFinishing && !isDestroyed) {
                delay(1200)
                pollCounter++
                val currentUrl = if (::webView.isInitialized) webView.url else null
                if (platform == OnlinePlatform.QQ) {
                    if (::webView.isInitialized && !isFinishedWithSuccess) {
                        webView.evaluateJavascript("""
                            (function() {
                                var s3 = document.getElementById('qrlogin_step3');
                                var s2 = document.getElementById('qrlogin_step2');
                                var inv = document.getElementById('qr_invalid');
                                if (s3 && (s3.offsetWidth > 0 || s3.offsetHeight > 0 || window.getComputedStyle(s3).display !== 'none')) return 'CONFIRMED';
                                if (s2 && (s2.offsetWidth > 0 || s2.offsetHeight > 0 || window.getComputedStyle(s2).display !== 'none')) return 'SCANNED';
                                if (inv && (inv.offsetWidth > 0 || inv.offsetHeight > 0 || window.getComputedStyle(inv).display !== 'none')) return 'EXPIRED';
                                return 'WAITING';
                            })()
                        """.trimIndent()) { stateJson ->
                            val state = stateJson?.trim('"') ?: "WAITING"
                            when (state) {
                                "SCANNED" -> statusMessage = "已扫码，请在手机 QQ 上点击[允许登录]确认授权"
                                "CONFIRMED" -> statusMessage = "已确认授权，正在同步 QQ 音乐凭据..."
                                "EXPIRED" -> statusMessage = "二维码已失效，请点击下方[刷新二维码]重新获取"
                                "WAITING" -> {
                                    if (statusMessage.startsWith("正在加载") || statusMessage.contains("已失效")) {
                                        statusMessage = "二维码已就绪：点击[截图并打开QQ扫码]，在手机QQ扫一扫中选[相册]识别确认；或用另一台设备直接扫码"
                                    }
                                }
                            }
                        }
                        // 主动推进腾讯官方扫码状态检查，毫秒级感知手机端已确认授权
                        triggerQrLoginSubmit()
                    }

                    // 每轮都记录详细 tick 信息（扫码确认后状态机卡死定位）
                    val cookieManager2 = CookieManager.getInstance()
                    val quickCookieStr = cookieManager2.getCookie("https://graph.qq.com/").orEmpty() + "; " + cookieManager2.getCookie("https://y.qq.com/").orEmpty()
                    val hasQrCookie  = quickCookieStr.contains("qrsig") || quickCookieStr.contains("pt4_token") || quickCookieStr.contains("p_skey")
                    val hasMusicId   = quickCookieStr.contains("psrf_musickey") || quickCookieStr.contains("musicid") || quickCookieStr.contains("euin") || quickCookieStr.contains("qqmusic_key")
                    QQLoginDiagnostics.logPollTick(
                        tick             = pollCounter,
                        rawUrl           = currentUrl,
                        cookieCount      = if (quickCookieStr.isNotBlank()) quickCookieStr.split(";").size else 0,
                        hasQrCookie      = hasQrCookie,
                        hasMusicIdCookie = hasMusicId,
                    )
                }
                checkAndFinishWithCookies(currentUrl, auto = true)
            }
        }

        setContent {
            DeckmusicTheme {
                Scaffold(
                    topBar = {
                        CenterAlignedTopAppBar(
                            title = {
                                Text(
                                    text = "登录 ${platform.displayName} 官方账号",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            },
                            navigationIcon = {
                                IconButton(onClick = {
                                    setResult(RESULT_CANCELED)
                                    finish()
                                }) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "返回",
                                    )
                                }
                            },
                            actions = {
                                IconButton(onClick = {
                                    if (::webView.isInitialized) {
                                        webView.reload()
                                        Toast.makeText(this@ProviderWebLoginActivity, "正在重新加载登录页面...", Toast.LENGTH_SHORT).show()
                                    }
                                }) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "刷新",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                TextButton(onClick = { checkAndFinishWithCookies(webView.url, auto = false) }) {
                                    Text("完成", color = MaterialTheme.colorScheme.primary)
                                }
                            },
                            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                            ),
                        )
                    },
                ) { paddingValues ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(paddingValues)
                            .background(MaterialTheme.colorScheme.background),
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = statusMessage,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        AndroidView(
                            factory = { webView },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        )
                        if (platform == OnlinePlatform.QQ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 3.dp,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    OutlinedButton(
                                        onClick = { refreshQrCode() },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text(
                                            text = "刷新二维码",
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                        )
                                    }

                                    Button(
                                        onClick = { captureAndOpenQQScan() },
                                        modifier = Modifier.weight(1.3f),
                                    ) {
                                        Text(
                                            text = "截图并打开QQ扫码",
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (platform == OnlinePlatform.QQ) {
            QQLoginDiagnostics.log("WEBVIEW_LOAD_INITIAL url=${QQLoginDiagnostics.sanitizeUrl(loginUrl)}")
        }
        webView.loadUrl(loginUrl, mapOf("User-Agent" to userAgent))
    }

    override fun onResume() {
        super.onResume()
        if (platform == OnlinePlatform.QQ) QQLoginDiagnostics.logActivityLifecycle("ON_RESUME")
        if (::webView.isInitialized) {
            webView.onResume()
            webView.resumeTimers()
            CookieManager.getInstance().flush()
            if (platform == OnlinePlatform.QQ) {
                triggerQrLoginSubmit()
            }
            checkAndFinishWithCookies(webView.url, auto = true)
        }
    }

    override fun onPause() {
        super.onPause()
        if (platform == OnlinePlatform.QQ) QQLoginDiagnostics.logActivityLifecycle("ON_PAUSE")
        // QQ 扫码模式下避免 webView.onPause()，防止切去手机 QQ 扫码确认时冻结 JS 定时器和网络轮询
        if (platform != OnlinePlatform.QQ && ::webView.isInitialized) {
            webView.onPause()
        }
    }

    override fun onStop() {
        super.onStop()
        if (platform == OnlinePlatform.QQ) QQLoginDiagnostics.logActivityLifecycle("ON_STOP")
    }

    override fun onStart() {
        super.onStart()
        if (platform == OnlinePlatform.QQ) QQLoginDiagnostics.logActivityLifecycle("ON_START")
    }

    private fun handleUrlOverride(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        if (platform == OnlinePlatform.QQ) {
            QQLoginDiagnostics.logUrlRedirectWithClass(url)
        }

        // intent:// 协议解析唤起
        if (url.startsWith("intent://", ignoreCase = true)) {
            try {
                val intent = Intent.parseUri(url, Intent.URI_INTENT_SCHEME).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(intent)
                if (platform == OnlinePlatform.QQ) {
                    QQLoginDiagnostics.log("INTENT_SCHEME_INVOKED_SUCCESS url=${QQLoginDiagnostics.sanitizeUrl(url)}")
                }
                return true
            } catch (e: Exception) {
                if (platform == OnlinePlatform.QQ) {
                    QQLoginDiagnostics.log("INTENT_SCHEME_INVOKE_FAILED error=${e.message}")
                }
                return true
            }
        }

        // 非 http/https 协议（如 wtloginmqq, mqqapi, mqq, weixin 等）进行拦截并唤起外部 App
        val isHttpOrHttps = url.startsWith("http://", ignoreCase = true) ||
                url.startsWith("https://", ignoreCase = true)
        if (!isHttpOrHttps) {
            try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(intent)
                if (platform == OnlinePlatform.QQ) {
                    QQLoginDiagnostics.log("SCHEME_INVOKED_SUCCESS url=${QQLoginDiagnostics.sanitizeUrl(url)}")
                }
                return true
            } catch (e: Exception) {
                if (platform == OnlinePlatform.QQ) {
                    QQLoginDiagnostics.log("SCHEME_INVOKE_FAILED error=${e.message} url=${QQLoginDiagnostics.sanitizeUrl(url)}")
                }
                Toast.makeText(this@ProviderWebLoginActivity, "未找到可处理该操作的应用(如手机QQ)", Toast.LENGTH_SHORT).show()
                return true
            }
        }
        return false
    }

    private fun captureAndOpenQQScan() {
        try {
            if (!::webView.isInitialized || webView.width <= 0 || webView.height <= 0) {
                Toast.makeText(this, "登录页面还在加载中，请稍候...", Toast.LENGTH_SHORT).show()
                return
            }
            val bitmap = Bitmap.createBitmap(webView.width, webView.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            webView.draw(canvas)

            val filename = "QQ_QR_${System.currentTimeMillis()}.png"
            val contentValues = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/DeckMusic")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
            if (uri != null) {
                contentResolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    contentValues.clear()
                    contentValues.put(MediaStore.Images.Media.IS_PENDING, 0)
                    contentResolver.update(uri, contentValues, null, null)
                }
                Toast.makeText(
                    this,
                    "二维码已保存到相册！正在打开QQ扫一扫，请点击右上角[相册]选择识别",
                    Toast.LENGTH_LONG
                ).show()

                openQQScan()
            } else {
                Toast.makeText(this, "保存截图到相册失败", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Log.e("WebLogin", "保存二维码失败", e)
            Toast.makeText(this, "保存二维码失败: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openQQScan() {
        val scanSchemes = listOf(
            "mqqapi://qrcode/scan_qrcode?version=1&src_type=app",
            "mqqapi://qrcode/scan_qrcode",
            "mqq://qrcode/scan_qrcode",
        )
        for (scheme in scanSchemes) {
            try {
                val scanIntent = Intent(Intent.ACTION_VIEW, Uri.parse(scheme)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(scanIntent)
                QQLoginDiagnostics.log("QQ_SCAN_SCHEME_INVOKED url=${QQLoginDiagnostics.sanitizeUrl(scheme)}")
                return
            } catch (e: Exception) {
                QQLoginDiagnostics.log("QQ_SCAN_SCHEME_FAILED error=${e.message} url=${QQLoginDiagnostics.sanitizeUrl(scheme)}")
            }
        }

        try {
            val qqIntent = packageManager.getLaunchIntentForPackage("com.tencent.mobileqq")
                ?: packageManager.getLaunchIntentForPackage("com.tencent.tim")
            if (qqIntent != null) {
                startActivity(qqIntent)
                Toast.makeText(this, "已打开QQ，请进入[扫一扫]->[相册]选择刚保存的二维码", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this, "未检测到手机QQ，请手动打开QQ扫码", Toast.LENGTH_LONG).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "未检测到手机QQ，请手动打开QQ扫码", Toast.LENGTH_LONG).show()
        }
    }

    private fun refreshQrCode(showToast: Boolean = true) {
        if (!::webView.isInitialized) return
        statusMessage = "正在刷新二维码，请稍候..."
        webView.evaluateJavascript("""
            (function() {
                try {
                    if (window.pt && window.pt.plogin && typeof window.pt.plogin.begin_qrlogin === 'function') {
                        window.pt.plogin.qrloginGetTime = 0;
                        window.pt.plogin.begin_qrlogin();
                    } else {
                        location.reload();
                    }
                } catch(e) {
                    location.reload();
                }
            })()
        """.trimIndent()) {
            if (showToast) {
                Toast.makeText(this@ProviderWebLoginActivity, "已触发二维码刷新", Toast.LENGTH_SHORT).show()
            }
            statusMessage = "二维码已就绪：点击[截图并打开QQ扫码]，在手机QQ扫一扫中选[相册]识别确认；或用另一台设备直接扫码"
        }
    }

    private fun triggerQrLoginSubmit() {
        if (!::webView.isInitialized) return
        webView.evaluateJavascript("""
            (function() {
                try {
                    if (window.pt && window.pt.plogin && typeof window.pt.plogin.qrlogin_submit === 'function') {
                        window.pt.plogin.qrlogin_submit();
                    }
                } catch(e) {}
            })()
        """.trimIndent(), null)
    }

    private fun checkAndFinishWithCookies(currentUrl: String?, auto: Boolean) {
        val cookieManager = CookieManager.getInstance()
        cookieManager.flush()

        val cookies = collectCookies(currentUrl)
        val hasCandidate = hasRequiredCookies(platform, cookies)

        if (platform == OnlinePlatform.QQ) {
            val qrSuccess = !cookies["psrf_musickey"].isNullOrBlank() || !cookies["qm_keyst"].isNullOrBlank() || !cookies["qqmusic_key"].isNullOrBlank() || !cookies["musickey"].isNullOrBlank() || !cookies["psrf_qqaccess_token"].isNullOrBlank() || !cookies["p_skey"].isNullOrBlank() || !cookies["skey"].isNullOrBlank()
            val webLoginState = (currentUrl?.contains("y.qq.com") == true) && ((!cookies["uin"].isNullOrBlank() && cookies["uin"] != "0") || !cookies["musicid"].isNullOrBlank() || !cookies["euin"].isNullOrBlank())
            val isCredentialValid = if (hasCandidate) extractAndValidateCredential(platform, cookies) else false
            QQLoginDiagnostics.logTriState(qrSuccess, webLoginState, isCredentialValid)

            if (isCredentialValid) {
                isFinishedWithSuccess = true
                Log.d("WebLogin", "[QR_LOGIN_SUCCESS] webViewUrl=$currentUrl")
                QQLoginDiagnostics.log("LOGIN_COMPLETE")
                QQLoginDiagnostics.printDiagnosticSummary()
                statusMessage = "登录成功，正在同步凭证..."
                val cookiesJson = JSONObject(cookies as Map<*, *>).toString()
                val intent = Intent().apply {
                    putExtra(EXTRA_PLATFORM, platform.name)
                    putExtra(EXTRA_COOKIES_JSON, cookiesJson)
                    putExtra(EXTRA_SESSION_ID, QQLoginDiagnostics.currentSessionId)
                }
                setResult(RESULT_OK, intent)
                finish()
                return
            }
        } else if (hasCandidate) {
            val isCredentialValid = extractAndValidateCredential(platform, cookies)
            if (isCredentialValid) {
                Log.d("WebLogin", "[QR_LOGIN_SUCCESS] webViewUrl=$currentUrl")
                statusMessage = "登录成功，正在同步凭证..."
                val cookiesJson = JSONObject(cookies as Map<*, *>).toString()
                val intent = Intent().apply {
                    putExtra(EXTRA_PLATFORM, platform.name)
                    putExtra(EXTRA_COOKIES_JSON, cookiesJson)
                }
                setResult(RESULT_OK, intent)
                finish()
                return
            }
        }

        if (!auto) {
            val hint = when (platform) {
                OnlinePlatform.QQ -> {
                    val hasAccount = listOf(
                        "wxuin", "uin", "p_uin", "music_uin", "pt2gguin", "listen_uin", "login_uin", "euin", "qq_uin",
                        "musicid", "openid", "psrf_qqopenid", "o_cookie"
                    ).any { k ->
                        !cookies[k].isNullOrBlank() && cookies[k] != "0"
                    }
                    val hasToken = listOf(
                        "qm_keyst", "qqmusic_key", "musickey",
                        "psrf_musickey", "psrf_qqaccess_token", "p_skey", "skey"
                    ).any { k ->
                        !cookies[k].isNullOrBlank()
                    }
                    if (hasAccount && !hasToken) {
                        "已识别到账号信息，但登录安全凭据尚未同步完成，请稍候或在页面中确认授权"
                    } else if (!hasAccount && hasToken) {
                        "已获取安全凭据，但尚未绑定有效账号标识，请在页面中确认登录状态"
                    } else {
                        "未检测到有效 QQ 音乐登录凭证，请在手机 QQ 中确认完成授权"
                    }
                }
                OnlinePlatform.NETEASE -> "未检测到有效网易云账号凭证(MUSIC_U)，请在页面中完成登录"
                OnlinePlatform.BILIBILI -> "未检测到有效 B站账号凭证(SESSDATA)，请在页面中完成登录"
                else -> "未检测到有效登录凭据，请先在页面中完成官方账号登录"
            }
            Toast.makeText(this, hint, Toast.LENGTH_SHORT).show()
        } else {
            if (statusMessage.startsWith("正在加载") || statusMessage.startsWith("等待登录") || statusMessage.startsWith("已获取")) {
                statusMessage = if (cookies.isEmpty()) {
                    "等待登录，请在下方网页中完成官方账号登录"
                } else {
                    "已获取 ${cookies.size} 项 Cookie，登录成功后将自动关闭"
                }
            }
        }
    }

    private fun extractAndValidateCredential(platform: OnlinePlatform, cookies: Map<String, String>): Boolean {
        return when (platform) {
            OnlinePlatform.QQ -> {
                val uin = QQMusicAuthContext.parseUin(cookies)
                val musicId = cookies["musicid"]?.trim()?.takeIf { it.isNotBlank() && it != "0" }
                val openId = (cookies["psrf_qqopenid"] ?: cookies["openid"])?.trim()?.takeIf { it.isNotBlank() }
                val euin = cookies["euin"]?.trim()?.takeIf { it.isNotBlank() && it != "0" }
                val authKey = cookies["qm_keyst"]?.takeIf { it.isNotBlank() }
                    ?: cookies["qqmusic_key"]?.takeIf { it.isNotBlank() }
                    ?: cookies["musickey"]?.takeIf { it.isNotBlank() }
                    ?: cookies["psrf_musickey"]?.takeIf { it.isNotBlank() }
                    ?: cookies["psrf_qqaccess_token"]?.takeIf { it.isNotBlank() }
                    ?: cookies["p_skey"]?.takeIf { it.isNotBlank() }
                    ?: cookies["skey"]?.takeIf { it.isNotBlank() }
                val hasAccount = (!uin.isNullOrBlank() && uin != "0") || !musicId.isNullOrBlank() || !openId.isNullOrBlank() || !euin.isNullOrBlank()
                val hasKey = !authKey.isNullOrBlank()
                val isValid = hasAccount && hasKey

                QQLoginDiagnostics.logCredentialExtraction(cookies, uin, musicId, openId, euin, authKey, isValid)
                isValid
            }
            OnlinePlatform.NETEASE -> !cookies["MUSIC_U"].isNullOrBlank()
            OnlinePlatform.BILIBILI -> !cookies["SESSDATA"].isNullOrBlank()
            OnlinePlatform.YOUTUBE -> !cookies["SAPISID"].isNullOrBlank() || !cookies["HSID"].isNullOrBlank() || cookies.isNotEmpty()
            else -> cookies.isNotEmpty()
        }
    }

    private fun collectCookies(currentUrl: String?): Map<String, String> {
        val result = linkedMapOf<String, String>()
        val cookieManager = CookieManager.getInstance()
        val domainList = listOf(
            "y.qq.com",
            "u.y.qq.com",
            "c.y.qq.com",
            "i.y.qq.com",
            "qq.com",
            "music.qq.com",
            "im.qq.com",
            "ptlogin2.qq.com",
            "ptlogin2.y.qq.com",
            "graph.qq.com",
            "xui.ptlogin2.qq.com",
            "ssl.ptlogin2.qq.com",
            "ui.ptlogin2.qq.com",
            "music.163.com",
            "passport.bilibili.com",
            "bilibili.com",
            "music.youtube.com",
        )
        val urls = mutableSetOf<String>()
        urls.add(loginUrl)
        currentUrl?.let { urls.add(it) }
        if (::webView.isInitialized) {
            webView.url?.let { urls.add(it) }
        }
        domainList.forEach { d ->
            urls.add("https://$d/")
            urls.add("https://$d")
            urls.add("http://$d/")
            urls.add("http://$d")
        }
        urls.add("https://y.qq.com/n/ryqq/")
        urls.add("https://y.qq.com/portal/")
        // ptlogin2 路径级别的 Cookie（以 /cgi-bin/ 为 path 设置的）
        urls.add("https://xui.ptlogin2.qq.com/cgi-bin/xlogin")
        urls.add("https://xui.ptlogin2.qq.com/cgi-bin/")
        urls.add("https://ptlogin2.qq.com/cgi-bin/")
        urls.add("https://ssl.ptlogin2.qq.com/cgi-bin/")

        urls.forEach { url ->
            val cookieStr = cookieManager.getCookie(url)
            if (!cookieStr.isNullOrBlank()) {
                cookieStr.split(";").forEach { part ->
                    val pieces = part.split("=", limit = 2)
                    if (pieces.size == 2) {
                        val k = pieces[0].trim()
                        val v = pieces[1].trim()
                        if (k.isNotBlank()) {
                            val existing = result[k]
                            // 只保护 Credential 关键字段：避免有效值被 null、空字符串或 "0" 覆写；其余正常覆盖更新
                            if (k in PROTECTED_CREDENTIAL_KEYS && !existing.isNullOrBlank() && existing != "0" && (v.isBlank() || v == "0")) {
                                // 保护已有有效凭证
                            } else if (v.isNotBlank()) {
                                result[k] = v
                            }
                        }
                    }
                }
            }
        }

        if (platform == OnlinePlatform.QQ) {
            val domainCounts = mutableMapOf<String, Int>()
            domainList.forEach { d ->
                val cStr = cookieManager.getCookie("https://$d/")
                val count = if (!cStr.isNullOrBlank()) cStr.split(";").count { it.contains("=") } else 0
                domainCounts[d] = count
            }
            QQLoginDiagnostics.logCookieCollection(domainCounts, result)
        }

        return result
    }

    private fun hasRequiredCookies(platform: OnlinePlatform, cookies: Map<String, String>): Boolean {
        return when (platform) {
            OnlinePlatform.QQ -> {
                val hasAccount = listOf(
                    "wxuin", "uin", "p_uin", "music_uin", "pt2gguin", "listen_uin", "login_uin", "euin", "qq_uin",
                    "musicid", "openid", "psrf_qqopenid", "o_cookie"
                ).any { k ->
                    !cookies[k].isNullOrBlank() && cookies[k] != "0"
                }
                val hasToken = listOf(
                    "qm_keyst",
                    "qqmusic_key",
                    "musickey",
                    "psrf_musickey",
                    "psrf_qqaccess_token",
                    "p_skey",
                    "skey",
                ).any { k ->
                    !cookies[k].isNullOrBlank()
                }
                hasAccount && hasToken
            }
            OnlinePlatform.NETEASE -> {
                cookies.containsKey("MUSIC_U")
            }
            OnlinePlatform.BILIBILI -> {
                cookies.containsKey("SESSDATA")
            }
            OnlinePlatform.YOUTUBE -> {
                cookies.containsKey("SAPISID") || cookies.containsKey("HSID") || cookies.isNotEmpty()
            }
            else -> cookies.isNotEmpty()
        }
    }

    override fun onDestroy() {
        if (platform == OnlinePlatform.QQ && !isFinishedWithSuccess) {
            QQLoginDiagnostics.log("LOGIN_CANCELLED_OR_DESTROYED")
            QQLoginDiagnostics.printDiagnosticSummary()
        }
        CookieManager.getInstance().flush()
        if (::webView.isInitialized) {
            webView.destroy()
        }
        super.onDestroy()
    }

    companion object {
        const val EXTRA_PLATFORM = "extra_platform"
        const val EXTRA_LOGIN_URL = "extra_login_url"
        const val EXTRA_COOKIES_JSON = "extra_cookies_json"
        const val EXTRA_SESSION_ID = "extra_session_id"
        private const val QQ_QR_SHOW_URL = "https://ssl.ptlogin2.qq.com/ptqrshow?appid=716027609&e=2&l=M&s=3&d=72&v=4&daid=383&pt_3rd_aid=100497308"

        private val PROTECTED_CREDENTIAL_KEYS = setOf(
            "uin", "wxuin", "p_uin", "music_uin", "pt2gguin", "listen_uin", "login_uin", "euin", "qq_uin",
            "musicid", "openid", "psrf_qqopenid", "psrf_qqunionid",
            "qm_keyst", "qqmusic_key", "musickey", "psrf_musickey", "psrf_qqaccess_token", "p_skey", "skey", "pt4_token"
        )

        fun getLoginUrl(platform: OnlinePlatform): String = when (platform) {
            OnlinePlatform.QQ -> "https://xui.ptlogin2.qq.com/cgi-bin/xlogin?appid=716027609&daid=383&style=33&login_text=%E7%99%BB%E5%BD%95&hide_title_bar=1&hide_border=1&target=self&s_url=https%3A%2F%2Fgraph.qq.com%2Foauth2.0%2Flogin_jump&pt_3rd_aid=100497308&enable_qlogin=0&pt_disable_pwd=1&pt_hide_uinlist=1"
            OnlinePlatform.NETEASE -> "https://music.163.com"
            OnlinePlatform.BILIBILI -> "https://passport.bilibili.com/h5-app/passport/login?gourl=https%3A%2F%2Fm.bilibili.com%2F"
            OnlinePlatform.YOUTUBE -> "https://music.youtube.com"
            else -> "https://xui.ptlogin2.qq.com/cgi-bin/xlogin?appid=716027609&daid=383&style=33&login_text=%E7%99%BB%E5%BD%95&hide_title_bar=1&hide_border=1&target=self&s_url=https%3A%2F%2Fgraph.qq.com%2Foauth2.0%2Flogin_jump&pt_3rd_aid=100497308&enable_qlogin=0&pt_disable_pwd=1&pt_hide_uinlist=1"
        }

        fun createIntent(context: Context, platform: OnlinePlatform): Intent {
            return Intent(context, ProviderWebLoginActivity::class.java).apply {
                putExtra(EXTRA_PLATFORM, platform.name)
                putExtra(EXTRA_LOGIN_URL, getLoginUrl(platform))
            }
        }

        fun clearWebLoginState() {
            CookieManager.getInstance().apply {
                removeAllCookies(null)
                flush()
            }
            WebStorage.getInstance().deleteAllData()
        }
    }
}
