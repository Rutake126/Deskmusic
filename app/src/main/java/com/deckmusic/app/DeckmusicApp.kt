package com.deckmusic.app

import android.app.Application
import android.util.Log
import dagger.hilt.android.HiltAndroidApp
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.util.Date

/**
 * Application entry point for Deckmusic.
 */
@HiltAndroidApp
class DeckmusicApp : Application() {
    override fun onCreate() {
        super.onCreate()
        setupCrashHandler()
        com.deckmusic.app.util.AppLogCollector.init(this)
        com.styropyr0.prismal.initPrismal(this)
    }

    private fun setupCrashHandler() {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val dir = getExternalFilesDir(null) ?: filesDir
                val crashFile = File(dir, "crash_log.txt")
                val sw = StringWriter()
                val pw = PrintWriter(sw)
                throwable.printStackTrace(pw)
                val stackTrace = sw.toString()
                val logMsg = "CRASH on thread [" + thread.name + "] at " + Date() + ":\n" + stackTrace
                Log.e("DeckmusicApp", logMsg)
                crashFile.writeText(logMsg)
                com.deckmusic.app.util.AppLogCollector.append("FATAL_CRASH", stackTrace)
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }
}
