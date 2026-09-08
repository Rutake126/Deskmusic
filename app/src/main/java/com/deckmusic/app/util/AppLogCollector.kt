package com.deckmusic.app.util

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedDeque
import java.util.concurrent.Executors

/**
 * 运行时调试日志收集器。
 * 专门用于在无需连接电脑/ADB 的真机环境下抓取并导出播放同步与切歌快照日志。
 */
object AppLogCollector {
    private val timeFormat = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.getDefault())
    private val buffer = ConcurrentLinkedDeque<String>()
    private const val MAX_LOGS = 500

    private var logFile: File? = null
    private val ioExecutor = Executors.newSingleThreadExecutor()

    fun init(context: Context) {
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        logFile = File(dir, "playback_sync_log.txt")
    }

    fun append(tag: String, message: String) {
        val timestamp = timeFormat.format(Date())
        val formatted = "[$timestamp][$tag] $message"
        buffer.add(formatted)
        while (buffer.size > MAX_LOGS) {
            buffer.pollFirst()
        }

        val targetFile = logFile ?: return
        ioExecutor.execute {
            runCatching {
                targetFile.appendText(formatted + "\n")
            }
        }
    }

    fun getAllLogs(): String {
        return buffer.joinToString("\n")
    }

    fun getLogFilePath(): String {
        return logFile?.absolutePath ?: "未知路径"
    }

    fun clear() {
        buffer.clear()
        val targetFile = logFile ?: return
        ioExecutor.execute {
            runCatching {
                if (targetFile.exists()) {
                    targetFile.writeText("")
                }
            }
        }
    }
}
