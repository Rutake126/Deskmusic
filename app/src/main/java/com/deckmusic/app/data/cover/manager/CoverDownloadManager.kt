package com.deckmusic.app.data.cover.manager

import com.deckmusic.app.data.cover.cache.CoverCacheManager
import com.deckmusic.app.data.cover.util.ImageValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CoverDownloadManager @Inject constructor(
    private val cacheManager: CoverCacheManager,
) {
    suspend fun downloadAndCache(coverUrl: String, cacheKey: String): String? = withContext(Dispatchers.IO) {
        val tempFile = cacheManager.getTempFile(cacheKey)
        val targetFile = cacheManager.getCoverFile(cacheKey)

        var connection: HttpURLConnection? = null
        try {
            val url = URL(coverUrl)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("User-Agent", "Deckmusic/0.1.0 (Android)")
            }

            if (connection.responseCode in 200..299) {
                connection.inputStream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        input.copyTo(output)
                    }
                }

                // 校验图片完整性
                if (ImageValidator.isValidImage(tempFile)) {
                    if (targetFile.exists()) targetFile.delete()
                    if (tempFile.renameTo(targetFile)) {
                        return@withContext targetFile.absolutePath
                    }
                }
            }
            tempFile.delete()
            null
        } catch (e: Throwable) {
            tempFile.delete()
            null
        } finally {
            connection?.disconnect()
        }
    }
}
