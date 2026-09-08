package com.deckmusic.app.ui.login

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.deckmusic.app.data.source.provider.OnlinePlatform
import com.deckmusic.app.ui.theme.DeckmusicTheme
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
class ProviderWebLoginActivity : ComponentActivity() {

    private lateinit var platform: OnlinePlatform
    private lateinit var loginUrl: String
    private lateinit var webView: WebView
    private var statusMessage by mutableStateOf("正在加载官方登录页面...")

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

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)

        val userAgent = if (platform == OnlinePlatform.BILIBILI) {
            "Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
        } else {
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
        }

        webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.userAgentString = userAgent
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            cookieManager.setAcceptThirdPartyCookies(this, true)
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) {
                    super.onPageFinished(view, url)
                    cookieManager.flush()
                    checkAndFinishWithCookies(url, auto = true)
                }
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
                    }
                }
            }
        }

        webView.loadUrl(loginUrl, mapOf("User-Agent" to userAgent))
    }

    private fun checkAndFinishWithCookies(currentUrl: String?, auto: Boolean) {
        val cookies = collectCookies(currentUrl)
        val hasCredentials = hasRequiredCookies(platform, cookies)

        if (hasCredentials) {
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

        if (!auto) {
            if (cookies.isNotEmpty()) {
                val cookiesJson = JSONObject(cookies as Map<*, *>).toString()
                val intent = Intent().apply {
                    putExtra(EXTRA_PLATFORM, platform.name)
                    putExtra(EXTRA_COOKIES_JSON, cookiesJson)
                }
                setResult(RESULT_OK, intent)
                finish()
            } else {
                Toast.makeText(this, "未检测到有效登录 Cookie，请先在页面中登录", Toast.LENGTH_SHORT).show()
            }
        } else {
            statusMessage = if (cookies.isEmpty()) {
                "等待登录，请在下方网页中完成官方账号登录"
            } else {
                "已获取 ${cookies.size} 项 Cookie，登录成功后将自动关闭"
            }
        }
    }

    private fun collectCookies(currentUrl: String?): Map<String, String> {
        val result = linkedMapOf<String, String>()
        val cookieManager = CookieManager.getInstance()
        val urls = listOfNotNull(
            loginUrl,
            currentUrl,
            webView.url,
            "https://y.qq.com",
            "https://music.163.com",
            "https://passport.bilibili.com",
            "https://bilibili.com",
            "https://music.youtube.com",
        )
        urls.forEach { url ->
            cookieManager.getCookie(url)?.split(";")?.forEach { part ->
                val pieces = part.split("=", limit = 2)
                if (pieces.size == 2) {
                    val k = pieces[0].trim()
                    val v = pieces[1].trim()
                    if (k.isNotBlank() && v.isNotBlank()) {
                        result[k] = v
                    }
                }
            }
        }
        return result
    }

    private fun hasRequiredCookies(platform: OnlinePlatform, cookies: Map<String, String>): Boolean {
        return when (platform) {
            OnlinePlatform.QQ -> {
                cookies.containsKey("qqmusic_key") &&
                    (cookies.containsKey("wxuin") || cookies.containsKey("uin"))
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

        fun getLoginUrl(platform: OnlinePlatform): String = when (platform) {
            OnlinePlatform.QQ -> "https://y.qq.com"
            OnlinePlatform.NETEASE -> "https://music.163.com"
            OnlinePlatform.BILIBILI -> "https://passport.bilibili.com/h5-app/passport/login?gourl=https%3A%2F%2Fm.bilibili.com%2F"
            OnlinePlatform.YOUTUBE -> "https://music.youtube.com"
            else -> "https://y.qq.com"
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
