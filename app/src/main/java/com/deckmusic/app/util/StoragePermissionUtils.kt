package com.deckmusic.app.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings

/**
 * 存储与所有文件管理权限工具类（针对 Android 11+ MANAGE_EXTERNAL_STORAGE）。
 */
object StoragePermissionUtils {

    /**
     * 检查当前应用是否拥有“所有文件管理权限”。
     *
     * 在 Android 11+ (API 30+) 上必须由用户在系统设置中授予 [Environment.isExternalStorageManager]。
     * 在 Android 10 及以下版本，标准存储权限即可满足操作，直接返回 true。
     */
    fun hasAllFilesAccessPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
    }

    /**
     * 引导用户前往系统设置打开“允许管理所有文件”开关。
     */
    fun openAllFilesAccessSettings(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return

        try {
            val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            try {
                val fallbackIntent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallbackIntent)
            } catch (_: Exception) {
                // 如果特定机型不支持，回退到应用详情页
                try {
                    val appDetailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.parse("package:${context.packageName}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(appDetailsIntent)
                } catch (_: Exception) {
                    // 静默忽略
                }
            }
        }
    }
}
