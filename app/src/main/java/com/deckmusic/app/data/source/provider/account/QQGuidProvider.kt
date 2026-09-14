package com.deckmusic.app.data.source.provider.account

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * QQ 音乐设备标识 (GUID) 提供者。
 *
 * 核心设计：
 * 1. 首次安装/启动时生成真实随机的 32 位大写十六进制 GUID。
 * 2. 通过 SharedPreferences 本地持久化保存，后续请求长期稳定复用。
 * 3. 坚决杜绝全局写死固定假值（如 "1234567890"），保证设备上下文真实独立。
 */
@Singleton
class QQGuidProvider @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    companion object {
        private const val PREFS_NAME = "qq_music_auth"
        private const val KEY_GUID = "qq_device_guid"

        fun generateRandomGuid(): String {
            return UUID.randomUUID().toString().replace("-", "").uppercase()
        }
    }

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    @Synchronized
    fun getGuid(): String {
        val existing = prefs.getString(KEY_GUID, null)
        if (!existing.isNullOrBlank() && existing != "1234567890") {
            return existing
        }
        val newGuid = generateRandomGuid()
        prefs.edit().putString(KEY_GUID, newGuid).apply()
        return newGuid
    }
}
