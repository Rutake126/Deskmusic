package com.deckmusic.app.data.source.js

import android.webkit.JavascriptInterface

/**
 * 暴露给 WebView JavaScript 运行环境的原生交互桥接对象。
 * 注入名称为 `_nativeBridge`。
 */
class JsNativeBridge(
    private val onInitResult: (success: Boolean, payloadJson: String) -> Unit,
    private val onRequestResult: (requestId: String, success: Boolean, payload: String) -> Unit,
    private val onHttpFetch: (requestId: String, optionsJson: String) -> Unit,
    private val onLog: (level: String, message: String) -> Unit,
) {
    @JavascriptInterface
    fun postInitResult(success: Boolean, payloadJson: String) {
        onInitResult(success, payloadJson)
    }

    @JavascriptInterface
    fun postRequestResult(requestId: String, success: Boolean, payload: String) {
        onRequestResult(requestId, success, payload)
    }

    @JavascriptInterface
    fun httpFetch(requestId: String, optionsJson: String) {
        onHttpFetch(requestId, optionsJson)
    }

    @JavascriptInterface
    fun postEvent(eventType: String, payloadJson: String) {
        onLog("info", "postEvent: $eventType -> $payloadJson")
    }

    @JavascriptInterface
    fun log(level: String, message: String) {
        onLog(level, message)
    }
}
