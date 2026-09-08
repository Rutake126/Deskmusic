package com.deckmusic.app.data.source.js

import org.json.JSONObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class JsSourceEngineTest {

    @Test
    fun `runtime polyfill contains LX specification and helpers`() {
        val polyfill = JsRuntimeEnvironment.RUNTIME_POLYFILL_JS
        assertTrue(polyfill.contains("globalThis.lx"))
        assertTrue(polyfill.contains("EVENT_NAMES"))
        assertTrue(polyfill.contains("inited"))
        assertTrue(polyfill.contains("request"))
        assertTrue(polyfill.contains("_dispatchLxRequest"))
        assertTrue(polyfill.contains("_onHttpFetchResult"))
        assertTrue(polyfill.contains("utils"))
        assertTrue(polyfill.contains("md5"))
    }

    @Test
    fun `js native bridge forwards events correctly`() {
        var initedCalled = false
        var initPayload = ""
        var requestCalled = false
        var reqId = ""
        var reqPayload = ""
        var httpCalled = false
        var httpOptions = ""

        val bridge = JsNativeBridge(
            onInitResult = { success, payload ->
                initedCalled = success
                initPayload = payload
            },
            onRequestResult = { id, success, payload ->
                requestCalled = success
                reqId = id
                reqPayload = payload
            },
            onHttpFetch = { _, options ->
                httpCalled = true
                httpOptions = options
            },
            onLog = { _, _ -> }
        )

        bridge.postInitResult(true, "{\"status\":true}")
        assertTrue(initedCalled)
        assertEquals("{\"status\":true}", initPayload)

        bridge.postRequestResult("req_123", true, "https://example.com/song.mp3")
        assertTrue(requestCalled)
        assertEquals("req_123", reqId)
        assertEquals("https://example.com/song.mp3", reqPayload)

        bridge.httpFetch("req_456", "{\"url\":\"https://api.test\"}")
        assertTrue(httpCalled)
        assertEquals("{\"url\":\"https://api.test\"}", httpOptions)
    }

    @Test
    fun `js native bridge handles logging and error callbacks`() {
        val logs = mutableListOf<Pair<String, String>>()
        val bridge = JsNativeBridge(
            onInitResult = { _, _ -> },
            onRequestResult = { _, _, _ -> },
            onHttpFetch = { _, _ -> },
            onLog = { level, msg -> logs.add(level to msg) }
        )

        bridge.log("warn", "Warning test")
        bridge.log("error", "Error test")
        bridge.postEvent("testEvent", "{\"data\":1}")

        assertEquals(3, logs.size)
        assertEquals("warn", logs[0].first)
        assertEquals("Warning test", logs[0].second)
        assertEquals("error", logs[1].first)
        assertEquals("Error test", logs[1].second)
        assertEquals("info", logs[2].first)
        assertTrue(logs[2].second.contains("testEvent"))
    }
}
