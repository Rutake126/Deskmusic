package com.deckmusic.app.data.lyrics

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject

class LyricsHttpClient @Inject constructor() {
    fun requestJson(url: String, referer: String? = null): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "Deckmusic/0.1.0")
            if (referer != null) setRequestProperty("Referer", referer)
        }
        return try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                reader.readText()
            }
            check(code in 200..299) { "HTTP $code" }
            body
        } finally {
            connection.disconnect()
        }
    }
}
