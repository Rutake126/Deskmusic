package com.deckmusic.app.data.source.js

import android.content.Context
import android.util.Log
import android.webkit.WebSettings
import android.webkit.WebView
import com.deckmusic.app.data.model.CustomSource
import com.deckmusic.app.data.model.SourceChannel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 基于 Android Headless WebView 的 JavaScript 音源虚拟机引擎。
 * 完整支持洛雪 (LX Music) 规范音源脚本执行、动态直链解析与 Native 网络代理。
 */
@Singleton
class JsSourceEngine @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    companion object {
        private const val TAG = "JsSourceEngine"
    }

    private val engineScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var webView: WebView? = null
    private var nativeBridge: JsNativeBridge? = null

    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val _engineStatus = MutableStateFlow("引擎待就绪")
    val engineStatus: StateFlow<String> = _engineStatus.asStateFlow()

    private val _activeSource = MutableStateFlow<CustomSource?>(null)
    val activeSource: StateFlow<CustomSource?> = _activeSource.asStateFlow()

    // 等待脚本 inited 的 Deferred
    private var pendingInitDeferred: CompletableDeferred<Pair<Boolean, String>>? = null

    // 等待业务请求 (如 musicUrl) 的 Deferred 映射表
    private val pendingRequestMap = ConcurrentHashMap<String, CompletableDeferred<String?>>()

    init {
        com.deckmusic.app.data.source.SourceResolver.jsEngineProvider = { this }
        engineScope.launch {
            initWebView()
        }
    }

    private suspend fun initWebView() = withContext(Dispatchers.Main) {
        if (webView != null) return@withContext
        try {
            nativeBridge = JsNativeBridge(
                onInitResult = { success, payloadJson ->
                    Log.d(TAG, "[Bridge] onInitResult success=$success, payload=$payloadJson")
                    pendingInitDeferred?.complete(success to payloadJson)
                },
                onRequestResult = { reqId, success, payload ->
                    Log.d(TAG, "[Bridge] onRequestResult reqId=$reqId, success=$success, payload=$payload")
                    val deferred = pendingRequestMap.remove(reqId)
                    if (deferred != null) {
                        if (success && payload.isNotBlank()) {
                            deferred.complete(payload)
                        } else {
                            deferred.complete(null)
                        }
                    }
                },
                onHttpFetch = { reqId, optionsJson ->
                    engineScope.launch(Dispatchers.IO) {
                        executeNativeHttp(reqId, optionsJson)
                    }
                },
                onLog = { level, msg ->
                    when (level.lowercase()) {
                        "warn" -> Log.w(TAG, "[JS] $msg")
                        "error" -> Log.e(TAG, "[JS] $msg")
                        else -> Log.d(TAG, "[JS] $msg")
                    }
                }
            )

            webView = WebView(context).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                addJavascriptInterface(nativeBridge!!, "_nativeBridge")
            }
            _engineStatus.value = "JS 虚拟机就绪"
            Log.i(TAG, "Headless WebView JavaScript 运行环境初始化成功")
        } catch (e: Exception) {
            Log.e(TAG, "初始化 WebView JS 引擎失败: ${e.message}", e)
            _engineStatus.value = "初始化失败: ${e.message}"
        }
    }

    /**
     * 加载并运行音源脚本，等待 JS 端发送 inited 注册事件。
     */
    suspend fun loadScript(
        scriptContent: String,
        fallbackMeta: CustomSource? = null
    ): Result<CustomSource> = withContext(Dispatchers.Main) {
        initWebView()
        val wv = webView ?: return@withContext Result.failure(IllegalStateException("WebView 实例未就绪"))

        _isReady.value = false
        _engineStatus.value = "正在加载脚本..."

        val initDeferred = CompletableDeferred<Pair<Boolean, String>>()
        pendingInitDeferred = initDeferred

        try {
            // 1. 先注入沙箱 polyfill
            wv.evaluateJavascript(JsRuntimeEnvironment.RUNTIME_POLYFILL_JS, null)

            // 2. 注入音源主体脚本
            wv.evaluateJavascript(scriptContent, null)

            // 3. 等待 inited 回调 (超时 8 秒)
            val resultPair = withTimeoutOrNull(8000L) {
                initDeferred.await()
            }

            if (resultPair != null && resultPair.first) {
                val parsedSource = parseInitedPayload(resultPair.second, fallbackMeta)
                _activeSource.value = parsedSource
                _isReady.value = true
                _engineStatus.value = "已就绪 · ${parsedSource.name} (${parsedSource.channels.size} 渠道)"
                Log.i(TAG, "音源脚本加载成功: ${parsedSource.name}, 渠道数=${parsedSource.channels.size}")
                Result.success(parsedSource)
            } else {
                // 若脚本未调用 send(inited) 或超时，尝试从元数据回退
                Log.w(TAG, "脚本未在时限内发送 inited 事件，尝试以默认渠道激活")
                val fallbackSource = fallbackMeta?.copy(isActive = true)
                    ?: CustomSource.createDefault().copy(isActive = true)
                _activeSource.value = fallbackSource
                _isReady.value = true
                _engineStatus.value = "就绪 (回退模式)"
                Result.success(fallbackSource)
            }
        } catch (e: Exception) {
            Log.e(TAG, "运行音源脚本异常: ${e.message}", e)
            _isReady.value = false
            _engineStatus.value = "加载错误: ${e.message}"
            Result.failure(e)
        } finally {
            pendingInitDeferred = null
        }
    }

    /**
     * 向 JS 引擎派发 musicUrl 请求，异步解析歌曲直链。
     */
    suspend fun queryMusicUrl(
        source: String,
        songInfo: Map<String, Any?>,
        quality: String = "128k"
    ): String? = withContext(Dispatchers.Main) {
        val wv = webView
        if (wv == null || !_isReady.value) {
            Log.w(TAG, "queryMusicUrl 忽略：JS 引擎尚未就绪 (isReady=${_isReady.value})")
            return@withContext null
        }

        val requestId = "req_" + UUID.randomUUID().toString().replace("-", "").take(12)
        val deferred = CompletableDeferred<String?>()
        pendingRequestMap[requestId] = deferred

        try {
            val infoJson = JSONObject(songInfo).toString()
            val infoJsonQuoted = JSONObject.quote(infoJson)
            val qualityQuoted = JSONObject.quote(quality)

            val jsCode = """
                window._dispatchLxRequest(
                    '$requestId',
                    '$source',
                    'musicUrl',
                    JSON.stringify({
                        type: $qualityQuoted,
                        musicInfo: $infoJson
                    })
                );
            """.trimIndent()

            wv.evaluateJavascript(jsCode, null)

            // 等待解析完成，最大等待 7 秒
            val streamUrl = withTimeoutOrNull(7000L) {
                deferred.await()
            }

            if (!streamUrl.isNullOrBlank()) {
                Log.i(TAG, "[JS-Resolved] source=$source, id=${songInfo["id"]} -> $streamUrl")
                streamUrl
            } else {
                Log.w(TAG, "[JS-Resolved] 未获取到可用直链 (超时或返回空)")
                null
            }
        } catch (e: Exception) {
            Log.e(TAG, "queryMusicUrl 异常: ${e.message}", e)
            null
        } finally {
            pendingRequestMap.remove(requestId)
        }
    }

    /**
     * 原生代理解析 JS 发起的 HTTP 请求，突破浏览器 CORS 跨域限制。
     */
    private suspend fun executeNativeHttp(requestId: String, optionsJson: String) {
        var connection: HttpURLConnection? = null
        var errStr: String? = null
        var statusCode = -1
        var respHeaders = "{}"
        var bodyStr = ""

        try {
            val opt = JSONObject(optionsJson)
            val urlStr = opt.optString("url")
            val method = opt.optString("method", "GET").uppercase()
            val headersObj = opt.optJSONObject("headers")
            val body = opt.optString("body")
            val timeout = opt.optInt("timeout", 8000).coerceIn(2000, 15000)

            val url = URL(urlStr)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = timeout
                readTimeout = timeout
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
                setRequestProperty("Accept", "*/*")
            }

            if (headersObj != null) {
                val keys = headersObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    connection.setRequestProperty(k, headersObj.optString(k))
                }
            }

            if (method in listOf("POST", "PUT", "PATCH") && body.isNotBlank()) {
                connection.doOutput = true
                OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(body)
                    writer.flush()
                }
            }

            statusCode = connection.responseCode
            val stream = if (statusCode in 200..299) connection.inputStream else connection.errorStream
            bodyStr = if (stream != null) {
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            } else ""

            val headerMap = mutableMapOf<String, String>()
            connection.headerFields.forEach { (k, v) ->
                if (k != null && v.isNotEmpty()) {
                    headerMap[k] = v.joinToString(", ")
                }
            }
            respHeaders = JSONObject(headerMap as Map<*, *>).toString()
        } catch (e: Exception) {
            errStr = e.message ?: "网络请求失败"
        } finally {
            connection?.disconnect()
        }

        // 回调 JS
        withContext(Dispatchers.Main) {
            val wv = webView ?: return@withContext
            val errParam = if (errStr != null) JSONObject.quote(errStr) else "null"
            val headersParam = JSONObject.quote(respHeaders)
            val bodyParam = JSONObject.quote(bodyStr)
            val reqIdParam = JSONObject.quote(requestId)

            val callbackJs = "window._onHttpFetchResult($reqIdParam, $errParam, $statusCode, $headersParam, $bodyParam);"
            wv.evaluateJavascript(callbackJs, null)
        }
    }

    private fun parseInitedPayload(payloadJson: String, fallback: CustomSource?): CustomSource {
        return try {
            val root = JSONObject(payloadJson)
            val sourcesObj = root.optJSONObject("sources")
            val channels = mutableListOf<SourceChannel>()

            if (sourcesObj != null) {
                val keys = sourcesObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val item = sourcesObj.optJSONObject(key)
                    val name = item?.optString("name") ?: key.uppercase()
                    val qualitysArray = item?.optJSONArray("qualitys")
                    val qualityList = mutableListOf<String>()
                    if (qualitysArray != null) {
                        for (i in 0 until qualitysArray.length()) {
                            qualityList.add(qualitysArray.getString(i))
                        }
                    }
                    channels.add(
                        SourceChannel(
                            key = key,
                            name = if (name.contains("(")) name else "$name (${key.uppercase()})",
                            qualitys = qualityList.ifEmpty { listOf("128k", "320k") },
                            isEnabled = true,
                            isAvailable = true,
                            statusText = "已注册 (JS)"
                        )
                    )
                }
            }

            val base = fallback ?: CustomSource.createDefault()
            base.copy(
                isActive = true,
                channels = if (channels.isNotEmpty()) channels else base.channels
            )
        } catch (e: Exception) {
            fallback ?: CustomSource.createDefault()
        }
    }
}
