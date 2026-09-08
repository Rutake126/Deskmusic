package com.deckmusic.app.data.cover.util

import android.graphics.BitmapFactory
import java.io.File

object ImageValidator {

    fun isValidImage(file: File): Boolean {
        if (!file.exists() || file.length() < 512) return false
        val options = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        return try {
            BitmapFactory.decodeFile(file.absolutePath, options)
            options.outWidth > 0 && options.outHeight > 0
        } catch (e: Throwable) {
            false
        }
    }
}
