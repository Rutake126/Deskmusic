package com.deckmusic.app.data.cover.cache

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CoverCacheManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val coverDir: File by lazy {
        File(context.filesDir, "covers").apply {
            if (!exists()) mkdirs()
        }
    }

    fun getCoverFile(cacheKey: String): File {
        return File(coverDir, "$cacheKey.jpg")
    }

    fun getTempFile(cacheKey: String): File {
        return File(coverDir, "$cacheKey.tmp")
    }

    fun hasCover(cacheKey: String): Boolean {
        val file = getCoverFile(cacheKey)
        return file.exists() && file.length() > 512
    }

    fun clearAll() {
        coverDir.listFiles()?.forEach { it.delete() }
    }
}
